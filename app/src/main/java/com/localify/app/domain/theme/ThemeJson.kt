package com.localify.app.domain.theme

/**
 * Serialisasi/parse/validasi konfigurasi tema (murni). Parse TOLERAN: data korup atau versi tak dikenal tidak pernah melempar; nilai di luar rentang dijepit,
 * warna tak sah diabaikan (null = turunan), preset tak sah dibuang. Dipakai penyimpanan DataStore dan (10.1g) Export/Import.
 */
object ThemeJson {
    const val MAX_USER_PRESETS = 50
    private const val MAX_NAME = 40
    private const val MAX_ID = 64

    fun colorToHex(argb: Int): String = "#%06X".format(argb and 0xFFFFFF)

    /** "#RRGGBB" atau "#AARRGGBB" (alfa diabaikan: warna tema selalu opak); selain itu null. */
    fun parseColor(s: Any?): Int? {
        val t = (s as? String)?.trim() ?: return null
        if (!t.startsWith("#")) return null
        val hex = t.substring(1)
        if (hex.length != 6 && hex.length != 8) return null
        val v = hex.toLongOrNull(16) ?: return null
        return (0xFF000000L or (v and 0xFFFFFF)).toInt()
    }

    // ---------- tulis ----------
    fun presetToMap(p: ThemePreset): Map<String, Any?> = linkedMapOf(
        "id" to p.id, "name" to p.name, "mode" to p.mode.name, "dynamic" to p.dynamic, "accent" to colorToHex(p.accent),
        "colors" to linkedMapOf(
            "background" to p.colors.background?.let(::colorToHex), "surface" to p.colors.surface?.let(::colorToHex),
            "surfaceHigh" to p.colors.surfaceHigh?.let(::colorToHex), "textSecondary" to p.colors.textSecondary?.let(::colorToHex)
        ),
        "global" to backgroundToMap(p.global),
        "pages" to p.pages.entries.associate { (k, v) -> k.name to backgroundToMap(v) }
    )

    private fun backgroundToMap(b: BackgroundSpec): Map<String, Any?> = linkedMapOf(
        "color" to b.color?.let(::colorToHex), "wallpaperId" to b.wallpaperId, "fit" to b.fit.name, "zoom" to b.zoom, "offsetX" to b.offsetX, "offsetY" to b.offsetY,
        "blur" to b.blur, "brightness" to b.brightness, "opacity" to b.opacity, "saturation" to b.saturation
    )

    fun encodePresets(presets: List<ThemePreset>): String = MiniJson.write(presets.filterNot { it.builtIn }.map(::presetToMap))

    /** Dokumen ekspor (10.1g): hanya konfigurasi, tanpa gambar. */
    fun encodeDocument(presets: List<ThemePreset>, activeId: String): String =
        MiniJson.write(linkedMapOf("schemaVersion" to ThemeDefaults.SCHEMA, "active" to activeId, "presets" to presets.filterNot { it.builtIn }.map(::presetToMap)))

    // ---------- baca ----------
    @Suppress("UNCHECKED_CAST")
    private fun asMap(v: Any?): Map<String, Any?>? = v as? Map<String, Any?>
    private fun num(v: Any?): Double? = (v as? Double)

    private inline fun <reified E : Enum<E>> enumOf(v: Any?, default: E): E = enumValues<E>().firstOrNull { it.name == v } ?: default

    private fun parseBackground(v: Any?): BackgroundSpec {
        val m = asMap(v) ?: return BackgroundSpec()
        return BackgroundSpec(
            color = parseColor(m["color"]), wallpaperId = (m["wallpaperId"] as? String)?.takeIf { it.isNotBlank() && it.length <= MAX_ID },
            fit = enumOf(m["fit"], WallpaperFit.FILL),
            zoom = num(m["zoom"])?.toFloat() ?: 1f, offsetX = num(m["offsetX"])?.toFloat() ?: 0f, offsetY = num(m["offsetY"])?.toFloat() ?: 0f,
            blur = num(m["blur"])?.toInt() ?: 0, brightness = num(m["brightness"])?.toInt() ?: 0,
            opacity = num(m["opacity"])?.toInt() ?: 100, saturation = num(m["saturation"])?.toInt() ?: 100
        ).clamped()
    }

    /** null = preset tak sah (id/nama kosong atau bentuk salah). */
    fun parsePreset(v: Any?): ThemePreset? {
        val m = asMap(v) ?: return null
        val id = (m["id"] as? String)?.trim()?.takeIf { it.isNotEmpty() && it.length <= MAX_ID } ?: return null
        val name = (m["name"] as? String)?.trim()?.takeIf { it.isNotEmpty() }?.take(MAX_NAME) ?: return null
        val c = asMap(m["colors"])
        val pages = HashMap<PageKey, BackgroundSpec>()
        asMap(m["pages"])?.forEach { (k, x) -> PageKey.entries.firstOrNull { it.name == k }?.let { pages[it] = parseBackground(x) } }
        return ThemePreset(
            id = id, name = name, mode = enumOf(m["mode"], ThemeMode.DARK), dynamic = m["dynamic"] == true,
            accent = parseColor(m["accent"]) ?: ThemeDefaults.GREEN,
            colors = ThemeColors(parseColor(c?.get("background")), parseColor(c?.get("surface")), parseColor(c?.get("surfaceHigh")), parseColor(c?.get("textSecondary"))),
            global = parseBackground(m["global"]), pages = pages, builtIn = false
        )
    }

    /** Daftar preset pengguna: preset tak sah, id ganda, dan id yang bertabrakan dengan preset bawaan dibuang; maksimal [MAX_USER_PRESETS]. */
    fun decodePresets(json: String?): List<ThemePreset> {
        val list = MiniJson.parse(json) as? List<*> ?: return emptyList()
        val seen = HashSet<String>(); val out = ArrayList<ThemePreset>()
        for (x in list) {
            val p = parsePreset(x) ?: continue
            if (BuiltInPresets.byId(p.id) != null || !seen.add(p.id)) continue
            out += p
            if (out.size >= MAX_USER_PRESETS) break
        }
        return out
    }

    /** Dokumen ekspor -> konfigurasi; null bila bukan dokumen tema yang sah atau versi lebih baru dari yang dikenal. */
    fun decodeDocument(json: String?): ThemeConfig? {
        val m = asMap(MiniJson.parse(json)) ?: return null
        val version = num(m["schemaVersion"])?.toInt() ?: return null
        if (version < 1 || version > ThemeDefaults.SCHEMA) return null
        val presets = decodePresets(MiniJson.write(m["presets"]))
        val active = (m["active"] as? String) ?: ThemeDefaults.DEFAULT_ID
        return ThemeConfig(active, presets)
    }

    /** Dari nilai tersimpan DataStore; apa pun yang rusak menghasilkan bawaan. */
    fun decodeStored(active: String?, presetsJson: String?): ThemeConfig = ThemeConfig(active?.takeIf { it.isNotBlank() } ?: ThemeDefaults.DEFAULT_ID, decodePresets(presetsJson))
}
