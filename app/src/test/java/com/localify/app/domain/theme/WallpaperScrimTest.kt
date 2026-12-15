package com.localify.app.domain.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WallpaperScrimTest {
    private val darkBg = 0xFF121212.toInt(); private val darkOn = 0xFFB3B3B3.toInt() // teks sekunder gelap
    private val lightBg = 0xFFF7F7F7.toInt(); private val lightOn = 0xFF595959.toInt() // teks sekunder terang

    @Test fun alpha_alwaysWithinMinMax_forAllLumaAndModes() {
        for (l in listOf(0f, 0.05f, 0.2f, 0.5f, 0.8f, 1f)) {
            val d = WallpaperScrim.alpha(l, true, darkBg, darkOn); val t = WallpaperScrim.alpha(l, false, lightBg, lightOn)
            assertTrue("dark $l=$d", d in WallpaperScrim.MIN_ALPHA..WallpaperScrim.MAX_ALPHA)
            assertTrue("light $l=$t", t in WallpaperScrim.MIN_ALPHA..WallpaperScrim.MAX_ALPHA)
        }
    }

    @Test fun darkTheme_darkWallpaper_getsMinimumScrim_brightWallpaper_gets_more() {
        assertTrue(WallpaperScrim.alpha(0.01f, true, darkBg, darkOn) < WallpaperScrim.alpha(0.9f, true, darkBg, darkOn))
        assertTrue(WallpaperScrim.alpha(0.0f, true, darkBg, 0xFFFFFFFF.toInt()) == WallpaperScrim.MIN_ALPHA) // teks putih penuh di wallpaper hitam: cukup scrim minimum
        assertTrue(WallpaperScrim.alpha(0.9f, true, darkBg, darkOn) > WallpaperScrim.alpha(0.3f, true, darkBg, darkOn))
    }

    @Test fun lightTheme_darkWallpaper_getsMoreScrim_thanBrightOne() {
        assertTrue(WallpaperScrim.alpha(0.02f, false, lightBg, lightOn) > WallpaperScrim.alpha(0.9f, false, lightBg, lightOn))
    }

    @Test fun alpha_isMonotonic_inBrightness_forDarkTheme() {
        var prev = 0f
        for (i in 0..20) { val a = WallpaperScrim.alpha(i / 20f, true, darkBg, darkOn); assertTrue(a >= prev - 1e-6f); prev = a }
    }

    @Test fun result_meetsTargetContrast_atPessimisticWallpaper_exceptCap() {
        for (l in listOf(0f, 0.1f, 0.3f, 0.6f, 1f)) for (dark in listOf(true, false)) {
            val bg = if (dark) darkBg else lightBg; val on = if (dark) darkOn else lightOn
            val a = WallpaperScrim.alpha(l, dark, bg, on)
            val wallLum = if (dark) minOf(1.0, l + WallpaperScrim.PESSIMISM) else maxOf(0.0, l - WallpaperScrim.PESSIMISM)
            val c = ThemeColorLogic.contrast(on, ThemeColorLogic.blend(WallpaperScrim.grayOf(wallLum), bg, a))
            assertTrue("l=$l dark=$dark a=$a c=$c", c >= WallpaperScrim.TARGET_CONTRAST || a >= WallpaperScrim.MAX_ALPHA - 0.011f)
        }
    }

    @Test fun grayOf_matchesLuminance() {
        assertEquals(0xFF000000.toInt(), WallpaperScrim.grayOf(0.0)); assertEquals(0xFFFFFFFF.toInt(), WallpaperScrim.grayOf(1.0))
        assertEquals(0.2, ThemeColorLogic.luminance(WallpaperScrim.grayOf(0.2)), 0.01)
    }

    @Test fun wallpaperIsNeverScrimmedAway_evenForPathologicalInputs() {
        assertTrue(WallpaperScrim.alpha(1f, true, darkBg, darkOn) <= WallpaperScrim.MAX_ALPHA)
        assertTrue(WallpaperScrim.alpha(0f, false, lightBg, lightOn) <= WallpaperScrim.MAX_ALPHA)
    }

    @Test fun layerOf_knownIdOnly_unknownOrNone_isNull_andFitFromSpec() {
        val index = listOf(WallpaperMeta("w_a", "A", 10, 10, 1, 0.3f, 1L))
        val withWp = ThemePreset("u", "K", global = BackgroundSpec(wallpaperId = "w_a", fit = WallpaperFit.FIT))
        assertEquals(WallpaperLayer("w_a", 0.3f, WallpaperFit.FIT, BackgroundSpec(wallpaperId = "w_a", fit = WallpaperFit.FIT), 10, 10), WallpaperLayer.of(withWp, index))
        assertNull(WallpaperLayer.of(withWp, emptyList())) // wallpaper terhapus: tanpa error
        assertNull(WallpaperLayer.of(withWp.copy(global = BackgroundSpec(wallpaperId = "w_zzz")), index))
        assertNull(WallpaperLayer.of(BuiltInPresets.DEFAULT, index)) // preset bawaan tanpa wallpaper
    }

    @Test fun tunedScrim_darkWallpaperInDarkTheme_staysNatural_brightStillProtected_monotonic() {
        val r = ThemeResolver.resolve(BuiltInPresets.DEFAULT, true)
        val dark = WallpaperScrim.alpha(0.05f, true, r.background, r.onSurfaceVariant)
        assertTrue("wallpaper gelap di tema gelap hampir tanpa scrim: $dark", dark <= 0.20f) // sebelumnya 0,51
        val bright = WallpaperScrim.alpha(0.9f, true, r.background, r.onSurfaceVariant)
        assertTrue("wallpaper terang tetap diberi scrim kuat: $bright", bright >= 0.60f && bright <= WallpaperScrim.MAX_ALPHA)
        var prev = 0f
        for (l in listOf(0.05f, 0.1f, 0.2f, 0.3f, 0.5f, 0.8f, 0.95f)) { val a = WallpaperScrim.alpha(l, true, r.background, r.onSurfaceVariant); assertTrue("monoton naik di tema gelap", a >= prev); prev = a }
        // teks terlemah tetap >= TARGET pada semua luma (selain batas MAX_ALPHA)
        for (l in listOf(0.05f, 0.3f, 0.6f, 0.95f)) {
            val a = WallpaperScrim.alpha(l, true, r.background, r.onSurfaceVariant)
            val wall = WallpaperScrim.grayOf(minOf(1.0, l + WallpaperScrim.PESSIMISM))
            assertTrue("l=$l", ThemeColorLogic.contrast(r.onSurfaceVariant, ThemeColorLogic.blend(wall, r.background, a)) >= WallpaperScrim.TARGET_CONTRAST || a >= WallpaperScrim.MAX_ALPHA - 0.011f)
        }
    }
}
