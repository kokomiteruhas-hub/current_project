package com.localify.app.domain.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VisualizerPositionTest {
    private val m = VisualizerPlayer.MUSIC
    private val v = VisualizerPlayer.VIDEO

    @Test fun defaults_followTheApprovedRecommendation() {
        assertEquals(VisualizerPosition.BELOW_COVER, VisualizerPosition.defaultFor(m, VisualizerStyle.BARS))
        assertEquals(VisualizerPosition.BETWEEN, VisualizerPosition.defaultFor(m, VisualizerStyle.WAVEFORM))
        assertEquals(VisualizerPosition.AROUND, VisualizerPosition.defaultFor(m, VisualizerStyle.CIRCULAR))
        assertEquals(VisualizerPosition.BACKGROUND, VisualizerPosition.defaultFor(m, VisualizerStyle.AMBIENT))
        assertEquals(VisualizerPosition.BOTTOM, VisualizerPosition.defaultFor(v, VisualizerStyle.BARS))
        assertEquals(VisualizerPosition.OUTSIDE, VisualizerPosition.defaultFor(v, VisualizerStyle.WAVEFORM))
        assertEquals(VisualizerPosition.CORNER, VisualizerPosition.defaultFor(v, VisualizerStyle.CIRCULAR))
        assertEquals(VisualizerPosition.EDGE, VisualizerPosition.defaultFor(v, VisualizerStyle.AMBIENT))
    }

    @Test fun invalidCombinations_areNotOffered() {
        assertFalse(VisualizerPosition.CENTER in VisualizerPosition.options(m, VisualizerStyle.CIRCULAR))
        assertFalse(VisualizerPosition.AROUND in VisualizerPosition.options(m, VisualizerStyle.BARS))
        assertFalse(VisualizerPosition.BELOW_COVER in VisualizerPosition.options(v, VisualizerStyle.BARS))
        assertTrue(VisualizerPosition.options(m, VisualizerStyle.OFF).isEmpty())
    }

    @Test fun resolve_keepsValid_andFallsBackOtherwise() {
        assertEquals(VisualizerPosition.TOP, VisualizerPosition.resolve(m, VisualizerStyle.BARS, VisualizerPosition.TOP))
        assertEquals(VisualizerPosition.AROUND, VisualizerPosition.resolve(m, VisualizerStyle.CIRCULAR, VisualizerPosition.TOP))
        assertEquals(VisualizerPosition.BELOW_COVER, VisualizerPosition.resolve(m, VisualizerStyle.BARS, null))
        assertEquals(VisualizerPosition.OUTSIDE, VisualizerPosition.resolve(v, VisualizerStyle.WAVEFORM, VisualizerPosition.EDGE))
    }

    @Test fun slots() {
        assertEquals(VisualizerSlot.COVER, VisualizerPosition.TOP.slot(m))
        assertEquals(VisualizerSlot.COVER, VisualizerPosition.AROUND.slot(m))
        assertEquals(VisualizerSlot.BELOW_COVER, VisualizerPosition.BELOW_COVER.slot(m))
        assertEquals(VisualizerSlot.BETWEEN, VisualizerPosition.BETWEEN.slot(m))
        assertEquals(VisualizerSlot.SCREEN, VisualizerPosition.BACKGROUND.slot(m))
        assertEquals(VisualizerSlot.VIDEO, VisualizerPosition.TOP.slot(v))
        assertEquals(VisualizerSlot.VIDEO, VisualizerPosition.EDGE.slot(v))
    }

    @Test fun storedRoundTripAndLegacy() {
        for (p in VisualizerPosition.entries) assertEquals(p, VisualizerPosition.fromStored(p.stored))
        assertEquals(VisualizerPosition.BOTTOM, VisualizerPosition.fromStored("zzz"))
        assertEquals(null, VisualizerPosition.fromStoredOrNull(null))
        assertEquals("Di sampul, atas", VisualizerPosition.TOP.labelFor(m))
        assertEquals("Atas", VisualizerPosition.TOP.labelFor(v))
    }
}
