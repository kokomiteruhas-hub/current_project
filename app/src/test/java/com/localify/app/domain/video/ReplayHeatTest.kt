package com.localify.app.domain.video

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReplayHeatTest {
    private val dur = 100_000L // 1 bagian = 1 detik

    @Test fun straightWatchCountsEachBucketOnce() {
        val c = ReplayHeatCounter()
        for (s in 0 until 100) c.sample(s * 1_000L, dur, 1f)
        assertTrue(c.heat.all { it == 1 })
    }

    @Test fun samplingTwiceInSameBucketDoesNotDoubleCount() {
        val c = ReplayHeatCounter()
        c.sample(10_100, dur, 1f); c.sample(10_600, dur, 1f)
        assertEquals(1, c.heat[10])
    }

    @Test fun rewatchingASectionRaisesItAboveTheRest() {
        val c = ReplayHeatCounter()
        for (s in 0 until 100) c.sample(s * 1_000L, dur, 1f)
        repeat(3) { // lompat balik ke detik 40 lalu tonton 40..45
            for (s in 40..45) c.sample(s * 1_000L, dur, 1f)
        }
        assertEquals(4, c.heat[40])
        assertEquals(1, c.heat[60])
        assertTrue(ReplayHeat.isPeak(c.heat, 42))
        assertFalse(ReplayHeat.isPeak(c.heat, 60))
        assertEquals(listOf(40..45), ReplayHeat.peakRanges(c.heat).map { it.first..it.last })
    }

    @Test fun rewatchingWholeVideoDoesNotRaiseEveryBar() {
        val h = IntArray(100) { 3 }
        for (i in 40..45) h[i] = 5
        assertEquals(3, ReplayHeat.baseline(h))
        assertTrue(ReplayHeat.isPeak(h, 42))
        assertFalse(ReplayHeat.isPeak(h, 10))
        val n = ReplayHeat.normalized(h)
        assertTrue(n[42] > 0.9f)
        assertTrue(n[10] <= 0.2f)
    }

    @Test fun unevenButBelowPeakStaysLow() {
        val h = IntArray(100) { 4 }
        for (i in 20..30) h[i] = 6
        for (i in 70..75) h[i] = 5
        val n = ReplayHeat.normalized(h)
        assertTrue(ReplayHeat.isPeak(h, 25))
        assertFalse(ReplayHeat.isPeak(h, 72))
        assertTrue(n[72] < n[25])
        assertTrue(n[50] <= 0.2f)
    }

    @Test fun partialWatchOnceIsNotPeak() {
        val h = IntArray(100) { if (it < 30) 1 else 0 }
        assertTrue(ReplayHeat.peakRanges(h).isEmpty())
        assertTrue(ReplayHeat.normalized(h).all { it == 0f })
    }

    @Test fun noPeakWhenNothingWatchedTwice() {
        val h = IntArray(100) { 1 }
        assertTrue(ReplayHeat.peakRanges(h).isEmpty())
        assertTrue(ReplayHeat.normalized(h).all { it == 0f })
    }

    @Test fun encodeDecodeRoundTripAndBadInput() {
        val h = IntArray(100) { it % 7 }
        assertArrayEquals(h, ReplayHeat.decode(ReplayHeat.encode(h)))
        assertEquals(100, ReplayHeat.decode("x,1,,").size)
        assertEquals(1, ReplayHeat.decode("x,1,,")[1])
        assertEquals(0, ReplayHeat.decode(null).sum())
    }

    @Test fun bucketBounds() {
        assertEquals(0, ReplayHeat.bucketOf(0, dur))
        assertEquals(99, ReplayHeat.bucketOf(dur, dur))
        assertEquals(0, ReplayHeat.bucketOf(5, 0))
    }
}
