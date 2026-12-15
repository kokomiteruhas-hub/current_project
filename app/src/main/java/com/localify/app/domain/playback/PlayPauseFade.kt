package com.localify.app.domain.playback

/**
 * Kurva fade untuk putar dan jeda (volume naik halus saat memutar, turun halus sebelum jeda). Murni dan dapat
 * dites tanpa pemutar. Kurva kuadrat dipakai karena telinga merasakan volume secara logaritmik: kurva linear
 * terdengar "terlambat" di awal fade-in dan "terlalu cepat hilang" di akhir fade-out.
 */
object PlayPauseFade {
    /** Pilihan durasi di Pengaturan (milidetik). 0 = mati. */
    val OPTIONS_MS: List<Int> = listOf(0, 300, 500, 1_000, 1_500, 2_000)
    const val MAX_MS = 5_000

    fun clampMs(ms: Int): Int = ms.coerceIn(0, MAX_MS)

    /** Durasi fade-in lagu PERTAMA sesi playback baru bila fade putar/jeda mati (bawaan); dengan fade putar/jeda hidup memakai durasi itu. */
    const val INITIAL_FADE_MS = 1_200L

    fun initialFadeMs(userMs: Int): Long = if (userMs > 0) clampMs(userMs).toLong() else INITIAL_FADE_MS

    /** Faktor volume saat fade-in: 0 di awal, 1 di akhir. */
    fun fadeIn(elapsedMs: Long, durationMs: Long): Float {
        if (durationMs <= 0L) return 1f
        val t = (elapsedMs.toFloat() / durationMs).coerceIn(0f, 1f)
        return t * t
    }

    /** Faktor volume saat fade-out: 1 di awal, 0 di akhir. */
    fun fadeOut(elapsedMs: Long, durationMs: Long): Float {
        if (durationMs <= 0L) return 0f
        val t = (elapsedMs.toFloat() / durationMs).coerceIn(0f, 1f)
        return (1f - t) * (1f - t)
    }

    /** Teks pilihan untuk Pengaturan (mis. 500 -> "0,5 dtk", 0 -> "Mati"). */
    fun label(ms: Int): String = when {
        ms <= 0 -> "Mati"
        ms % 1000 == 0 -> "${ms / 1000} dtk"
        else -> "${ms / 1000},${(ms % 1000) / 100} dtk"
    }
}
