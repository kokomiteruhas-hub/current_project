package com.localify.app.domain.shortcut

/** Operasi murni atas daftar tujuan Widget Shortcut (tanpa Android): urutan dipertahankan, tanpa duplikat. */
object ShortcutWidgetList {
    fun encode(items: List<ShortcutTarget>): String = items.joinToString("\n") { ShortcutLinks.shortcutId(it) }

    /** Baris tak valid dan duplikat dibuang; urutan pertama dipertahankan. */
    fun decode(text: String?): List<ShortcutTarget> =
        text.orEmpty().lines().mapNotNull { if (it.isBlank()) null else ShortcutLinks.fromShortcutId(it) }.distinct()

    /** Menambah di akhir; false pada hasil bila sudah ada (tidak digandakan). */
    fun add(items: List<ShortcutTarget>, t: ShortcutTarget): Pair<List<ShortcutTarget>, Boolean> =
        if (t in items) items to false else (items + t) to true

    fun remove(items: List<ShortcutTarget>, t: ShortcutTarget): List<ShortcutTarget> = items.filterNot { it == t }

    /** Memindah item satu posisi ([delta] -1 naik, +1 turun); di luar batas tidak berubah. Item lain tidak terpengaruh. */
    fun move(items: List<ShortcutTarget>, t: ShortcutTarget, delta: Int): List<ShortcutTarget> {
        val i = items.indexOf(t)
        val j = i + delta
        if (i < 0 || j < 0 || j >= items.size) return items
        return items.toMutableList().also { val x = it[i]; it[i] = it[j]; it[j] = x }
    }

    const val SCRIM_DEFAULT = 35
    const val OPACITY_DEFAULT = 100
    fun clampBlur(percent: Int): Int = percent.coerceIn(0, 100)

    /** Sisi (px) tujuan pengecilan untuk blur wallpaper widget: 0% = ukuran asli (tanpa blur), 100% = sangat buram (min 16 px). */
    fun blurTargetPx(percent: Int, srcPx: Int): Int = if (clampBlur(percent) == 0) srcPx else (srcPx * (1.0 - 0.97 * clampBlur(percent) / 100.0)).toInt().coerceIn(16, srcPx)
    fun clampOpacity(percent: Int): Int = percent.coerceIn(0, 100)

    /** Alpha (0..255) lapisan latar (dasar/wallpaper) menurut opasitas latar widget; 0 = transparan penuh. Tile tidak memakainya. */
    fun layerAlpha255(opacity: Int): Int = clampOpacity(opacity) * 255 / 100

    /** Scrim bagian dari lapisan latar: intensitasnya diskalakan opasitas latar, jadi latar transparan tidak menggelapkan wallpaper Home Screen. */
    fun scrimAlpha255(scrimPercent: Int, opacity: Int): Int = clampScrim(scrimPercent) * clampOpacity(opacity) * 255 / 10_000
    fun clampScrim(percent: Int): Int = percent.coerceIn(0, 80)
}
