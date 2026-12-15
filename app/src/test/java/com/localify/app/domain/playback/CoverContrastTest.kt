package com.localify.app.domain.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverContrastTest {
    private fun argb(r: Int, g: Int, b: Int, a: Int = 255) = (a shl 24) or (r shl 16) or (g shl 8) or b
    private fun solid(w: Int, h: Int, r: Int, g: Int, b: Int) = IntArray(w * h) { argb(r, g, b) }
    private fun noisy(w: Int, h: Int, seed: Int): IntArray {
        var s = seed
        return IntArray(w * h) { s = s * 1103515245 + 12345; val v = (s ushr 16) and 0xFF; argb(v, 255 - v, v / 2) }
    }
    private val cyan = AuroraPalette.resolve(VisualizerPlayer.MUSIC, ColorMode.PALETTE, VisualizerPalette.CYAN_TEAL, 0, null)

    // ---- analisis pita ----
    @Test fun analyze_whiteCover_isBrightAndFlat() {
        val b = CoverContrast.analyze(solid(48, 48, 255, 255, 255), 48, 48)!!
        val r = b.region(0f, 1f)
        assertTrue(r.mean > 0.95f); assertTrue(r.busy < 0.01f)
    }

    @Test fun analyze_blackCover_isDarkAndFlat() {
        val r = CoverContrast.analyze(solid(48, 48, 0, 0, 0), 48, 48)!!.region(0f, 1f)
        assertTrue(r.mean < 0.01f); assertTrue(r.busy < 0.01f)
    }

    @Test fun analyze_noisyCover_isBusy() {
        val r = CoverContrast.analyze(noisy(48, 48, 7), 48, 48)!!.region(0f, 1f)
        assertTrue("warna ramai: busy=${r.busy}", r.busy > CoverContrast.BUSY_FREE)
        var s = 3; val hard = IntArray(48 * 48) { s = s * 1103515245 + 12345; if (((s ushr 16) and 1) == 0) argb(0, 0, 0) else argb(255, 255, 255) }
        val h = CoverContrast.analyze(hard, 48, 48)!!.region(0f, 1f)
        assertTrue("hitam-putih tajam: busy=${h.busy}", h.busy > 0.3f)
        assertTrue(CoverContrast.scrimAlpha(h) > CoverContrast.scrimAlpha(r))
    }

    @Test fun analyze_gradientCover_busyFromBetweenBands_andRegionsDiffer() {
        val w = 48; val h = 48
        val px = IntArray(w * h) { val y = it / w; val v = y * 255 / (h - 1); argb(v, v, v) } // hitam di atas, putih di bawah
        val b = CoverContrast.analyze(px, w, h)!!
        val top = b.region(0f, 0.3f); val bottom = b.region(0.7f, 1f)
        assertTrue(top.mean < 0.2f && bottom.mean > 0.6f)
        assertTrue("seluruh sampul ramai karena gradasi tinggi", b.region(0f, 1f).busy > 0.2f)
    }

    @Test fun analyze_rejectsEmptyOrShortArrays_andIgnoresTransparentPixels() {
        assertNull(CoverContrast.analyze(IntArray(0), 0, 0)); assertNull(CoverContrast.analyze(IntArray(5), 4, 4))
        val trans = IntArray(16) { argb(255, 255, 255, 0) }
        assertNotNull(CoverContrast.analyze(trans, 4, 4)) // tidak crash
    }

    @Test fun regionFor_followsPositionAndSize() {
        val t = CoverContrast.regionFor(VisualizerPosition.TOP, VisualizerSize.MEDIUM)
        assertEquals(0f, t.first, 1e-4f); assertEquals(0.42f, t.second, 1e-4f)
        val bt = CoverContrast.regionFor(VisualizerPosition.BOTTOM, VisualizerSize.MEDIUM)
        assertEquals(0.58f, bt.first, 1e-4f); assertEquals(1f, bt.second, 1e-4f)
        val c = CoverContrast.regionFor(VisualizerPosition.CENTER, VisualizerSize.LARGE)
        assertEquals(0.5f - 0.275f, c.first, 1e-4f); assertEquals(0.5f + 0.275f, c.second, 1e-4f)
    }

    // ---- nada adaptif: terang, gelap, serupa, ramai, kontras tinggi ----
    @Test fun adaptTone_guaranteesContrastOnWhiteBlackMidAndColoredBackgrounds() {
        val covers = listOf(
            "putih" to 1.0, "hitam" to 0.0, "abu tengah" to 0.18, "abu terang" to 0.45, "biru tua" to 0.03,
            "kuning terang" to 0.85, "merah" to 0.21, "cyan serupa" to AuroraPalette.luminance(CoverTint(0, 188, 212))
        )
        for ((name, bg) in covers) for (c in listOf(cyan.low, cyan.high, cyan.glow)) {
            val t = CoverContrast.adaptTone(c, bg)
            assertTrue("$name: kontras ${CoverContrast.contrast(t, bg)}", CoverContrast.contrast(t, bg) >= CoverContrast.TARGET - 0.01)
        }
    }

    @Test fun adaptTone_leavesAlreadyContrastingColorsUntouched_andKeepsHue() {
        val c = CoverTint(0, 188, 212)
        assertEquals(c, CoverContrast.adaptTone(c, 0.0))
        val onWhite = CoverContrast.adaptTone(c, 1.0)
        assertTrue("menggelapkan, hue cyan terjaga", onWhite.r < onWhite.b && onWhite.g > onWhite.r && AuroraPalette.luminance(onWhite) < AuroraPalette.luminance(c))
    }

    @Test fun adaptTone_similarColorToCover_stillSeparates() {
        val cover = CoverTint(0, 150, 170)
        val bg = AuroraPalette.luminance(cover)
        val t = CoverContrast.adaptTone(CoverTint(0, 150, 170), bg)
        assertTrue(CoverContrast.contrast(t, bg) >= CoverContrast.TARGET - 0.01)
    }

    @Test fun adapt_appliesToAllThreeColors() {
        val r = RegionStats(0.95f, 0.02f)
        val a = CoverContrast.adapt(cyan, r)
        for (t in listOf(a.low, a.high, a.glow)) assertTrue(CoverContrast.contrast(t, 0.95) >= CoverContrast.TARGET - 0.01)
    }

    // ---- scrim adaptif ----
    @Test fun scrimAlpha_zeroForFlatCovers_growsWithBusyness_andIsCapped() {
        assertEquals(0f, CoverContrast.scrimAlpha(RegionStats(0.9f, 0.02f)), 0f)   // putih rata
        assertEquals(0f, CoverContrast.scrimAlpha(RegionStats(0.02f, 0.05f)), 0f)  // hitam rata
        val mid = CoverContrast.scrimAlpha(RegionStats(0.4f, 0.25f)); val high = CoverContrast.scrimAlpha(RegionStats(0.4f, 0.45f))
        assertTrue(mid > 0f && high > mid)
        assertEquals(CoverContrast.MAX_SCRIM, CoverContrast.scrimAlpha(RegionStats(0.4f, 5f)), 0f)
        assertTrue("sampul tetap fokus", CoverContrast.MAX_SCRIM <= 0.5f)
    }

    @Test fun scrimTone_darkWhenBarsBrighterThanCover_lightOtherwise() {
        assertTrue(CoverContrast.scrimIsDark(CoverTint(200, 255, 220), RegionStats(0.3f, 0.3f)))
        assertFalse(CoverContrast.scrimIsDark(CoverTint(10, 60, 70), RegionStats(0.7f, 0.3f)))
    }

    // ---- sistem Latar tidak mengubah warna ----
    @Test fun backgroundLabels_areNewButStoredValuesAreUnchanged() {
        assertEquals("none", VisualizerBackground.NONE.stored); assertEquals("dim", VisualizerBackground.DIM.stored); assertEquals("gradient", VisualizerBackground.GRADIENT.stored)
        assertEquals("Mati", VisualizerBackground.NONE.label); assertEquals("Kaca", VisualizerBackground.DIM.label); assertEquals("Adaptif", VisualizerBackground.GRADIENT.label)
        assertEquals(VisualizerBackground.GRADIENT, VisualizerBackground.fromStored(null)) // bawaan Adaptif
        assertEquals(VisualizerBackground.DIM, VisualizerBackground.fromStored("dim"))     // nilai lama tetap terbaca
    }
}
