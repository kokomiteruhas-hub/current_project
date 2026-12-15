package com.localify.app.domain.playlist

/**
 * Aturan murni drag kartu di carousel (dites JVM). Selama drag data TIDAK diurutkan ulang: kartu yang dipegang mengikuti jari, kartu lain bergeser selebar satu
 * slot ([shift]), dan urutan baru diterapkan satu kali saat lepas ([commit]). Slot = lebar kartu + jarak; semua dihitung analitik dari posisi scroll yang dilacak
 * sendiri, bukan dari tata letak LazyRow (yang ikut bergeser mengikuti key saat urutan berubah).
 */
object CardDrag {
    /** Indeks tujuan dari posisi kiri kartu di viewport ([dragLeft]) dan posisi scroll konten ([scrollPx]). */
    fun dropIndex(dragLeft: Float, size: Float, gap: Float, pad: Float, scrollPx: Float, count: Int): Int {
        if (count <= 0 || size <= 0f) return 0
        return ((dragLeft + size / 2f + scrollPx - pad) / (size + gap)).toInt().coerceIn(0, count - 1)
    }

    /** Geseran sementara (px) kartu non-pegang di [index] saat kartu dari [from] sedang di atas [drop]. */
    fun shift(index: Int, from: Int, drop: Int, slot: Float): Float = when {
        index == from -> 0f
        from < index && index <= drop -> -slot
        drop <= index && index < from -> slot
        else -> 0f
    }

    /** Urutan akhir bila dilepas; null = tidak ada perubahan (tidak perlu menyimpan). */
    fun commit(order: List<Long>, from: Int, drop: Int): List<Long>? =
        if (from == drop || from !in order.indices) null else PlaylistRules.move(order, from, drop)

    /** Posisi kiri slot [index] di viewport. */
    fun slotLeft(index: Int, size: Float, gap: Float, pad: Float, scrollPx: Float): Float = pad + index * (size + gap) - scrollPx

    /** Auto-scroll sebesar [d] px hanya bila slot asal kartu yang dipegang tetap terlihat (bila keluar viewport, LazyRow melepas composable-nya dan gesture putus). */
    fun canAutoScroll(slotLeft: Float, d: Float, size: Float, viewportEnd: Float, margin: Float = 40f): Boolean =
        if (d > 0) slotLeft - d + size > margin else slotLeft - d < viewportEnd - margin
}
