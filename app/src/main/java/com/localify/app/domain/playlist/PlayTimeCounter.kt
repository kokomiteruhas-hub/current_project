package com.localify.app.domain.playlist

/**
 * Aturan satu hitungan putar video (SATU penghitung global per video, dipakai semua layar). Waktu yang dikumpulkan adalah waktu putar
 * NYATA (jeda tidak menambah; seek tidak menambah). Mencapai [thresholdMs] = tepat satu hitungan per kemunculan; video yang lebih pendek
 * dari [thresholdMs] dihitung saat selesai, asal benar-benar diputar (>= setengah durasi). [reset] dipanggil tiap kemunculan baru
 * (ganti item, ulang, putar ulang setelah selesai), sehingga putar ulang yang memenuhi syarat dihitung baru; melanjutkan setelah jeda
 * tidak mereset.
 */
class PlayTimeCounter(private val thresholdMs: Long = THRESHOLD_MS) {
    private var accumulatedMs = 0L
    private var counted = false

    val accumulated: Long get() = accumulatedMs

    /**
     * Tambahkan [deltaMs] waktu putar nyata. Mengembalikan true tepat sekali, saat ambang terlewati. Bila durasi video ([durationMs]) diketahui dan
     * lebih pendek dari [thresholdMs] (berapa pun, mis. 5/10/15 dtk), ambangnya = separuh durasi (min 1 dtk): tercatat tanpa menunggu selesai/looping.
     */
    fun addPlaying(deltaMs: Long, durationMs: Long = 0L): Boolean {
        if (deltaMs <= 0 || counted) return false
        accumulatedMs += deltaMs
        val need = if (durationMs in 1 until thresholdMs) maxOf(1_000L, durationMs / 2) else thresholdMs
        if (accumulatedMs >= need) { counted = true; return true }
        return false
    }

    /** Video selesai alami. true bila video pendek (< ambang) dan sudah diputar sungguhan namun belum terhitung. */
    fun onEnded(durationMs: Long): Boolean {
        if (counted || durationMs <= 0 || durationMs >= thresholdMs) return false
        if (accumulatedMs < durationMs / 2) return false
        counted = true
        return true
    }

    fun reset() { accumulatedMs = 0L; counted = false }

    companion object { const val THRESHOLD_MS = 30_000L }
}
