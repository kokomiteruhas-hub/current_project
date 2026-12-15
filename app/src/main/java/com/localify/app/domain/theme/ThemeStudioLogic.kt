package com.localify.app.domain.theme

/**
 * Logika murni layar Theme Studio (10.1b): draf, kesamaan tampilan, dan hasil Apply. Tidak ada Theme Engine kedua: draf adalah [ThemePreset] yang sama
 * dengan yang dipakai [ThemeResolver]/`LocalifyColorSchemes`.
 */
object ThemeStudioLogic {
    /** Id preset buatan pengguna tunggal yang menyimpan hasil kustomisasi di 10.1b (pengelolaan banyak preset menyusul di 10.1f). */
    const val CUSTOM_ID = "custom"
    const val CUSTOM_NAME = "Kustom"

    /** Tampilan sama = mode, dinamis, aksen, dan penimpaan palet sama (latar/wallpaper belum bagian 10.1b). */
    fun sameLook(a: ThemePreset, b: ThemePreset): Boolean =
        a.mode == b.mode && a.dynamic == b.dynamic && a.colors == b.colors && (a.dynamic || a.accent == b.accent) && looks(a.global) == looks(b.global) && pageSpecs(a) == pageSpecs(b)

    /** Spec halaman yang benar-benar berlaku (punya wallpaper), dijepit; entri tanpa wallpaper tidak berpengaruh pada tampilan. */
    /** Seluruh BackgroundSpec yang memengaruhi tampilan; `color` (dicadangkan, belum dirender/diedit) diabaikan agar preset lama dengan warna cadangan tidak dianggap berubah. */
    private fun looks(g: BackgroundSpec) = g.clamped().copy(color = null)

    private fun pageSpecs(p: ThemePreset): Map<PageKey, BackgroundSpec> = p.pages.filterValues { it.wallpaperId != null }.mapValues { it.value.clamped() }

    fun isDirty(draft: ThemePreset, active: ThemePreset) = !sameLook(draft, active)

    /** Kotor bila tampilan berbeda, ATAU draf dan preset aktif adalah preset berbeda sedangkan salah satunya preset pengguna (mis. duplikat bertampilan sama; 10.1f). */
    fun isDirtyIn(draft: ThemePreset, active: ThemePreset, userIds: Set<String>) =
        isDirty(draft, active) || (draft.id != active.id && (draft.id in userIds || active.id in userIds))

    /**
     * Preset yang disimpan saat Apply: bila tampilan draf sama dengan salah satu preset bawaan, preset bawaan itu yang diaktifkan (tidak ada salinan);
     * selain itu draf disimpan sebagai preset pengguna [CUSTOM_ID]. Bagian lain preset kustom yang ada (latar, halaman) dipertahankan.
     */
    fun toApply(draft: ThemePreset, existingCustom: ThemePreset? = null): ThemePreset {
        BuiltInPresets.ALL.firstOrNull { sameLook(it, draft) }?.let { return it }
        val base = existingCustom ?: ThemePreset(CUSTOM_ID, CUSTOM_NAME)
        return base.copy(id = CUSTOM_ID, name = CUSTOM_NAME, mode = draft.mode, dynamic = draft.dynamic, accent = draft.accent, colors = draft.colors, global = draft.global.clamped().let { g -> if (g.color == null) g.copy(color = base.global.color) else g }, pages = draft.pages.filterValues { it.wallpaperId != null }.mapValues { it.value.clamped() }, builtIn = false)
    }

    /**
     * Apply dengan pengelolaan preset (10.1f): bila draf berasal dari preset pengguna (id-nya ada di [userPresets], bukan bawaan), preset itu diperbarui di tempat
     * (id dan nama tetap) dan tetap preset pengguna walau tampilannya kebetulan sama dengan bawaan. Selain itu aturan [toApply] (bawaan cocok, atau "Kustom").
     */
    fun toApplyIn(draft: ThemePreset, userPresets: List<ThemePreset>): ThemePreset {
        val own = userPresets.firstOrNull { it.id == draft.id && it.id != CUSTOM_ID }
        if (own != null) return own.copy(mode = draft.mode, dynamic = draft.dynamic, accent = draft.accent, colors = draft.colors, global = draft.global.clamped(), pages = draft.pages.filterValues { it.wallpaperId != null }.mapValues { it.value.clamped() }, builtIn = false)
        return toApply(draft, userPresets.firstOrNull { it.id == CUSTOM_ID })
    }

    /** Draf awal untuk memulai Studio: salinan preset aktif. */
    fun start(config: ThemeConfig): ThemePreset = config.active()

