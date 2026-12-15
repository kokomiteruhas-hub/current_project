package com.localify.app.domain.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayPauseFadeTest {
    @org.junit.Test fun initialFade_usesDefaultWhenPlayPauseFadeOff() {
        org.junit.Assert.assertEquals(PlayPauseFade.INITIAL_FADE_MS, PlayPauseFade.initialFadeMs(0))
        org.junit.Assert.assertEquals(PlayPauseFade.INITIAL_FADE_MS, PlayPauseFade.initialFadeMs(-5))
    }

    @org.junit.Test fun initialFade_followsPlayPauseFadeWhenOn() {
        org.junit.Assert.assertEquals(500L, PlayPauseFade.initialFadeMs(500))
        org.junit.Assert.assertEquals(PlayPauseFade.MAX_MS.toLong(), PlayPauseFade.initialFadeMs(99_999))
    }

    @Test fun fadeIn_startsAtZeroEndsAtOne() {
        assertEquals(0f, PlayPauseFade.fadeIn(0, 500), 0.0001f)
        assertEquals(1f, PlayPauseFade.fadeIn(500, 500), 0.0001f)
        assertEquals(1f, PlayPauseFade.fadeIn(900, 500), 0.0001f)
    }

    @Test fun fadeOut_startsAtOneEndsAtZero() {
        assertEquals(1f, PlayPauseFade.fadeOut(0, 500), 0.0001f)
        assertEquals(0f, PlayPauseFade.fadeOut(500, 500), 0.0001f)
        assertEquals(0f, PlayPauseFade.fadeOut(900, 500), 0.0001f)
    }

    @Test fun curvesAreQuadratic_andMonotonic() {
        assertEquals(0.25f, PlayPauseFade.fadeIn(250, 500), 0.0001f)
        assertEquals(0.25f, PlayPauseFade.fadeOut(250, 500), 0.0001f)
        var prevIn = -1f
        var prevOut = 2f
        for (t in 0..500 step 25) {
            val a = PlayPauseFade.fadeIn(t.toLong(), 500)
            val b = PlayPauseFade.fadeOut(t.toLong(), 500)
            assertTrue(a >= prevIn)
            assertTrue(b <= prevOut)
            prevIn = a
            prevOut = b
        }
    }

    @Test fun zeroDuration_isInstant() {
        assertEquals(1f, PlayPauseFade.fadeIn(0, 0), 0f)
        assertEquals(0f, PlayPauseFade.fadeOut(0, 0), 0f)
    }

    @Test fun negativeElapsed_isClamped() {
        assertEquals(0f, PlayPauseFade.fadeIn(-100, 500), 0f)
        assertEquals(1f, PlayPauseFade.fadeOut(-100, 500), 0f)
    }

    @Test fun clamp_andLabels() {
        assertEquals(0, PlayPauseFade.clampMs(-5))
        assertEquals(PlayPauseFade.MAX_MS, PlayPauseFade.clampMs(99_999))
        assertEquals("Mati", PlayPauseFade.label(0))
        assertEquals("0,3 dtk", PlayPauseFade.label(300))
        assertEquals("0,5 dtk", PlayPauseFade.label(500))
        assertEquals("1 dtk", PlayPauseFade.label(1_000))
        assertEquals("1,5 dtk", PlayPauseFade.label(1_500))
        assertEquals("2 dtk", PlayPauseFade.label(2_000))
    }

    @Test fun optionsStartWithOffAndAreAscending() {
        assertEquals(0, PlayPauseFade.OPTIONS_MS.first())
        assertEquals(PlayPauseFade.OPTIONS_MS.sorted(), PlayPauseFade.OPTIONS_MS)
    }
}
