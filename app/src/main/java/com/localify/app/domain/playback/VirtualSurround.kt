package com.localify.app.domain.playback

import kotlin.math.abs
import kotlin.math.tanh

/** Tingkat efek Spasial 3D (surround virtual buatan Localify). Bukan Dolby Atmos. */
enum class SurroundLevel(val stored: String, val label: String, val widen: Float, val ambience: Float) {
    OFF("off", "Mati", 1f, 0f),
    LOW("low", "Rendah", 1.35f, 0.10f),
    MEDIUM("medium", "Sedang", 1.7f, 0.16f),
    HIGH("high", "Tinggi", 2.1f, 0.22f);

    companion object {
        fun fromStored(v: String?): SurroundLevel = entries.firstOrNull { it.stored == v } ?: OFF
    }
}

/**
 * Surround virtual untuk stereo, murni Kotlin: memisahkan sinyal tengah (M) dan sisi (S), melebarkan sisi, dan menambah gema ruang
 * halus dari sisi yang ditunda (11 ms dan 17 ms) sehingga suara terasa lebih lebar dan berjarak. Sinyal tengah (vokal, bass) tidak
 * berubah. Perubahan tingkat dihaluskan agar tanpa letupan; keluaran dibatasi lembut agar tidak pecah. Satu instance per aliran.
 */
class VirtualSurround(sampleRate: Int) {
    private val d1 = (sampleRate * 0.011f).toInt().coerceAtLeast(1)
    private val d2 = (sampleRate * 0.017f).toInt().coerceAtLeast(d1 + 1)
    private val buf = FloatArray(d2 + 1)
    private var pos = 0

    @Volatile private var targetLevel = SurroundLevel.OFF
    private var widen = 1f
    private var ambience = 0f

    fun setLevel(level: SurroundLevel) { targetLevel = level }

    /** true bila efek mati dan sudah tenang (keluaran persis sama dengan masukan). */
    val isBypass: Boolean get() = targetLevel == SurroundLevel.OFF && widen == 1f && ambience == 0f

    fun reset() { buf.fill(0f); pos = 0; widen = targetLevel.widen; ambience = targetLevel.ambience }

    /** Memproses satu bingkai stereo; hasil di [out][0] (kiri) dan [out][1] (kanan). */
    fun process(l: Float, r: Float, out: FloatArray) {
        val t = targetLevel
        widen += (t.widen - widen) * SMOOTH
        ambience += (t.ambience - ambience) * SMOOTH
        if (abs(widen - t.widen) < EPS) widen = t.widen
        if (abs(ambience - t.ambience) < EPS) ambience = t.ambience

        val m = (l + r) * 0.5f
        val s = (l - r) * 0.5f
        val echo = buf[(pos - d1 + buf.size) % buf.size] * 0.6f + buf[(pos - d2 + buf.size) % buf.size] * 0.4f
        buf[pos] = s
        pos = (pos + 1) % buf.size
        val side = s * widen + echo * ambience
        val gain = 1f / (1f + (widen - 1f) * 0.25f + ambience * 0.5f)
        out[0] = softClip((m + side) * gain)
        out[1] = softClip((m - side) * gain)
    }

    private fun softClip(x: Float): Float {
        val a = abs(x)
        if (a <= KNEE) return x
        val y = KNEE + (1f - KNEE) * tanh((a - KNEE) / (1f - KNEE))
        return if (x < 0f) -y else y
    }

    private companion object {
        const val SMOOTH = 0.0006f
        const val EPS = 0.0005f
        const val KNEE = 0.9f
    }
}
