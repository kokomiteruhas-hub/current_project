package com.localify.app.playback

import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import com.localify.app.data.local.SettingKeys
import com.localify.app.data.local.dao.SettingsDao
import com.localify.app.domain.audio.StereoMode
import com.localify.app.domain.video.VideoMediaIds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Menghubungkan pengaturan audio video ke [VideoAudioFxProcessor]: mode stereo (global) dan sinkronisasi audio (per video). Efek hanya aktif selama item
 * yang diputar adalah video; untuk musik semuanya nonaktif. Gaya sama seperti FadeController/ReplayGainController.
 */
@UnstableApi
class VideoAudioFxController(
    private val player: Player,
    private val fx: VideoAudioFxProcessor,
    private val dao: SettingsDao,
    private val scope: CoroutineScope
) {
    private val currentVideoId = MutableStateFlow<String?>(null)

    @OptIn(ExperimentalCoroutinesApi::class)
    fun start() {
        update(player.currentMediaItem)
        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) = update(mediaItem)
        })
        scope.launch { dao.observe(SettingKeys.VIDEO_STEREO_MODE).collect { fx.setStereoMode(StereoMode.fromStored(it?.toIntOrNull())) } }
        scope.launch {
            currentVideoId.collectLatest { id ->
                if (id == null) {
                    fx.onItemChanged(false, 0)
                } else {
                    var first = true
                    dao.observe(SettingKeys.videoAudioSync(id)).map { it?.toIntOrNull() ?: 0 }.collect { ms ->
                        // Nilai pertama = item baru (diterapkan dari awal); berikutnya = pengguna menggeser selagi memutar (selisih saja).
                        if (first) { first = false; fx.onItemChanged(true, ms) } else fx.setDelayMs(ms)
                    }
                }
            }
        }
    }

    private fun update(item: MediaItem?) {
        val mediaId = item?.mediaId
        currentVideoId.value = if (VideoMediaIds.isVideo(mediaId)) VideoMediaIds.videoIdOf(mediaId!!) else null
    }
}
