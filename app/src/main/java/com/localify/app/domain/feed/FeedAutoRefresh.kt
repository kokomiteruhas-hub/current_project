package com.localify.app.domain.feed

/**
 * Keputusan refresh otomatis Media Feed Home saat Home kembali terlihat. Murni (tanpa Android) agar dapat diuji.
 * Penanda waktu memakai jam monoton (SystemClock.elapsedRealtime) yang diberikan pemanggil.
 */
object FeedAutoRefresh {
    /** Umur minimum feed sebelum refresh otomatis (satu konstanta, mudah diubah). */
    const val MIN_AGE_MS = 10 * 60 * 1000L

    /** [lastLoadedAtMs] <= 0 berarti belum pernah berhasil dimuat. */
    fun shouldRefresh(
        enabled: Boolean = true,
        nowMs: Long,
        lastLoadedAtMs: Long,
        started: Boolean,
        feedQueuePlaying: Boolean,
        interacting: Boolean,
        refreshInProgress: Boolean,
        minAgeMs: Long = MIN_AGE_MS
    ): Boolean {
        if (!enabled || !started || lastLoadedAtMs <= 0L) return false
        if (feedQueuePlaying || interacting || refreshInProgress) return false
        val age = nowMs - lastLoadedAtMs
        return age >= minAgeMs
    }
}
