package com.localify.app.domain.playback

/**
 * Aturan orientasi aplikasi: Potret secara default; hanya Video Player yang sedang Fullscreen boleh mengikuti sensor
 * atau pilihan pengguna. Kode mode sama dengan MainActivity.setVideoOrientation (0 otomatis, 1 lanskap, 2 potret).
 * Fungsi murni (tanpa Android) supaya semua aturan bisa dites di JVM; VideoPlayerHost satu-satunya yang menerapkannya.
 */
object OrientationPolicy {
    const val AUTO = 0
    const val LANDSCAPE = 1
    const val PORTRAIT = 2

    /** Pilihan awal setiap masuk Fullscreen: Potret, kecuali Music sedang mewarisi lanskap. */
    fun entryMode(inheritedLandscape: Boolean): Int = if (inheritedLandscape) LANDSCAPE else PORTRAIT

    /** Apakah layar penuh sedang lanskap: kunci Lanskap, atau Otomatis saat HP memang lanskap. */
    fun isLandscape(mode: Int, systemLandscape: Boolean): Boolean = mode == LANDSCAPE || (mode == AUTO && systemLandscape)

    /**
     * Lanskap diwariskan hanya bila media berganti ke Music (Next/Previous, auto-next, antrean) selagi layar penuh masih terbuka dan lanskap.
     * Menutup video (layar penuh sudah ditutup lebih dulu) atau keluar layar penuh biasa tidak mewariskan apa pun.
     */
    fun inheritsLandscape(nowIsVideo: Boolean, wasFullscreen: Boolean, landscape: Boolean): Boolean = !nowIsVideo && wasFullscreen && landscape

    /**
     * Orientasi yang harus diminta Activity; null = jangan ubah. Saat PiP tidak pernah mengubah apa pun (pilihan tetap utuh dan dipulihkan sesudah PiP).
     * Fullscreen memakai pilihan pengguna; Music yang mewarisi lanskap tetap lanskap; selain itu Potret.
     */
    fun target(inPip: Boolean, fullscreen: Boolean, mode: Int, inheritedLandscape: Boolean): Int? = when {
        inPip -> null
        fullscreen -> mode
        inheritedLandscape -> LANDSCAPE
        else -> PORTRAIT
    }
}
