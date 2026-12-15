package com.localify.app.domain.feed

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FramePreviewTest {
    @Test fun secondsAreClampedToThreeToTen() { assertEquals(3, FramePreview.clampSeconds(0)); assertEquals(10, FramePreview.clampSeconds(99)); assertEquals(7, FramePreview.clampSeconds(7)) }

    @Test fun holdIsFiveHundredMs() = assertEquals(500L, FramePreview.HOLD_MS)

    @Test fun timestampsAreOrderedWithinTheVideoAndNeverPastTheEnd() {
        repeat(50) { seed ->
            val d = 20 * 60_000L; val t = FramePreview.timestampsMs(d, Random(seed))
            assertEquals(6, t.size); assertEquals(t.sorted(), t); assertTrue(t.first() >= d / 10); assertTrue(t.last() <= d - 500)
        }
    }

    @Test fun sceneIsOneContiguousRun() {
        val t = FramePreview.timestampsMs(10 * 60_000L, Random(3)); val gaps = t.zipWithNext { a, b -> b - a }.toSet(); assertEquals(1, gaps.size)
    }

    @Test fun shortVideosAreSpreadEvenly() {
        val t = FramePreview.timestampsMs(4_000L, Random(1)); assertEquals(6, t.size); assertTrue(t.all { it in 1..3999 }); assertEquals(t.sorted(), t)
    }

    @Test fun realtimeStep_keepsClipSpeedAcrossFps() {
        for (fps in FramePreview.FPS_OPTIONS) {
            val count = FramePreview.frameCount(5, fps); val step = 1000L / fps
            val t = FramePreview.timestampsMs(10 * 60_000L, Random(2), count, step)
            assertEquals(count, t.size); assertEquals(setOf(step), t.zipWithNext { a, b -> b - a }.toSet())
            assertEquals(4000L / 1 * 0 + step * (count - 1), t.last() - t.first()) // klip selalu ~durasi yang sama (count-1 langkah)
        }
    }
    @Test fun degenerateInputsGiveNoFrames() { assertTrue(FramePreview.timestampsMs(0L, Random(1)).isEmpty()); assertTrue(FramePreview.timestampsMs(-5L, Random(1)).isEmpty()) }

    @Test fun frameIndexAdvancesEvenlyAndStaysInRange() {
        assertEquals(0, FramePreview.frameIndex(0, 6000, 6)); assertEquals(0, FramePreview.frameIndex(999, 6000, 6)); assertEquals(1, FramePreview.frameIndex(1000, 6000, 6)); assertEquals(5, FramePreview.frameIndex(5999, 6000, 6))
        assertEquals(5, FramePreview.frameIndex(99_999, 6000, 6)); assertEquals(0, FramePreview.frameIndex(-10, 6000, 6)); assertEquals(0, FramePreview.frameIndex(100, 0, 6))
    }

    @Test fun finishesExactlyAtTheDuration() { assertFalse(FramePreview.isFinished(4999, 5000)); assertTrue(FramePreview.isFinished(5000, 5000)) }
}
