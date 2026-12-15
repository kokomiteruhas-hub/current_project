package com.localify.app.domain.playback

/**
 * Aturan nilai efek audio (Bass Boost, Spasial, Penguat volume): batas, bawaan, penguraian nilai tersimpan, dan
 * label. Murni agar dapat dites tanpa perangkat.
 */
object AudioEffectLevels {
    /** Kekuatan Bass Boost dan Virtualizer pada API Android: 0..1000. */
    const val STRENGTH_MAX = 1000
    const val DEFAULT_BASS = 600
    const val DEFAULT_SPATIAL = 600

    /**
     * Gain Penguat volume dalam milibel. Dibatasi +10 dB: di atas itu suara mudah pecah dan berisiko bagi
     * pendengaran dan speaker.
     */
    const val LOUDNESS_MAX_MB = 1000
    const val DEFAULT_LOUDNESS_MB = 300

    fun clampStrength(value: Int): Int = value.coerceIn(0, STRENGTH_MAX)

    fun clampLoudnessMb(value: Int): Int = value.coerceIn(0, LOUDNESS_MAX_MB)

    /** Nilai tersimpan kosong atau rusak memakai [default]; selain itu dibatasi ke rentang. */
    fun parseStrength(stored: String?, default: Int): Int =
        clampStrength(stored?.toIntOrNull() ?: default)

    fun parseLoudnessMb(stored: String?): Int =
        clampLoudnessMb(stored?.toIntOrNull() ?: DEFAULT_LOUDNESS_MB)

    fun percent(strength: Int): Int = (clampStrength(strength) / 10f).let { Math.round(it) }

    fun percentLabel(strength: Int): String = percent(strength).toString() + "%"

    /** 300 mB -> "+3 dB", 150 -> "+1,5 dB", 0 -> "0 dB". */
    fun gainLabel(milliBel: Int): String {
        val mb = clampLoudnessMb(milliBel)
        if (mb == 0) return "0 dB"
        val whole = mb / 100
        val tenth = (mb % 100) / 10
        return "+" + whole + (if (tenth != 0) ",$tenth" else "") + " dB"
    }
}

/** Mode Spasial (Virtualizer): nilai tersimpan, bukan konstanta Android (dipetakan di EqualizerManager). */
object SpatialMode {
    const val AUTO = 0
    const val HEADPHONE = 1   // binaural
    const val SPEAKER = 2     // transaural

    fun parse(stored: String?): Int = (stored?.toIntOrNull() ?: AUTO).let { if (it in AUTO..SPEAKER) it else AUTO }

    fun label(mode: Int): String = when (mode) {
        HEADPHONE -> "Headphone"
        SPEAKER -> "Speaker"
        else -> "Otomatis"
    }
}
