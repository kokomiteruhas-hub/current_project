package com.localify.app.domain.feed

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MiniLayoutTest {
    @Test fun phone360KeepsApprovedSpec() {
        val s = MiniLayout.compute(360f, MiniPlayerLayout.LEFT_TEXT)
        assertEquals(240f, s.videoWidthDp, 0f); assertEquals(135f, s.videoHeightDp, 0f)
        assertEquals(84f, s.columnWidthDp, 0f); assertTrue(s.showText); assertFalse(s.iconsOverVideo); assertEquals(3, s.titleMaxLines)
    }

    @Test fun textHiddenBelow340ButVideoStaysTheSameSize() {
        val a = MiniLayout.compute(339f, MiniPlayerLayout.LEFT_TEXT)
        assertFalse(a.showText); assertEquals(240f, a.videoWidthDp, 0f)
        val b = MiniLayout.compute(320f, MiniPlayerLayout.LEFT_TEXT)
        assertFalse(b.showText); assertEquals(240f, b.videoWidthDp, 0f)
    }

    @Test fun videoWidthDoesNotDependOnTextVisibility() {
        // video tidak berubah ukuran hanya karena teks muncul atau hilang (340 vs 339)
        assertEquals(MiniLayout.compute(340f, MiniPlayerLayout.LEFT_TEXT).videoWidthDp, MiniLayout.compute(339f, MiniPlayerLayout.LEFT_TEXT).videoWidthDp, 0f)
    }

    @Test fun textShownFrom340() {
        assertTrue(MiniLayout.compute(340f, MiniPlayerLayout.LEFT_TEXT).showText)
        assertTrue(MiniLayout.compute(411f, MiniPlayerLayout.LEFT_TEXT).showText)
    }

    @Test fun narrowScreensShrinkVideoOnlyToFitIconColumnWithFloor() {
        val s = MiniLayout.compute(300f, MiniPlayerLayout.LEFT_TEXT)
        assertTrue(s.videoWidthDp < 240f && s.videoWidthDp >= 160f); assertEquals(s.videoWidthDp * 9f / 16f, s.videoHeightDp, 1e-4f)
        assertEquals(160f, MiniLayout.compute(200f, MiniPlayerLayout.LEFT_TEXT).videoWidthDp, 0f)
    }

    @Test fun fullWidthFillsScreenMinusMarginsWithIconsOverVideo() {
        val s = MiniLayout.compute(360f, MiniPlayerLayout.FULL_WIDTH)
        assertEquals(336f, s.videoWidthDp, 0f); assertEquals(189f, s.videoHeightDp, 0f); assertTrue(s.iconsOverVideo); assertFalse(s.showText)
    }

    @Test fun aspectRatioIsAlways16by9() {
        for (w in listOf(280f, 320f, 360f, 411f, 600f)) for (l in MiniPlayerLayout.entries) { val s = MiniLayout.compute(w, l); assertEquals(16f / 9f, s.videoWidthDp / s.videoHeightDp, 1e-4f) }
    }
}
