package com.localify.app.domain.theme

/**
 * Wallpaper sebagai latar: id, rata-rata luminans (0..1, dihitung saat impor), mode pas ([WallpaperFit]), seluruh penyesuaian tampilan [spec] (zoom, posisi, blur, opacity,
 * saturasi, kecerahan; sudah dijepit) dan ukuran gambar tersimpan ([width] x [height], 0 = tidak diketahui). Default [spec] = tampilan lama (tanpa penyesuaian).
 */
data class WallpaperLayer(
    val id: String, val luma: Float, val fit: WallpaperFit,
    val spec: BackgroundSpec = BackgroundSpec(fit = fit), val width: Int = 0, val height: Int = 0,
    /** Berkas gambar langsung (mis. artwork lagu). null = berkas wallpaper tersimpan berdasarkan [id] (perilaku lama). */
    val sourcePath: String? = null
) {
    companion object {
        /** Lapisan untuk [preset] (latar global) bila wallpaper-nya ada di [index]; id yang tidak dikenal (terhapus/rusak) = tanpa wallpaper, tanpa error. */
        fun of(preset: ThemePreset, index: List<WallpaperMeta>): WallpaperLayer? {
            val id = preset.global.wallpaperId ?: return null
            val m = index.firstOrNull { it.id == id } ?: return null
            return from(m, preset.global)
        }

        internal fun from(m: WallpaperMeta, spec: BackgroundSpec): WallpaperLayer = spec.clamped().let { WallpaperLayer(m.id, m.luma, it.fit, it, m.width, m.height) }
    }
}

/**
 * Scrim di atas wallpaper (murni, dites JVM): warna scrim = warna LATAR tema (jadi identitas tema terjaga; gelap di tema gelap, terang di tema terang),
 * dengan opasitas otomatis dari luminans wallpaper agar teks tema ([onBackground]) tetap terbaca (kontras >= [TARGET_CONTRAST]).
 * Dijepit [MIN_ALPHA]..[MAX_ALPHA]: selalu ada scrim minimum (wallpaper ramai tetap aman) dan wallpaper tidak pernah hilang/terlalu gelap.
 * Wallpaper dihitung pesimis ([PESSIMISM]) karena rata-rata luminans menyembunyikan area yang lebih terang/gelap.
 */
// Penyetelan (halus, bukti numerik): sebelumnya MIN_ALPHA 0.35, TARGET_CONTRAST 4.5, PESSIMISM 0.15 membuat tema gelap menutup SEMUA wallpaper dengan scrim 51-78% (bahkan wallpaper sangat gelap, luma 0.05, kena 51% padahal sudah terbaca) dan tema terang 35-85%.
// Kini scrim hanya sebesar yang diperlukan: teks TERLEMAH (teks sekunder) tetap >= 3.5:1 (teks utama jauh lebih tinggi), dengan asumsi area lebih terang/gelap dari rata-rata yang lebih kecil. Wallpaper gelap di tema gelap hampir tanpa scrim (10-24%), wallpaper terang tetap diberi scrim kuat demi keterbacaan.
object WallpaperScrim {
    const val MIN_ALPHA = 0.10f
    const val MAX_ALPHA = 0.85f
    const val TARGET_CONTRAST = 3.5
    const val PESSIMISM = 0.05

    /** Abu-abu (ARGB opak) dengan luminans relatif [lum] (0..1). */
    fun grayOf(lum: Double): Int {
        val l = lum.coerceIn(0.0, 1.0)
        val s = if (l <= 0.0031308) 12.92 * l else 1.055 * Math.pow(l, 1 / 2.4) - 0.055
        val c = Math.round(s * 255).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (c shl 16) or (c shl 8) or c
    }

    /** [onBackground] = warna teks TERLEMAH yang harus tetap terbaca (teks sekunder tema, `onSurfaceVariant`), bukan teks utama. */
    fun alpha(luma: Float, themeDark: Boolean, background: Int, onBackground: Int): Float {
        val wallLum = if (themeDark) minOf(1.0, luma.toDouble() + PESSIMISM) else maxOf(0.0, luma.toDouble() - PESSIMISM)
        val wall = grayOf(wallLum)
        var a = MIN_ALPHA
        while (a <= MAX_ALPHA + 1e-4f) {
            if (ThemeColorLogic.contrast(onBackground, ThemeColorLogic.blend(wall, background, a)) >= TARGET_CONTRAST) return a
            a += 0.01f
        }
        return MAX_ALPHA
    }
}

/**
 * Wallpaper yang berlaku per halaman (10.1e): prioritas halaman > global > tema (null). [forPage] untuk halaman tanpa kunci ([PageKey]? = null) memakai global.
 * Wallpaper yang tidak valid (tidak ada di indeks atau berkas tak bisa dipakai) TIDAK masuk: halaman itu jatuh ke global, dan global yang tidak valid jatuh ke tema.
 */
data class ResolvedWallpapers(val global: WallpaperLayer?, val pages: Map<PageKey, WallpaperLayer>) {
    fun forPage(page: PageKey?): WallpaperLayer? = (page?.let { pages[it] }) ?: global

    companion object {
        val NONE = ResolvedWallpapers(null, emptyMap())

        /** [usable] = pemeriksaan berkas fisik (ada, tidak kosong, ukurannya terbaca); default menganggap semua yang ada di indeks valid (tes/pratinjau). */
        fun of(preset: ThemePreset, index: List<WallpaperMeta>, usable: (String) -> Boolean = { true }): ResolvedWallpapers {
            fun layer(spec: BackgroundSpec): WallpaperLayer? {
                val id = spec.wallpaperId ?: return null
                val m = index.firstOrNull { it.id == id } ?: return null
                return if (usable(id)) WallpaperLayer.from(m, spec) else null
            }
            val pages = HashMap<PageKey, WallpaperLayer>()
            preset.pages.forEach { (k, spec) -> layer(spec)?.let { pages[k] = it } }
            return ResolvedWallpapers(layer(preset.global), pages)
        }
    }
}
