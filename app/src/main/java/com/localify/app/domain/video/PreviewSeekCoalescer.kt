package com.localify.app.domain.video

import kotlin.math.abs

/**
 * Penggabung permintaan seek pratinjau bilah waktu (murni, dites JVM).
 *
 * Paling banyak SATU seek pratinjau berjalan. Permintaan yang datang selama seek itu berjalan hanya menyimpan tujuan TERBARU
 * (tujuan lama dibuang, dihitung di [dropped]), lalu tujuan itu dikirim setelah bingkai seek sebelumnya tampil. Pola ini sama dengan
 * penggabungan seek "scrubbing mode" Media3 1.8+ (selesaikan seek berjalan, simpan hanya yang terbaru), dibuat sendiri karena proyek
 * memakai Media3 1.4.1. Tanpa ini, geseran cepat membuat pemutar terus mengulang seek dan bingkai tidak sempat tampil.
 *
 * Permintaan yang praktis sama dengan bingkai terakhir yang sudah tampil (selisih < [minStepMs]) dilewati. Permintaan tidak tepat
 * (keyframe terdekat) tidak menggantikan bingkai tepat di posisi yang sama.
 */
class PreviewSeekCoalescer(private val minStepMs: Long = 40L) {
    data class Seek(val positionMs: Long, val exact: Boolean)

    private var inFlight: Seek? = null
    private var pending: Seek? = null
    private var lastDone: Seek? = null

    /** Jumlah tujuan yang dibuang karena digantikan tujuan lebih baru sebelum sempat dikirim. */
    var dropped = 0
        private set

    val busy: Boolean get() = inFlight != null

    /** Seek yang sedang berjalan adalah seek tepat (dekode dari keyframe sebelumnya, bisa ratusan ms). */
    val busyExact: Boolean get() = inFlight?.exact == true

    /** Permintaan baru. Mengembalikan seek yang harus dijalankan SEKARANG, atau null bila ditunda/tidak perlu. */
    fun request(positionMs: Long, exact: Boolean): Seek? {
        val s = Seek(positionMs.coerceAtLeast(0L), exact)
        if (inFlight != null) {
            if (pending != null) dropped++
            pending = s
            return null
        }
        if (covers(lastDone, s)) return null
        inFlight = s
        return s
    }

    /** Seek yang berjalan sudah selesai (bingkai tampil, gagal, atau batas waktu). Mengembalikan seek tertunda yang harus dijalankan berikutnya. */
    fun completed(): Seek? {
        if (inFlight != null) lastDone = inFlight
        inFlight = null
        val p = pending ?: return null
        pending = null
        if (covers(lastDone, p)) return null
        inFlight = p
        return p
    }

    /** Bingkai terakhir tidak lagi terlihat (permukaan gambar baru): permintaan berikutnya selalu dikirim walau posisinya sama. */
    fun invalidateShown() { lastDone = null }

    /** Lupakan semuanya (gestur selesai atau pemutar dihentikan). */
    fun reset() { inFlight = null; pending = null; lastDone = null }

    /** true bila bingkai [shown] sudah mewakili permintaan [s]. */
    private fun covers(shown: Seek?, s: Seek): Boolean =
        shown != null && abs(shown.positionMs - s.positionMs) < minStepMs && (shown.exact || !s.exact)
}
