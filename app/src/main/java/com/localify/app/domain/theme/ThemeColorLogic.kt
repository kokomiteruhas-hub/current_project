package com.localify.app.domain.theme

import kotlin.math.abs

/** Logika warna murni (ARGB opak): kontras WCAG, foreground otomatis, pencampuran. */
object ThemeColorLogic {
    const val WHITE: Int = -1 // 0xFFFFFFFF
    val DARK_TEXT: Int = 0xFF121212.toInt()

    private fun channel(c: Int, shift: Int): Double {
        val v = ((c shr shift) and 0xFF) / 255.0
        return if (v <= 0.03928) v / 12.92 else Math.pow((v + 0.055) / 1.055, 2.4)
    }

    fun luminance(argb: Int): Double = 0.2126 * channel(argb, 16) + 0.7152 * channel(argb, 8) + 0.0722 * channel(argb, 0)

    fun contrast(a: Int, b: Int): Double {
        val la = luminance(a); val lb = luminance(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    fun isDark(argb: Int) = luminance(argb) < 0.4

    /** Foreground (putih atau hampir hitam) dengan kontras terbaik di atas [bg]. */
    fun onColor(bg: Int): Int = if (contrast(WHITE, bg) >= contrast(DARK_TEXT, bg)) WHITE else DARK_TEXT

    /** Campur [from] menuju [to] sebesar [t] (0..1), hasil opak. */
    fun blend(from: Int, to: Int, t: Float): Int {
        val k = t.coerceIn(0f, 1f)
        fun mix(shift: Int): Int { val a = (from shr shift) and 0xFF; val b = (to shr shift) and 0xFF; return (a + (b - a) * k).toInt().coerceIn(0, 255) }
        return (0xFF shl 24) or (mix(16) shl 16) or (mix(8) shl 8) or mix(0)
    }

    /**
     * Geser [fg] (menuju putih di latar gelap, menuju hitam di latar terang) sampai kontras terhadap [bg] minimal [min]; tidak berubah bila sudah cukup.
     * Dipakai agar aksen tetap terlihat sebagai ikon/teks aktif.
     */
    fun ensureContrast(fg: Int, bg: Int, min: Double): Int {
        if (contrast(fg, bg) >= min) return fg
        val target = if (isDark(bg)) WHITE else 0xFF000000.toInt()
        var out = fg
        for (i in 1..20) { out = blend(fg, target, i / 20f); if (contrast(out, bg) >= min) return out }
        return out
    }

    fun nearlyEqual(a: Int, b: Int) = abs(luminance(a) - luminance(b)) < 1e-6
}

/** Token warna hasil turunan satu preset untuk satu mode (terang/gelap). Semua opak. */
data class ResolvedColors(
    val dark: Boolean,
    val primary: Int, val onPrimary: Int, val primaryContainer: Int, val onPrimaryContainer: Int,
    val background: Int, val onBackground: Int, val surface: Int, val onSurface: Int,
    val surfaceVariant: Int, val onSurfaceVariant: Int,
    val surfaceLowest: Int, val surfaceLow: Int, val surfaceContainer: Int, val surfaceHigh: Int, val surfaceHighest: Int,
    val outline: Int, val outlineVariant: Int, val error: Int, val onError: Int
)

object ThemeResolver {
    private val ERROR_DARK = 0xFFCF6679.toInt()
    private val ERROR_LIGHT = 0xFFB3261E.toInt()
    private const val MIN_ACCENT_CONTRAST = 3.0

    /** Tampilan bawaan Localify (gelap, hijau, tanpa penimpaan): [core.design] memakai skema lama persis agar identitas visual tidak berubah. */
    fun isLegacyDark(p: ThemePreset, dark: Boolean) = dark && !p.dynamic && p.accent == ThemeDefaults.GREEN && p.colors.isEmpty

    fun resolve(p: ThemePreset, dark: Boolean): ResolvedColors {
        val c = p.colors
        val bg = c.background ?: if (dark) 0xFF121212.toInt() else 0xFFF7F7F7.toInt()
        val surface = c.surface ?: if (dark) 0xFF1E1E1E.toInt() else 0xFFFFFFFF.toInt()
        val variant = c.surfaceHigh ?: if (dark) 0xFF2A2A2A.toInt() else 0xFFEAEAEA.toInt()
        val onBg = ThemeColorLogic.onColor(bg); val onSurface = ThemeColorLogic.onColor(surface)
        val secondary = ThemeColorLogic.ensureContrast(c.textSecondary ?: if (dark) 0xFFB3B3B3.toInt() else 0xFF595959.toInt(), variant, 4.5)
        val primary = ThemeColorLogic.ensureContrast(p.accent, bg, MIN_ACCENT_CONTRAST)
        val container = ThemeColorLogic.blend(surface, primary, if (dark) 0.30f else 0.22f)
        fun tone(t: Float) = ThemeColorLogic.blend(surface, onSurface, t)
        val error = if (dark) ERROR_DARK else ERROR_LIGHT
        return ResolvedColors(
            dark = dark, primary = primary, onPrimary = ThemeColorLogic.onColor(primary), primaryContainer = container, onPrimaryContainer = ThemeColorLogic.onColor(container),
            background = bg, onBackground = onBg, surface = surface, onSurface = onSurface, surfaceVariant = variant, onSurfaceVariant = secondary,
            surfaceLowest = if (dark) ThemeColorLogic.blend(bg, 0xFF000000.toInt(), 0.4f) else 0xFFFFFFFF.toInt(),
            surfaceLow = tone(0.03f), surfaceContainer = tone(0.06f), surfaceHigh = tone(0.09f), surfaceHighest = tone(0.12f),
            outline = ThemeColorLogic.blend(onSurface, surface, 0.45f), outlineVariant = tone(0.16f), error = error, onError = ThemeColorLogic.onColor(error)
        )
    }
}
