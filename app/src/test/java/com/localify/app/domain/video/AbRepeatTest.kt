package com.localify.app.domain.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AbRepeatTest {
    @Test fun setA_thenB_becomesActive() {
        val a = AbRepeat().withA(10_000)
        assertEquals(AbRepeat(10_000, null), a); assertFalse(a.active)
        val ab = a.withB(25_000)
        assertEquals(AbRepeat(10_000, 25_000), ab); assertTrue(ab.active)
    }

    @Test fun bWithoutAOrTooCloseOrBeforeA_isIgnored() {
        assertEquals(AbRepeat(), AbRepeat().withB(5_000))
        val a = AbRepeat(10_000, null)
        assertEquals(a, a.withB(10_200))
        assertEquals(a, a.withB(5_000))
        assertEquals(AbRepeat(10_000, 10_500), a.withB(10_500))
    }

    @Test fun resettingA_keepsBOnlyWhenStillAfterIt() {
        val ab = AbRepeat(10_000, 25_000)
        assertEquals(AbRepeat(12_000, 25_000), ab.withA(12_000))
        assertEquals(AbRepeat(30_000, null), ab.withA(30_000))
        assertEquals(AbRepeat(24_800, null), ab.withA(24_800))
    }

    @Test fun loopsBackToA_onlyWhenActiveAndReachedB() {
        val ab = AbRepeat(10_000, 25_000)
        assertNull(ab.loopTarget(24_999))
        assertEquals(10_000L, ab.loopTarget(25_000))
        assertEquals(10_000L, ab.loopTarget(60_000))
        assertNull(AbRepeat(10_000, null).loopTarget(99_000))
        assertNull(AbRepeat().loopTarget(99_000))
    }

    @Test fun negativeStartIsClamped_andLabelFollowsState() {
        assertEquals(0L, AbRepeat().withA(-5).a)
        val f = { ms: Long -> "${ms / 1000}s" }
        assertEquals("A-B", AbRepeat().label(f))
        assertEquals("A 10s", AbRepeat(10_000, null).label(f))
        assertEquals("10s-25s", AbRepeat(10_000, 25_000).label(f))
    }
}