    /** Memilih preset sebagai bahan pratinjau (hanya tampilan; id/nama draf mengikuti preset terpilih). */
    fun select(preset: ThemePreset): ThemePreset = preset

    fun setMode(d: ThemePreset, mode: ThemeMode) = d.copy(mode = mode)
    fun setDynamic(d: ThemePreset, on: Boolean) = d.copy(dynamic = on)
    fun setAccent(d: ThemePreset, argb: Int) = d.copy(accent = opaque(argb))

    /** Memilih wallpaper untuk latar global draf (null = tanpa wallpaper). Penggambarannya baru di 10.1d. */
    fun setWallpaper(d: ThemePreset, id: String?) = d.copy(global = d.global.copy(wallpaperId = id))

    /** Wallpaper khusus [page] pada draf; null = "Ikuti global" (entri halaman dihapus). Satu pengaturan untuk semua halaman detail. */
    fun setPageWallpaper(d: ThemePreset, page: PageKey, id: String?): ThemePreset =
        if (id == null) d.copy(pages = d.pages - page) else d.copy(pages = d.pages + (page to (d.pages[page] ?: BackgroundSpec()).copy(wallpaperId = id)))

    // ---------- Editor wallpaper (10.1d-2B; per halaman mandiri): penyesuaian mengubah BackgroundSpec TARGET pada draf; nilai dijepit ----------
    // [page] null = Global; PageKey = override halaman tersebut (hanya bila halaman sudah punya override; selain itu tidak ada yang diubah).
    // Global dan tiap halaman adalah entri terpisah: mengubah satu tidak memengaruhi yang lain.
    private fun adjust(d: ThemePreset, page: PageKey? = null, f: (BackgroundSpec) -> BackgroundSpec): ThemePreset =
        if (page == null) d.copy(global = f(d.global).clamped())
        else d.pages[page]?.let { cur -> d.copy(pages = d.pages + (page to f(cur).clamped())) } ?: d

    fun setZoom(d: ThemePreset, v: Float, page: PageKey? = null) = adjust(d, page) { it.copy(zoom = v) }
    fun setOffset(d: ThemePreset, x: Float, y: Float, page: PageKey? = null) = adjust(d, page) { it.copy(offsetX = x, offsetY = y) }
    fun setOffsetX(d: ThemePreset, x: Float, page: PageKey? = null) = adjust(d, page) { it.copy(offsetX = x) }
    fun setOffsetY(d: ThemePreset, y: Float, page: PageKey? = null) = adjust(d, page) { it.copy(offsetY = y) }
    fun setBlur(d: ThemePreset, v: Int, page: PageKey? = null) = adjust(d, page) { it.copy(blur = v) }
    fun setOpacity(d: ThemePreset, v: Int, page: PageKey? = null) = adjust(d, page) { it.copy(opacity = v) }
    fun setSaturation(d: ThemePreset, v: Int, page: PageKey? = null) = adjust(d, page) { it.copy(saturation = v) }
    fun setBrightness(d: ThemePreset, v: Int, page: PageKey? = null) = adjust(d, page) { it.copy(brightness = v) }
    fun setFit(d: ThemePreset, fit: WallpaperFit, page: PageKey? = null) = adjust(d, page) { it.copy(fit = fit) }

    /** Gestur pada pratinjau (cubit zoom + geser) -> draf target; lihat [WallpaperRender.applyGesture]. */
    fun applyGesture(d: ThemePreset, panX: Float, panY: Float, zoomFactor: Float, cw: Float, ch: Float, iw: Int, ih: Int, page: PageKey? = null) =
        adjust(d, page) { WallpaperRender.applyGesture(it, panX, panY, zoomFactor, cw, ch, iw, ih) }

    /** Kembalikan penyesuaian target ke default; pilihan wallpaper (dan warna cadangan) tidak berubah. */
    fun resetAdjust(d: ThemePreset, page: PageKey? = null) = adjust(d, page) { BackgroundSpec(color = it.color, wallpaperId = it.wallpaperId) }

    /** Spec target: Global bila [page] null; selain itu override halaman (null = halaman mengikuti Global). */
    fun specOf(d: ThemePreset, page: PageKey?): BackgroundSpec? = if (page == null) d.global else d.pages[page]

    /** Halaman punya konfigurasi khusus (override dengan wallpaper sendiri). */
    fun hasOverride(d: ThemePreset, page: PageKey) = d.pages[page]?.wallpaperId != null

