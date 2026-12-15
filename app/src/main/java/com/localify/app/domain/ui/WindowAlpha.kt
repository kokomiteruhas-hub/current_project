package com.localify.app.domain.ui

/** Peran permukaan melayang: dialog/menu, bottom sheet, panel overlay (di atas video/halaman). */
enum class WindowRole { DIALOG, SHEET, OVERLAY }

/**
 * Opasitas bawaan window per mode tema (murni, dites JVM). Dipakai HANYA bila pengguna belum mengatur "Transparansi window"; begitu slider
 * digerakkan, nilai pengguna berlaku seragam untuk semua peran (pengaturan yang ada tetap berlaku, tidak ada sistem transparansi baru).
 *  Terang: dialog 96%, sheet 96%, overlay 94%, scrim 40%.  Gelap: dialog 94%, sheet 92%, overlay 90%, scrim 50%.
 */
object WindowAlpha {
    fun defaultAlpha(role: WindowRole, dark: Boolean): Float = when (role) {
        WindowRole.DIALOG -> if (dark) 0.94f else 0.96f
        WindowRole.SHEET -> if (dark) 0.92f else 0.96f
        WindowRole.OVERLAY -> if (dark) 0.90f else 0.94f
    }

    fun scrimAlpha(dark: Boolean): Float = if (dark) 0.50f else 0.40f

    /** Batas keterbacaan dialog dan bottom sheet aplikasi: pengaturan pengguna (min 55%, dirancang untuk jendela pemutar video) tidak menurunkannya di bawah ini. */
    const val MIN_APP_WINDOW = 0.85f

    /** Batas panel overlay/jendela video di tema TERANG (di tema gelap pengaturan pengguna berlaku penuh seperti sebelumnya). */
    const val MIN_LIGHT_OVERLAY = 0.80f

    /**
     * [custom] = nilai yang diatur pengguna (null = belum pernah diatur -> bawaan per mode/peran). Panel overlay dan jendela pemutar video
     * ([WindowRole.OVERLAY]) mengikuti nilai pengguna sepenuhnya di tema gelap (min [MIN_LIGHT_OVERLAY] di tema terang); dialog dan sheet aplikasi dijaga minimal [MIN_APP_WINDOW] agar teks tidak bertabrakan dengan isi di belakangnya.
     */
    fun effective(custom: Float?, role: WindowRole, dark: Boolean): Float {
        val v = (custom ?: defaultAlpha(role, dark)).coerceIn(0f, 1f)
        if (custom == null) return v
        return when {
            role != WindowRole.OVERLAY -> maxOf(v, MIN_APP_WINDOW)
            !dark -> maxOf(v, MIN_LIGHT_OVERLAY) // teks gelap di panel terang yang terlalu tembus bertabrakan dengan isi di belakangnya
            else -> v
        }
    }
}
