package com.localify.app.playback

import androidx.media3.common.C
import androidx.media3.common.Player
import com.localify.app.data.local.SettingKeys
import com.localify.app.data.local.dao.SettingsDao
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * "Crossfade" berbasis fade: volume turun mulus di akhir lagu dan naik mulus di awal lagu
 * berikutnya. BUKAN overlap sejati (dua lagu tidak diputar bersamaan). Durasi diatur di Settings
 * (0 = mati: tidak ada loop sama sekali). Volume ditulis lewat [VolumeMixer] (dikali faktor putar/jeda). Main thread.
 */
class FadeController(
    private val player: Player,
    private val mixer: VolumeMixer,
    private val settingsDao: SettingsDao,
    private val scope: CoroutineScope
) {
    private var fadeMs = 0L

    fun start() {
        // Faktor posisi dihitung SEGERA saat suara benar-benar mulai. Tanpa ini faktor bawaan (1) dan jeda polling 1 dtk saat tidak memutar membuat
        // lagu pertama sesi baru terdengar dengan volume penuh sampai putaran berikutnya, lalu jatuh ke 0 dan baru naik (lonjakan di awal).
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) { if (isPlaying && fadeMs > 0L) apply() }
        })
        scope.launch {
            settingsDao.observe(SettingKeys.CROSSFADE_SECONDS).collectLatest { value ->
                fadeMs = (value?.toLongOrNull() ?: 0L).coerceAtLeast(0L) * 1_000L
                if (fadeMs <= 0L) {
                    mixer.setPosition(1f)
                } else {
                    while (isActive) {
                        apply()
                        delay(if (player.isPlaying) INTERVAL_MS else IDLE_INTERVAL_MS)
                    }
                }
            }
        }
    }

    private fun apply() {
        // Video: tanpa fade antar item.
        if (com.localify.app.domain.video.VideoMediaIds.isVideo(player.currentMediaItem?.mediaId)) {
            mixer.setPosition(1f)
            return
        }
        val fade = fadeMs
        val duration = player.duration
        // Lagu terlalu pendek / durasi belum diketahui: jangan ada fade.
        if (fade <= 0L || duration == C.TIME_UNSET || duration < fade * 3) {
            mixer.setPosition(1f)
            return
        }
        val position = player.currentPosition.coerceAtLeast(0L)
        val remaining = duration - position
        val volume = (minOf(position, remaining).toFloat() / fade).coerceIn(0f, 1f)
        mixer.setPosition(volume)
    }

    private companion object {
        const val INTERVAL_MS = 200L
        const val IDLE_INTERVAL_MS = 1_000L
    }
}
