package com.localify.app.playback

import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import com.localify.app.data.local.dao.VideoDao
import com.localify.app.domain.video.VideoMediaIds
import com.localify.app.domain.video.VideoResume
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Di service: menyimpan posisi putar terakhir video (videos.lastPositionMs) dan menghitung putaran (playCount,
 * lastPlayedAt). Item musik diabaikan. Posisi dekat awal/akhir disimpan 0 (lihat [VideoResume]). Main thread.
 * Pembaruan memakai UPDATE parsial lewat [VideoDao], jadi tidak menimpa kolom lain.
 */
class VideoProgressTracker(
    private val player: Player,
    private val dao: VideoDao,
    private val mainScope: CoroutineScope,
    private val heatStore: com.localify.app.data.repository.VideoHeatStore? = null,
    private val historyDao: com.localify.app.data.local.dao.VideoPlayHistoryDao? = null
) : Player.Listener {
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var periodic: Job? = null
    // Hitungan putar (satu penghitung global per video): 30 detik waktu putar NYATA = 1 hitungan; lihat PlayTimeCounter.
    private val playCounter = com.localify.app.domain.playlist.PlayTimeCounter()
    private var occurrenceId: String? = null
    private var occurrenceSkip = false
    private var occurrenceDurationMs = 0L
    private var playMark = 0L
    private var playJob: Job? = null
    private var heatJob: Job? = null
    private var heatMediaId: String? = null
    private var heatCounter: com.localify.app.domain.video.ReplayHeatCounter? = null
    private var heatDirty = false
    private var heatLastFlush = 0L

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        val item = player.currentMediaItem
        if (!VideoMediaIds.isVideo(item?.mediaId)) { periodic?.cancel(); stopPlayClock(); return }
        if (isPlaying) {
            beginPlaying(item!!)
            startPeriodic()
            startHeat()
        } else {
            stopPlayClock()
            periodic?.cancel()
            stopHeat()
            saveCurrent()
        }
    }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        // Kemunculan sebelumnya berakhir: alami (otomatis lanjut / ulang) boleh menghitung video pendek; selain itu (seek, ganti daftar, Next manual) tidak.
        endOccurrence(natural = reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO || reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT)
        if (player.isPlaying && VideoMediaIds.isVideo(mediaItem?.mediaId)) beginPlaying(mediaItem!!)
    }

    /** Mulai/lanjutkan jam waktu putar nyata. Melanjutkan setelah jeda TIDAK memulai kemunculan baru. */
    private fun beginPlaying(item: MediaItem) {
        if (occurrenceId != item.mediaId) {
            occurrenceId = item.mediaId
            occurrenceSkip = com.localify.app.domain.playback.PlaybackStatsGate.shouldSkip(item.mediaId) // Shorts / pemulihan utama: bukan putaran baru
            playCounter.reset()
        }
        player.duration.takeIf { it > 0 }?.let { occurrenceDurationMs = it }
        playMark = android.os.SystemClock.elapsedRealtime()
        playJob?.cancel()
        playJob = mainScope.launch { while (isActive) { delay(PLAY_TICK_MS); accumulatePlayTime() } }
    }

    private fun stopPlayClock() {
        accumulatePlayTime()
        playJob?.cancel(); playJob = null
        playMark = 0L
    }

    /** Menambah waktu putar nyata sejak penanda terakhir (hanya saat jam berjalan). Menulis ke DB hanya saat ambang terlewati. */
    private fun accumulatePlayTime(refreshDuration: Boolean = true) {
        if (playMark == 0L) return
        val now = android.os.SystemClock.elapsedRealtime()
        val delta = now - playMark
        playMark = now
        if (occurrenceId == null) return
        if (refreshDuration) player.duration.takeIf { it > 0 }?.let { occurrenceDurationMs = it }
        if (playCounter.addPlaying(delta, occurrenceDurationMs)) recordPlay()
    }

    private fun endOccurrence(natural: Boolean) {
        val id = occurrenceId
        if (id != null) {
            accumulatePlayTime(refreshDuration = false)
            if (natural && playCounter.onEnded(occurrenceDurationMs)) recordPlay()
        }
        occurrenceId = null
        occurrenceDurationMs = 0L
        playCounter.reset()
        if (playMark != 0L) playMark = android.os.SystemClock.elapsedRealtime()
    }

    private fun recordPlay() {
        val mediaId = occurrenceId ?: return
        if (occurrenceSkip) return
        val id = VideoMediaIds.videoIdOf(mediaId)
        ioScope.launch { runCatching { dao.markPlayed(id, System.currentTimeMillis()) } }
        // Riwayat putar untuk Statistik mendengarkan (satu baris per hitungan, sama seperti lagu).
        ioScope.launch { runCatching { historyDao?.insert(com.localify.app.data.local.entity.VideoPlayHistory(videoId = id)) } }
    }

    override fun onPositionDiscontinuity(
        oldPosition: Player.PositionInfo,
        newPosition: Player.PositionInfo,
        reason: Int
    ) {
        // Berganti item: simpan posisi item sebelumnya (selesai ditonton = 0), item baru boleh dihitung lagi.
        if (reason == Player.DISCONTINUITY_REASON_AUTO_TRANSITION || reason == Player.DISCONTINUITY_REASON_SKIP) {
            val old = oldPosition.mediaItem
            if (VideoMediaIds.isVideo(old?.mediaId)) {
                val finished = reason == Player.DISCONTINUITY_REASON_AUTO_TRANSITION
                save(old!!.mediaId, if (finished) 0L else oldPosition.positionMs, durationMs = 0L)
            }
        }
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
        if (playbackState == Player.STATE_ENDED && VideoMediaIds.isVideo(player.currentMediaItem?.mediaId)) {
            save(player.currentMediaItem!!.mediaId, 0L, durationMs = 0L)
            endOccurrence(natural = true) // putar ulang setelah selesai = kemunculan baru
        }
    }

    /** Sampel posisi tiap detik saat memutar untuk hitungan "sering diulang"; disimpan tiap 15 detik dan saat jeda. */
    private fun startHeat() {
        if (heatStore == null) return
        heatJob?.cancel()
        heatJob = mainScope.launch {
            while (isActive) {
                heatTick()
                delay(HEAT_SAMPLE_MS)
            }
        }
    }

    private fun stopHeat() {
        heatJob?.cancel()
        flushHeat()
    }

    private fun heatTick() {
        val item = player.currentMediaItem ?: return
        if (!VideoMediaIds.isVideo(item.mediaId)) return
        if (heatMediaId != item.mediaId) switchHeat(item.mediaId)
        val counter = heatCounter ?: return
        if (counter.sample(player.currentPosition, player.duration.takeIf { it > 0 } ?: 0L, player.playbackParameters.speed, HEAT_SAMPLE_MS)) heatDirty = true
        val now = android.os.SystemClock.elapsedRealtime()
        if (heatDirty && now - heatLastFlush >= HEAT_FLUSH_MS) flushHeat()
    }

    private fun switchHeat(mediaId: String) {
        flushHeat()
        heatMediaId = mediaId
        val counter = com.localify.app.domain.video.ReplayHeatCounter()
        heatCounter = counter
        val id = VideoMediaIds.videoIdOf(mediaId)
        // Gabungkan hitungan tersimpan (dimuat di IO) dengan yang sudah terkumpul sejak item ini mulai.
        mainScope.launch {
            val saved = runCatching { withContext(Dispatchers.IO) { heatStore?.load(id) } }.getOrNull() ?: return@launch
            if (heatCounter === counter) {
                for (i in saved.indices) counter.heat[i] += saved[i]
                heatDirty = true
            }
        }
    }

    private fun flushHeat() {
        val store = heatStore ?: return
        val id = heatMediaId?.let { VideoMediaIds.videoIdOf(it) } ?: return
        val counter = heatCounter ?: return
        heatLastFlush = android.os.SystemClock.elapsedRealtime()
        if (!heatDirty) return
        heatDirty = false
        val copy = counter.heat.copyOf()
        ioScope.launch { runCatching { store.save(id, copy) } }
    }


    private fun startPeriodic() {
        periodic?.cancel()
        periodic = mainScope.launch {
            while (isActive) {
                delay(PERIODIC_MS)
                saveCurrent()
            }
        }
    }

    /** Simpan posisi video yang sedang aktif (dipanggil juga saat aplikasi ditutup). */
    fun saveCurrent() {
        val item = player.currentMediaItem ?: return
        if (!VideoMediaIds.isVideo(item.mediaId)) return
        val duration = player.duration.takeIf { it > 0 } ?: 0L
        save(item.mediaId, player.currentPosition, duration)
    }

    private fun save(mediaId: String, positionMs: Long, durationMs: Long) {
        val id = VideoMediaIds.videoIdOf(mediaId)
        val value = VideoResume.positionToSave(positionMs, durationMs)
        ioScope.launch { runCatching { dao.updatePosition(id, value) } }
    }

    private companion object {
        const val PERIODIC_MS = 10_000L
        const val HEAT_SAMPLE_MS = 1_000L
        const val HEAT_FLUSH_MS = 15_000L
        const val PLAY_TICK_MS = 1_000L
    }
}
