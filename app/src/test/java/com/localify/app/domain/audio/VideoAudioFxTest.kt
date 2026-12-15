package com.localify.app.domain.audio

import org.junit.Assert.assertEquals
import org.junit.Test

class VideoAudioFxTest {
    @Test fun stereoModes_mixAsExpected() {
        assertEquals(0.2f, StereoMode.NORMAL.left(0.2f, 0.8f), 0f); assertEquals(0.8f, StereoMode.NORMAL.right(0.2f, 0.8f), 0f)
        assertEquals(0.8f, StereoMode.SWAP.left(0.2f, 0.8f), 0f); assertEquals(0.2f, StereoMode.SWAP.right(0.2f, 0.8f), 0f)
        assertEquals(0.5f, StereoMode.MONO.left(0.2f, 0.8f), 1e-6f); assertEquals(0.5f, StereoMode.MONO.right(0.2f, 0.8f), 1e-6f)
        assertEquals(0.2f, StereoMode.LEFT.left(0.2f, 0.8f), 0f); assertEquals(0.2f, StereoMode.LEFT.right(0.2f, 0.8f), 0f)
        assertEquals(0.8f, StereoMode.RIGHT.left(0.2f, 0.8f), 0f); assertEquals(0.8f, StereoMode.RIGHT.right(0.2f, 0.8f), 0f)
    }

    @Test fun storedValues_roundTrip_andUnknownIsNormal() {
        for (m in StereoMode.entries) assertEquals(m, StereoMode.fromStored(m.stored))
        assertEquals(StereoMode.NORMAL, StereoMode.fromStored(null)); assertEquals(StereoMode.NORMAL, StereoMode.fromStored(99))
    }

    @Test fun syncClampAndFormat() {
        assertEquals(2000, AudioSync.clamp(5000)); assertEquals(-2000, AudioSync.clamp(-5000)); assertEquals(120, AudioSync.clamp(120))
        assertEquals("+120 ms", AudioSync.format(120)); assertEquals("-50 ms", AudioSync.format(-50)); assertEquals("0 ms", AudioSync.format(0))
    }

    @Test fun planner_positiveDelay_insertsSilenceOnce() {
        val p = AudioDelayPlanner(); p.reset(100, 48000)
        assertEquals(4800L, p.takeSilence()); assertEquals(0L, p.takeSilence()); assertEquals(0L, p.takeSkip(10_000))
    }

    @Test fun planner_negativeDelay_skipsAcrossBuffers() {
        val p = AudioDelayPlanner(); p.reset(-100, 48000)
        assertEquals(0L, p.takeSilence())
        assertEquals(3000L, p.takeSkip(3000)); assertEquals(1800L, p.takeSkip(10_000)); assertEquals(0L, p.takeSkip(10_000))
    }

    @Test fun planner_changeAppliesOnlyTheDifference() {
        val p = AudioDelayPlanner(); p.reset(100, 48000); p.takeSilence()
        p.change(150, 48000); assertEquals(2400L, p.takeSilence())
        p.change(50, 48000); assertEquals(4800L, p.takeSkip(10_000)) // turun 100 ms dari 150
        assertEquals(50, p.appliedMs)
    }

    @Test fun planner_resetAfterFlushRestartsFromFullTarget() {
        val p = AudioDelayPlanner(); p.reset(100, 48000); p.takeSilence(); p.change(200, 48000); p.takeSilence()
        p.reset(200, 48000)
        assertEquals(9600L, p.takeSilence())
    }

    @Test fun planner_zeroDelayDoesNothing() {
        val p = AudioDelayPlanner(); p.reset(0, 44100)
        assertEquals(0L, p.takeSilence()); assertEquals(0L, p.takeSkip(1000))
    }
}
