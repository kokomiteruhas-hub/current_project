package com.localify.app.playback

import androidx.media3.common.Player
import kotlin.math.abs

/**
 * Satu-satunya penulis volume pemutar. Volume akhir = faktor posisi lagu (crossfade, [FadeController]) dikali
 * faktor putar/jeda ([FadingPlayer]), sehingga dua efek tidak saling menimpa. Hanya dipakai di main thread.
 */
class VolumeMixer(private val player: Player) {
    private var positionFactor = 1f
    private var transportFactor = 1f
    private var gainFactor = 1f

    val transport: Float get() = transportFactor

    fun setPosition(factor: Float) {
        positionFactor = factor.coerceIn(0f, 1f)
        apply()
    }

    /** Faktor kenyaringan ReplayGain (Smart Volume); 1 = tanpa perubahan. */
    fun setGain(factor: Float) {
        gainFactor = factor.coerceIn(0f, 1f)
        apply()
    }

    fun setTransport(factor: Float) {
        transportFactor = factor.coerceIn(0f, 1f)
        apply()
    }

    private fun apply() {
        val v = positionFactor * transportFactor * gainFactor
        if (abs(player.volume - v) > MIN_STEP || v == 0f || v == 1f) player.volume = v
    }

    private companion object {
        const val MIN_STEP = 0.005f
    }
}
