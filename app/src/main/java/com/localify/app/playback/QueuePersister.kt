package com.localify.app.playback

import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import com.localify.app.data.local.dao.PlayHistoryDao
import com.localify.app.data.local.entity.PlayHistory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Listener pada ExoPlayer di service: menyimpan antrean (debounce) dan mencatat riwayat putar
 * (dipakai Recently Played / Most Played). Dipanggil di main thread.
 */
class QueuePersister(
    private val player: Player,
    private val queueManager: QueueManager,
    private val history: PlayHistoryDao,
    private val mainScope: CoroutineScope
) : Player.Listener {
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var debounce: Job? = null
    private var periodic: Job? = null
    private var lastCountedId: String? = null

    override fun onEvents(player: Player, events: Player.Events) {
        if (events.containsAny(
                Player.EVENT_TIMELINE_CHANGED,
                Player.EVENT_MEDIA_ITEM_TRANSITION,
                Player.EVENT_IS_PLAYING_CHANGED,
                Player.EVENT_POSITION_DISCONTINUITY,
                Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED,
                Player.EVENT_REPEAT_MODE_CHANGED
            )
        ) schedule()
    }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        lastCountedId = null
        if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT && player.isPlaying) countPlay()
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        if (isPlaying) {
            countPlay()
            startPeriodicSave()
        } else {
            periodic?.cancel()
            saveNow()
        }
    }

    private fun countPlay() {
        val id = player.currentMediaItem?.mediaId ?: return
        if (com.localify.app.domain.playback.PlaybackStatsGate.shouldSkip(id)) { lastCountedId = id; return } // Shorts / pemulihan utama: bukan putaran baru
        if (com.localify.app.domain.video.VideoMediaIds.isVideo(id)) return // video dihitung VideoProgressTracker
        if (id == lastCountedId) return
        lastCountedId = id
        ioScope.launch { runCatching { history.insert(PlayHistory(songId = id)) } }
    }

    /** Posisi diputar disimpan tiap 15 detik agar pemulihan setelah proses dimatikan tetap dekat. */
    private fun startPeriodicSave() {
        periodic?.cancel()
        periodic = mainScope.launch {
            while (isActive) {
                delay(PERIODIC_SAVE_MS)
                saveNow()
            }
        }
    }

    private fun schedule() {
        debounce?.cancel()
        debounce = mainScope.launch {
            delay(500)
            saveNow()
        }
    }

    fun saveNow() {
        val allIds = (0 until player.mediaItemCount).map { player.getMediaItemAt(it).mediaId }
        val repeat = player.repeatMode
        // Jenis media terakhir (audio/video) dicatat terpisah dari antrean musik; sesi Shorts bukan media terakhir pengguna (utama dipulihkan sesudahnya).
        if (!com.localify.app.domain.playback.PlaybackStatsGate.inShorts) {
            com.localify.app.domain.video.LastMedia.of(allIds, player.currentMediaItemIndex)?.let { snap -> ioScope.launch { runCatching { queueManager.saveLastMedia(snap) } } }
        }
        // Antrean campur: hanya lagunya yang disimpan; antrean video murni tidak menimpa antrean musik terakhir di database.
        val (ids, index) = com.localify.app.domain.video.VideoMediaIds.persistableMusicPart(allIds, player.currentMediaItemIndex.coerceAtLeast(0)) ?: run {
            ioScope.launch { runCatching { queueManager.saveRepeat(repeat) } }
            return
        }
        val onVideo = com.localify.app.domain.video.VideoMediaIds.isVideo(allIds.getOrNull(player.currentMediaItemIndex))
        val position = if (onVideo) 0L else player.currentPosition.coerceAtLeast(0)
        val shuffle = player.shuffleModeEnabled
        ioScope.launch { runCatching { queueManager.save(ids, index, position, shuffle, repeat) } }
    }

    private companion object {
        const val PERIODIC_SAVE_MS = 15_000L
    }
}
