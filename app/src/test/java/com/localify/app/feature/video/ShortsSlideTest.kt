package com.localify.app.feature.video

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShortsSlideTest {
    private val h = 2000f
    @Test fun fortyFivePercentPassesNext() = assertTrue(ShortsSlide.passes(-900f, 0f, true, h))
    @Test fun fortyFivePercentPassesPrev() = assertTrue(ShortsSlide.passes(900f, 0f, true, h))
    @Test fun justUnder45PercentSlowReturns() = assertFalse(ShortsSlide.passes(-899f, -200f, true, h))
    @Test fun shortSlowSwipeReturns() = assertFalse(ShortsSlide.passes(-300f, -200f, true, h))
    @Test fun fastFlickPassesEvenWhenShort() = assertTrue(ShortsSlide.passes(-60f, -2000f, true, h))
    @Test fun flickAgainstDragDirectionDoesNotPass() = assertFalse(ShortsSlide.passes(-60f, 2000f, true, h))
    @Test fun tinyMoveWithFastVelocityDoesNotPass() = assertFalse(ShortsSlide.passes(-10f, -3000f, true, h))
    @Test fun noTargetNeverPasses() = assertFalse(ShortsSlide.passes(-1900f, -3000f, false, h))
}

class ShortsAutoNextTest {
    private fun due(remaining: Long = 100, duration: Long = 15_000, next: Boolean = true, playing: Boolean = true, repeat: Boolean = false, fired: Boolean = false) =
        ShortsSlide.autoAdvanceDue(remaining, duration, next, playing, repeat, fired)

    @Test fun dueNearEnd() = assertTrue(due())
    @Test fun notDueEarly() = assertFalse(due(remaining = 5_000))
    @Test fun notDueWithoutNext() = assertFalse(due(next = false))
    @Test fun notDueWhenPaused() = assertFalse(due(playing = false))
    @Test fun notDueWhenRepeatOne() = assertFalse(due(repeat = true))
    @Test fun notDueTwiceForSameItem() = assertFalse(due(fired = true))
    @Test fun notDueForTinyOrUnknownDuration() { assertFalse(due(duration = 500)); assertFalse(due(remaining = -50)) }
}

class ShortsAutoPollTest {
    @Test fun pausedPollsSlowly() = org.junit.Assert.assertEquals(400L, ShortsSlide.autoPollDelayMs(5_000, false))
    @Test fun farFromEndSleepsOneSecond() = org.junit.Assert.assertEquals(1_000L, ShortsSlide.autoPollDelayMs(10_000, true))
    @Test fun nearThresholdSleepsExactRemainder() = org.junit.Assert.assertEquals(430L, ShortsSlide.autoPollDelayMs(600, true))
    @Test fun atOrPastThresholdPollsFast() = org.junit.Assert.assertEquals(20L, ShortsSlide.autoPollDelayMs(100, true))
}
