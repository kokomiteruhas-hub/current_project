package com.localify.app.domain.theme

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** Halaman yang dapat memiliki latar sendiri (10.1e). FEED = panel Media Feed, NOW_PLAYING = layar Sedang Diputar (musik dan video mode kotak); keduanya bukan route NavHost, latarnya dipasang oleh lapisan masing-masing. */
enum class PageKey { HOME, SEARCH, LIBRARY, SETTINGS, DETAIL, FEED, NOW_PLAYING }

enum class WallpaperFit { FIT, FILL }

/**
 * Latar. 10.1a hanya memakai [color]; kolom wallpaper dicadangkan (non-destruktif: asli pengguna tidak diubah, hanya parameter) untuk 10.1c-e.
 * Semua nilai dijepit oleh [clamped].
 */
data class BackgroundSpec(
    val color: Int? = null,
    val wallpaperId: String? = null,
    val fit: WallpaperFit = WallpaperFit.FILL,
    val zoom: Float = 1f,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    val blur: Int = 0,
    val brightness: Int = 0,
    val opacity: Int = 100,
    val saturation: Int = 100
) {
    fun clamped() = copy(
        zoom = zoom.coerceIn(1f, 4f), offsetX = offsetX.coerceIn(-1f, 1f), offsetY = offsetY.coerceIn(-1f, 1f),
        blur = blur.coerceIn(0, 25), brightness = brightness.coerceIn(-50, 50), opacity = opacity.coerceIn(0, 100), saturation = saturation.coerceIn(0, 200)
    )
}

/** Penimpasan palet (ARGB opak); null = turunan dari mode dan aksen. */
data class ThemeColors(val background: Int? = null, val surface: Int? = null, val surfaceHigh: Int? = null, val textSecondary: Int? = null) {
    val isEmpty get() = background == null && surface == null && surfaceHigh == null && textSecondary == null
}

data class ThemePreset(
    val id: String,
    val name: String,
    val mode: ThemeMode = ThemeMode.DARK,
    /** Dynamic Color (Android 12+/API 31+): warna dari wallpaper sistem; diabaikan di API < 31. */
    val dynamic: Boolean = false,
    val accent: Int = ThemeDefaults.GREEN,
    val colors: ThemeColors = ThemeColors(),
    val global: BackgroundSpec = BackgroundSpec(),
    val pages: Map<PageKey, BackgroundSpec> = emptyMap(),
    val builtIn: Boolean = false
)

object ThemeDefaults {
    const val SCHEMA = 1
    const val DEFAULT_ID = "localify_default"
    val GREEN: Int = 0xFF1DB954.toInt()
}

/** Preset bawaan (hidup di kode, tidak disimpan). Bawaan Localify = tampilan gelap-hijau yang ada sebelum Theme Studio. */
object BuiltInPresets {
    val DEFAULT = ThemePreset(ThemeDefaults.DEFAULT_ID, "Localify (gelap)", ThemeMode.DARK, builtIn = true)
    val LIGHT = ThemePreset("localify_light", "Localify (terang)", ThemeMode.LIGHT, builtIn = true)
    val SYSTEM = ThemePreset("localify_system", "Ikuti sistem", ThemeMode.SYSTEM, builtIn = true)
    val DYNAMIC = ThemePreset("localify_dynamic", "Dinamis (Material You)", ThemeMode.SYSTEM, dynamic = true, builtIn = true)
    val BLUE = ThemePreset("localify_blue", "Biru malam", ThemeMode.DARK, accent = 0xFF4C8DFF.toInt(), builtIn = true)
    val PURPLE = ThemePreset("localify_purple", "Ungu", ThemeMode.DARK, accent = 0xFFB388FF.toInt(), builtIn = true)
    val ALL = listOf(DEFAULT, LIGHT, SYSTEM, DYNAMIC, BLUE, PURPLE)
    fun byId(id: String?) = ALL.firstOrNull { it.id == id }
}

/** Konfigurasi tersimpan: id preset aktif + preset buatan pengguna. Preset aktif yang tidak dikenal jatuh ke bawaan (tanpa melempar). */
data class ThemeConfig(
    val activePresetId: String = ThemeDefaults.DEFAULT_ID,
    val userPresets: List<ThemePreset> = emptyList()
) {
    fun allPresets(): List<ThemePreset> = BuiltInPresets.ALL + userPresets
    fun active(): ThemePreset = userPresets.firstOrNull { it.id == activePresetId } ?: BuiltInPresets.byId(activePresetId) ?: BuiltInPresets.DEFAULT
}
