package com.localify.app.domain.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MiniPlacementTest {
    private val safe = PRect(0f, 100f, 1000f, 2000f)
    private fun f(top: Float?) = MiniPlacement.follow(safe, 300f, 170f, 20f, top)

    @Test fun normalPositionWhenSectionNotVisible() {
        val r = f(null)!!
        assertEquals(1980f, r.bottom); assertEquals(680f, r.left); assertEquals(1810f, r.top)
    }

    @Test fun staysNormalWhileSectionStillBelowMini() {
        assertEquals(f(null), f(2100f))
    }

    @Test fun movesUpProportionallyAsSectionRises() {
        val a = f(1800f)!!; val b = f(1500f)!!
        assertTrue(b.bottom < a.bottom && a.bottom < 1980f)
        assertTrue(a.bottom <= 1800f - 20f && b.bottom <= 1500f - 20f) // tidak menutupi section
    }

    @Test fun shrinksWhenSpaceIsShortThenHides() {
        val r = f(100f + 20f + 120f + 20f)!! // ruang 120 < 170
        assertTrue(r.height < 170f && r.height >= 170f * MiniPlacement.MIN_SCALE)
        assertEquals(r.width / r.height, 300f / 170f, 0.01f)
        assertNull(f(100f + 20f + 60f + 20f))
        assertNull(f(50f)) // section di atas layar: tidak ada ruang
    }

    @Test fun smallScrollDoesNotJitter() {
        assertEquals(f(1500f), f(1503f)) // kuantisasi
    }

    @Test fun neverLeavesSafeArea() {
        for (t in listOf(null, 2100f, 1900f, 1000f, 400f, 300f)) f(t)?.let { assertTrue(it.top >= safe.top && it.bottom <= safe.bottom && it.right <= safe.right && it.left >= safe.left) }
    }
}
