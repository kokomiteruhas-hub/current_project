package com.localify.app.domain.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverColorsTest {
    private fun argb(r: Int, g: Int, b: Int, a: Int = 255) = (a shl 24) or (r shl 16) or (g shl 8) or b

    @Test fun colourfulCoverWinsOverGrayAndBlack() {
        val px = IntArray(100) { if (it < 70) argb(20, 20, 20) else if (it < 85) argb(128, 128, 128) else argb(220, 40, 60) }
        val t = CoverColors.dominant(px)
        assertNotNull(t)
        assertTrue(t!!.r > t.g + 100 && t.r > t.b + 100)
    }

    @Test fun grayAndBlackAndTransparent_haveNoTint() {
        assertNull(CoverColors.dominant(IntArray(50) { argb(120, 120, 120) }))
        assertNull(CoverColors.dominant(IntArray(50) { argb(0, 0, 0) }))
        assertNull(CoverColors.dominant(IntArray(50) { argb(255, 0, 0, a = 0) }))
        assertNull(CoverColors.dominant(IntArray(0)))
    }

    @Test fun brightLiftsDarkTint_andBackdropDarkens() {
        val t = CoverTint(60, 20, 20)
        val b = CoverColors.bright(t)
        assertEquals(200, maxOf(b.r, b.g, b.b))
        val d = CoverColors.backdrop(CoverTint(200, 100, 50))
        assertTrue(d.r < 60 && d.g < 30 && d.b < 15)
        assertEquals(CoverTint(220, 40, 40), CoverColors.bright(CoverTint(220, 40, 40)))
    }
}
