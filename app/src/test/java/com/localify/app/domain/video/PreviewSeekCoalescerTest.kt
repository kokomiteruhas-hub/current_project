package com.localify.app.domain.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PreviewSeekCoalescerTest {
    private fun s(positionMs: Long, exact: Boolean) = PreviewSeekCoalescer.Seek(positionMs, exact)

    @Test fun firstRequestRunsImmediately() {
        val c = PreviewSeekCoalescer()
        assertEquals(s(1_000, false), c.request(1_000, false))
        assertTrue(c.busy)
    }

    @Test fun requestsDuringSeekKeepOnlyLatest() {
        val c = PreviewSeekCoalescer()
        c.request(1_000, false)
        assertNull(c.request(2_000, false))
        assertNull(c.request(3_000, false))
        assertNull(c.request(4_000, false))
        assertEquals(2, c.dropped)
        assertEquals(s(4_000, false), c.completed())
        assertNull(c.completed())
        assertFalse(c.busy)
    }

    @Test fun nearlySamePositionIsSkipped() {
        val c = PreviewSeekCoalescer()
        c.request(5_000, false); c.completed()
        assertNull(c.request(5_020, false))
        assertEquals(s(5_100, false), c.request(5_100, false))
    }

    @Test fun exactAfterSyncAtSamePositionStillRuns() {
        val c = PreviewSeekCoalescer()
        c.request(5_000, false); c.completed()
        assertEquals(s(5_000, true), c.request(5_000, true))
        c.completed()
        // Bingkai tepat sudah tampil: permintaan tidak tepat di posisi yang sama tidak menggantikannya.
        assertNull(c.request(5_000, false))
        assertNull(c.request(5_000, true))
    }

    @Test fun pendingSameAsShownIsDropped() {
        val c = PreviewSeekCoalescer()
        c.request(7_000, true)
        c.request(7_010, false)
        assertNull(c.completed())
        assertFalse(c.busy)
    }

    @Test fun invalidateForcesResend() {
        val c = PreviewSeekCoalescer()
        c.request(3_000, true); c.completed()
        assertNull(c.request(3_000, true))
        c.invalidateShown()
        assertEquals(s(3_000, true), c.request(3_000, true))
    }

    @Test fun resetClearsInFlightAndPending() {
        val c = PreviewSeekCoalescer()
        c.request(1_000, false); c.request(2_000, false)
        c.reset()
        assertFalse(c.busy)
        assertNull(c.completed())
        assertEquals(s(2_000, false), c.request(2_000, false))
    }

    @Test fun busyExactOnlyForExactInFlight() {
        val c = PreviewSeekCoalescer()
        c.request(1_000, false)
        assertFalse(c.busyExact)
        c.completed()
        c.request(2_000, true)
        assertTrue(c.busyExact)
        c.completed()
        assertFalse(c.busyExact)
    }

    @Test fun negativePositionClampedToZero() {
        assertEquals(s(0, false), PreviewSeekCoalescer().request(-50, false))
    }
}
