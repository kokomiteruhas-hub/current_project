package com.localify.app.domain.video

/**
 * Ulang bagian A-B di layar penuh video (ala MX Player). Murni, tanpa Android. Satu tombol berputar: atur A -> atur B (mulai mengulang) -> matikan.
 * [loopTarget] memberi posisi tujuan (A) saat pemutaran mencapai B.
 */
data class AbRepeat(val a: Long? = null, val b: Long? = null) {
    /** true bila A dan B sudah diatur: pemutaran diulang dari A saat mencapai B. */
    val active: Boolean get() = a != null && b != null

    /** Atur A di [positionMs]; B yang sudah ada dipertahankan hanya bila masih setidaknya [MIN_SPAN_MS] setelah A baru. */
    fun withA(positionMs: Long): AbRepeat {
        val na = positionMs.coerceAtLeast(0L)
        return if (b != null && b >= na + MIN_SPAN_MS) copy(a = na) else AbRepeat(a = na)
    }

    /** Atur B di [positionMs] (mulai mengulang); diabaikan bila A belum diatur atau B kurang dari [MIN_SPAN_MS] setelah A. */
    fun withB(positionMs: Long): AbRepeat = if (a != null && positionMs >= a + MIN_SPAN_MS) copy(b = positionMs) else this

    /** Posisi untuk lompat balik (A) bila [positionMs] sudah mencapai B; null bila tidak perlu. */
    fun loopTarget(positionMs: Long): Long? = if (a != null && b != null && positionMs >= b) a else null

    /** Teks singkat untuk tombol: "A-B" (mati), "A 1:20" (A diatur), "1:20-2:05" (aktif). */
    fun label(format: (Long) -> String): String = when {
        a == null -> "A-B"
        b == null -> "A ${format(a)}"
        else -> "${format(a)}-${format(b)}"
    }

    companion object {
        /** Jarak minimum A ke B (ms); lebih pendek dari ini akan menimbulkan loncatan beruntun. */
        const val MIN_SPAN_MS = 500L
    }
}
