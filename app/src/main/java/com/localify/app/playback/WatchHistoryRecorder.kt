package com.localify.app.playback

import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import com.localify.app.data.local.dao.WatchHistoryDao
import com.localify.app.data.local.entity.WatchHistory
import com.localify.app.domain.history.HistoryRecordGate
import com.localify.app.domain.history.HistoryRules
import com.localify.app.domain.history.HistoryType
import com.localify.app.domain.playback.PlaybackStatsGate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * SATU titik pencatatan History untuk semua sumber (lagu, video, Shorts; dari layar mana pun) karena semuanya lewat pemutar yang sama di service.
 * Mencatat saat media benar-benar mulai diputar (isPlaying menjadi true, atau berganti item/ulang saat sedang diputar); lanjut setelah jeda tidak mencatat ulang
 * ([HistoryRecordGate]). Hanya mencatat (upsert per jenis/media/hari di [WatchHistoryDao]); tidak memengaruhi pemutaran. Main thread; tulis DB di IO.
 *
 * Total putaran harian (kolom plays, dasar header hari di History) naik SEKALI setiap media dibuka/mulai diputar: lagu, video, dan Shorts sama. Tidak ada ambang waktu;
 * dihitung SENDIRI di sini, independen dari hitungan putar lain (playCount video dengan aturan 30 detik, riwayat lagu, Statistik), tidak membaca atau mengubahnya.
 * Pemulihan item utama setelah Shorts tidak dihitung.
 */
class WatchHistoryRecorder(
    private val player: Player,
    private val dao: WatchHistoryDao,
    @Suppress("UNUSED_PARAMETER") mainScope: CoroutineScope
) : Player.Listener {
    // Satu jalur berurutan: baris dicatat dulu (saat mulai diputar), baru hitungan menaikkan plays.
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    private val gate = HistoryRecordGate()

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        if (isPlaying) recordCurrent()
    }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        gate.reset() // item baru atau ulang: kemunculan baru
        if (player.isPlaying) recordCurrent()
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
        if (playbackState == Player.STATE_ENDED) gate.reset() // putar ulang setelah selesai = mulai baru
    }

    private fun recordCurrent() {
        val item = player.currentMediaItem ?: return
        val mediaId = item.mediaId
        if (mediaId.isEmpty() || !gate.shouldRecord(mediaId)) return
        if (PlaybackStatsGate.shouldSkipHistory(mediaId)) return // pemulihan item utama setelah Shorts bukan pemutaran baru
        val identity = HistoryRules.identityOf(mediaId)
        val now = System.currentTimeMillis()
        val md = item.mediaMetadata
        val inShorts = PlaybackStatsGate.inShorts
        val day = HistoryRules.dayOf(now)
        val row = WatchHistory(
            type = identity.type, mediaId = identity.id,
            isShorts = identity.type == HistoryType.VIDEO && inShorts,
            day = day, playedAt = now,
            title = md.title?.toString().orEmpty(),
            subtitle = if (identity.type == HistoryType.MUSIC) md.artist?.toString() else null,
            artworkPath = if (identity.type == HistoryType.MUSIC) md.artworkUri?.path else null
        )
        ioScope.launch {
            runCatching { dao.record(row) }
            runCatching { dao.addPlay(identity.type, identity.id, day) }
        }
    }
}
