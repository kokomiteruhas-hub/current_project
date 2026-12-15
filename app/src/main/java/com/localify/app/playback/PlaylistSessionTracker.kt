package com.localify.app.playback

import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.localify.app.data.repository.VideoPlaylistRepository
import com.localify.app.domain.playlist.PlaylistRepeat
import com.localify.app.domain.playlist.PlaylistSettings
import com.localify.app.domain.video.VideoMediaIds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Di service (main thread): menghubungkan pemutar tunggal dengan sesi playlist aktif ([VideoPlaylistRepository.session]). Terhubung hanya selagi
 * antrean pemutar SAMA dengan snapshot sesi, jadi pemulihan antrean setelah aplikasi dibuka ulang melanjutkan sesi yang sama tanpa sesi baru,
 * dan antrean lain (Media Feed, Shorts, lagu) tidak pernah menyentuh sesi. Video selesai alami = selesai; Next manual, seek, atau keluar = bukan.
 * Berkas yang gagal diputar ditandai dilewati (tidak menghalangi sesi selesai). Mengikuti pengaturan Putar Otomatis Berikutnya dan Ulang Playlist.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class PlaylistSessionTracker(
    private val player: ExoPlayer,
    private val repo: VideoPlaylistRepository,
    private val scope: CoroutineScope
) : Player.Listener {
    private var settings = PlaylistSettings()
    private var attached = false
    private var currentVideoId: String? = null
    private var lastSeenStart: Long? = null

    fun start() {
        scope.launch {
            repo.loadSession()
            lastSeenStart = repo.session.value?.startedAt
            currentVideoId = player.currentMediaItem?.mediaId?.takeIf { VideoMediaIds.isVideo(it) }?.let { VideoMediaIds.videoIdOf(it) }
            recompute()
            repo.session.collect { s ->
                // Sesi baru dimulai pengguna: terapkan pengaturan ulang playlist (sekali, tidak menimpa pilihan bila "Ikuti pemutar").
                if (s != null && s.startedAt != lastSeenStart) {
                    lastSeenStart = s.startedAt
                    applyRepeat()
                }
                recompute()
            }
        }
        scope.launch { repo.observeSettings().collect { settings = it; applyAutoplay() } }
    }

    private fun applyRepeat() {
        when (settings.repeat) {
            PlaylistRepeat.ALL -> player.repeatMode = Player.REPEAT_MODE_ALL
            PlaylistRepeat.OFF -> player.repeatMode = Player.REPEAT_MODE_OFF
            PlaylistRepeat.FOLLOW -> Unit
        }
    }

    private fun queueIds(): List<String> = (0 until player.mediaItemCount).map { player.getMediaItemAt(it).mediaId }
        .map { if (VideoMediaIds.isVideo(it)) VideoMediaIds.videoIdOf(it) else it }

    private fun recompute() {
        val s = repo.session.value
        attached = s != null && s.matches(queueIds())
        applyAutoplay()
    }

    private fun applyAutoplay() {
        // Putar Otomatis Berikutnya mati: jeda di akhir tiap video selama sesi playlist; di luar sesi perilaku pemutar tidak diubah.
        val want = attached && !settings.autoplayNext
        if (player.pauseAtEndOfMediaItems != want) player.pauseAtEndOfMediaItems = want
    }

    override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) = recompute()

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        val prev = currentVideoId
        currentVideoId = mediaItem?.mediaId?.takeIf { VideoMediaIds.isVideo(it) }?.let { VideoMediaIds.videoIdOf(it) }
        if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED) { recompute(); return }
        if (attached && prev != null && (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO || reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT)) complete(prev)
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
        if (playbackState == Player.STATE_ENDED && attached) currentVideoId?.let { complete(it) }
    }

    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
        if (!playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM && attached) currentVideoId?.let { complete(it) }
    }

    override fun onPlayerError(error: PlaybackException) {
        if (attached) currentVideoId?.let { id -> scope.launch { repo.markVideoSkipped(id) } }
    }

    private fun complete(id: String) { scope.launch { repo.markVideoCompleted(id) } }
}
