package com.localify.app.domain.playback

/**
 * Gerbang statistik putaran untuk sesi Shorts (satu pemutar dipakai bergantian): selama Shorts diputar, dan untuk SATU kali mulai item utama yang
 * dipulihkan sesudahnya, penghitung putaran/riwayat ([com.localify.app.playback.QueuePersister], VideoProgressTracker) tidak mencatat putaran.
 * Dibaca di service dan ditulis [com.localify.app.playback.PlayerManager]; keduanya satu proses.
 */
object PlaybackStatsGate {
    @Volatile var inShorts: Boolean = false
    @Volatile private var skipOnceId: String? = null

    /** Setelah pemulihan: mulai ulang item utama [mediaId] tidak dihitung sebagai putaran baru. */
    fun skipNext(mediaId: String?) { skipOnceId = mediaId; historySkipOnceId = mediaId }

    @Volatile private var historySkipOnceId: String? = null

    /** Padanan [shouldSkip] untuk History (penghitung sendiri agar tidak saling menghabiskan): true sekali untuk item utama yang dipulihkan setelah Shorts. */
    fun shouldSkipHistory(mediaId: String): Boolean {
        if (historySkipOnceId == mediaId) { historySkipOnceId = null; return true }
        return false
    }

    /** true bila putaran [mediaId] tidak boleh dicatat (sedang Shorts, atau pemulihan item utama; yang kedua dikonsumsi sekali). */
    fun shouldSkip(mediaId: String): Boolean {
        if (inShorts) return true
        if (skipOnceId == mediaId) { skipOnceId = null; return true }
        return false
    }
}
