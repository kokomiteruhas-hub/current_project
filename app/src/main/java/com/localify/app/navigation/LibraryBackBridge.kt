package com.localify.app.navigation

/**
 * Jembatan antara tombol Kembali immersive dan tab Video/Media: bila folder di dalam pohon sedang terbuka, Kembali naik satu tingkat. (Ikon tab Your Library TIDAK lagi memakainya; ikon dahulu
 * naik satu tingkat.) Didaftarkan oleh tab selama tampil.
 */
object LibraryBackBridge {
    @Volatile var videoUp: (() -> Boolean)? = null
    @Volatile var mediaUp: (() -> Boolean)? = null

    /** true bila ketukan dipakai untuk naik satu tingkat. */
    fun tryUp(): Boolean = videoUp?.invoke() == true || mediaUp?.invoke() == true
}