    /**
     * Aktifkan konfigurasi khusus halaman: salinan penuh Global (wallpaper + seluruh parameter) sebagai titik awal; sesudahnya mandiri (perubahan Global tidak menimpanya).
     * Tanpa wallpaper Global tidak ada yang bisa disalin: tidak berubah (pengguna memilih wallpaper halaman lewat [setPageWallpaper]).
     */
    fun enablePageOverride(d: ThemePreset, page: PageKey): ThemePreset =
        if (hasOverride(d, page) || d.global.wallpaperId == null) d else d.copy(pages = d.pages + (page to d.global.copy(color = null).clamped()))

    /** Kembali ke "Ikuti Global": entri halaman dihapus (Global tidak disentuh). */
    fun followGlobal(d: ThemePreset, page: PageKey): ThemePreset = d.copy(pages = d.pages - page)

    /** Ada penyesuaian selain default (mengaktifkan tombol Reset). */
    fun isAdjusted(g: BackgroundSpec) = g.clamped().let { it.copy(color = null, wallpaperId = null) != BackgroundSpec() }

    /**
     * Berapa px bagian bawah daftar (atas [listTop], bawah [listBottom]) dipotong agar tidak tertutup jendela mini video yang tepi atasnya [miniTop] (semua px di sistem koordinat yang
     * sama). 0 bila jendela mini tidak tumpang tindih vertikal dengan daftar; sisa tinggi daftar minimal [minKeep] (bila mini terlalu tinggi, sebagian tumpang tindih diterima).
     */
    fun miniCut(listTop: Float, listBottom: Float, miniTop: Float, margin: Float, minKeep: Float): Float {
        if (miniTop <= listTop || miniTop >= listBottom) return 0f
        val want = listBottom - (miniTop - margin)
        val allowed = maxOf(0f, (listBottom - listTop) - minKeep)
        return want.coerceIn(0f, allowed)
    }

    enum class Field { BACKGROUND, SURFACE, SURFACE_HIGH, TEXT_SECONDARY }

    /** [argb] null = kembali ke turunan otomatis. */
    fun setColor(d: ThemePreset, field: Field, argb: Int?): ThemePreset {
        val v = argb?.let(::opaque)
        val c = d.colors
        return d.copy(colors = when (field) {
            Field.BACKGROUND -> c.copy(background = v)
            Field.SURFACE -> c.copy(surface = v)
            Field.SURFACE_HIGH -> c.copy(surfaceHigh = v)
            Field.TEXT_SECONDARY -> c.copy(textSecondary = v)
        })
    }

    fun valueOf(c: ThemeColors, field: Field): Int? = when (field) {
        Field.BACKGROUND -> c.background; Field.SURFACE -> c.surface; Field.SURFACE_HIGH -> c.surfaceHigh; Field.TEXT_SECONDARY -> c.textSecondary
    }

    private fun opaque(argb: Int) = argb or (0xFF shl 24)

    /** Palet siap pakai untuk aksen (nama, warna). */
    val ACCENT_PALETTE: List<Pair<String, Int>> = listOf(
        "Hijau" to 0xFF1DB954.toInt(), "Biru" to 0xFF4C8DFF.toInt(), "Ungu" to 0xFFB388FF.toInt(), "Merah muda" to 0xFFFF6B9D.toInt(),
        "Merah" to 0xFFE53935.toInt(), "Oranye" to 0xFFFF8A3D.toInt(), "Kuning" to 0xFFFFC107.toInt(), "Tosca" to 0xFF1DE9B6.toInt(),
        "Cyan" to 0xFF29B6F6.toInt(), "Nila" to 0xFF5C6BC0.toInt(), "Cokelat" to 0xFF8D6E63.toInt(), "Abu" to 0xFF90A4AE.toInt()
    )

    /** Palet siap pakai untuk warna latar/permukaan: gelap lalu terang. */
    val NEUTRAL_PALETTE: List<Pair<String, Int>> = listOf(
        "Hitam" to 0xFF000000.toInt(), "Arang" to 0xFF121212.toInt(), "Grafit" to 0xFF1E1E1E.toInt(), "Abu tua" to 0xFF2A2A2A.toInt(),
        "Biru malam" to 0xFF0D1B2A.toInt(), "Hijau tua" to 0xFF0B1F14.toInt(), "Ungu tua" to 0xFF1A1226.toInt(), "Putih" to 0xFFFFFFFF.toInt(),
        "Putih gading" to 0xFFF7F7F7.toInt(), "Abu muda" to 0xFFEAEAEA.toInt(), "Krem" to 0xFFFFF4E0.toInt(), "Biru muda" to 0xFFE8F1FF.toInt()
    )
}
