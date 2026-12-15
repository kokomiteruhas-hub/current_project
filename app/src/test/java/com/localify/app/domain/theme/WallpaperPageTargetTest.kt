package com.localify.app.domain.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WallpaperPageTargetTest {
    private val S = ThemeStudioLogic
    private val base = ThemePreset("localify_default", "x", global = BackgroundSpec(wallpaperId = "w_g", blur = 4, opacity = 80))

    @Test fun enablePageOverride_copiesGlobalWhole_thenIsIndependent() {
        val d = S.enablePageOverride(base, PageKey.HOME)
        assertEquals(base.global.copy(color = null), d.pages[PageKey.HOME]); assertTrue(S.hasOverride(d, PageKey.HOME))
        val e = S.setBlur(S.setZoom(d, 2.5f, PageKey.HOME), 20, PageKey.HOME)
        assertEquals(20, e.pages[PageKey.HOME]!!.blur); assertEquals(2.5f, e.pages[PageKey.HOME]!!.zoom, 0f)
        assertEquals(base.global, e.global) // Global tidak berubah
    }

    @Test fun globalChange_doesNotOverwriteOverrides_andViceVersa() {
        val d = S.setOpacity(S.enablePageOverride(S.enablePageOverride(base, PageKey.HOME), PageKey.SEARCH), 30, PageKey.SEARCH)
        val g = S.setBrightness(S.setBlur(d, 25), 40) // ubah Global
        assertEquals(80, g.pages[PageKey.HOME]!!.opacity); assertEquals(4, g.pages[PageKey.HOME]!!.blur); assertEquals(0, g.pages[PageKey.HOME]!!.brightness)
        assertEquals(30, g.pages[PageKey.SEARCH]!!.opacity)
        assertEquals(25, g.global.blur)
        val p = S.setBlur(g, 1, PageKey.HOME) // ubah satu halaman: halaman lain dan Global utuh
        assertEquals(1, p.pages[PageKey.HOME]!!.blur); assertEquals(4, p.pages[PageKey.SEARCH]!!.blur); assertEquals(25, p.global.blur)
    }

    @Test fun editingPageWithoutOverride_isNoOp_andEnableWithoutGlobalWallpaperIsNoOp() {
        assertEquals(base, S.setZoom(base, 3f, PageKey.LIBRARY))
        assertEquals(base, S.applyGesture(base, 10f, 10f, 2f, 100f, 100f, 10, 10, PageKey.LIBRARY))
        val noWall = ThemePreset("localify_default", "x")
        assertEquals(noWall, S.enablePageOverride(noWall, PageKey.HOME))
        assertNull(S.specOf(base, PageKey.HOME)); assertEquals(base.global, S.specOf(base, null))
    }

    @Test fun followGlobal_removesOnlyThatPage_resetAdjustKeepsWallpaperAndOtherSpecs() {
        val d = S.setZoom(S.enablePageOverride(S.enablePageOverride(base, PageKey.HOME), PageKey.FEED), 3f, PageKey.HOME)
        val f = S.followGlobal(d, PageKey.HOME)
        assertFalse(S.hasOverride(f, PageKey.HOME)); assertTrue(S.hasOverride(f, PageKey.FEED)); assertEquals(base.global, f.global)
        val r = S.resetAdjust(d, PageKey.HOME)
        assertEquals(BackgroundSpec(wallpaperId = "w_g"), r.pages[PageKey.HOME]); assertEquals(base.global, r.global); assertEquals(d.pages[PageKey.FEED], r.pages[PageKey.FEED])
    }

    @Test fun pageChanges_markDraftDirty_andSurviveApply() {
        val d = S.setSaturation(S.enablePageOverride(base, PageKey.NOW_PLAYING), 150, PageKey.NOW_PLAYING)
        assertTrue(S.isDirty(d, base))
        val applied = S.toApply(d)
        assertEquals(150, applied.pages[PageKey.NOW_PLAYING]!!.saturation); assertEquals(base.global.copy(color = null), applied.global)
        assertFalse(S.isDirty(S.followGlobal(d, PageKey.NOW_PLAYING), base)) // kembali ke Global = tidak kotor lagi
    }

    @Test fun pageSpecsAreIndependentInResolver_andPersistThroughJson() {
        val d = S.setBlur(S.enablePageOverride(base, PageKey.HOME), 22, PageKey.HOME)
        val meta = listOf(WallpaperMeta("w_g", "G", 10, 10, 1, 0.5f, 1L))
        val r = ResolvedWallpapers.of(d, meta)
        assertEquals(22, r.forPage(PageKey.HOME)!!.spec.blur); assertEquals(4, r.forPage(PageKey.SEARCH)!!.spec.blur) // Search mengikuti Global
        assertEquals(4, r.forPage(null)!!.spec.blur)
        val back = ThemeJson.decodePresets(ThemeJson.encodePresets(listOf(d.copy(id = "u_1", name = "T")))).single()
        assertEquals(22, back.pages[PageKey.HOME]!!.blur); assertEquals(80, back.pages[PageKey.HOME]!!.opacity); assertEquals(4, back.global.blur)
    }

    @Test fun pageGesture_targetsOnlyThatPage() {
        val d = S.enablePageOverride(base, PageKey.HOME)
        val g = S.applyGesture(d, 0f, 0f, 2f, 1000f, 1000f, 1000, 1000, PageKey.HOME)
        assertEquals(2f, g.pages[PageKey.HOME]!!.zoom, 0f); assertEquals(1f, g.global.zoom, 0f)
    }

    // ---------- Opacity: kekuatan wallpaper = opacity x (1 - scrim), linear dan monoton ----------
    @Test fun opacity_doesNotChangeScrimLuma_soStrengthIsLinearAndMonotonic() {
        val bg = 0xFF121212.toInt(); val on = 0xFFB3B3B3.toInt()
        val bgLuma = ThemeColorLogic.luminance(bg).toFloat()
        val scrims = (0..100 step 10).map { o -> WallpaperScrim.alpha(WallpaperRender.effectiveLuma(0.8f, BackgroundSpec(opacity = o), bgLuma), true, bg, on) }
        assertTrue(scrims.all { it == scrims.first() }) // scrim sama di semua opacity
        val strength = (0..100 step 10).mapIndexed { i, o -> WallpaperRender.opacityFactor(BackgroundSpec(opacity = o)) * (1f - scrims[i]) }
        assertEquals(0f, strength.first(), 0f) // 0% = tidak terlihat
        for (i in 1 until strength.size) assertTrue("naik pada ${i * 10}%", strength[i] > strength[i - 1]) // monoton naik
        val step = strength[1] - strength[0]
        for (i in 2 until strength.size) assertEquals(step, strength[i] - strength[i - 1], 1e-5f) // linear
        assertEquals(1f - scrims.last(), strength.last(), 1e-6f) // 100% = penuh (dikurangi scrim keterbacaan)
    }
}
