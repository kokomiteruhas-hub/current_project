package com.localify.app.domain.playback

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerViewTransitionTest {
    private val M = MediaKind.MUSIC
    private val V = MediaKind.VIDEO

    @Test fun videoToVideo_keepsFullscreen_andKotakStaysKotak() {
        assertTrue(PlayerViewTransition.fullscreenAfter(V, prevFullscreen = true, nextKind = V))
        assertFalse(PlayerViewTransition.fullscreenAfter(V, prevFullscreen = false, nextKind = V))
    }

    @Test fun fullscreenNeverReachesMusic_forAnyPreviousState() {
        for (fs in listOf(true, false)) for (inh in listOf(true, false)) {
            assertFalse(PlayerViewTransition.fullscreenAfter(V, fs, M, inh))
            assertFalse(PlayerViewTransition.fullscreenAfter(M, fs, M, inh))
        }
    }

    @Test fun musicToVideo_neverOpensFullscreen_unlessInheritingLandscape() {
        assertFalse(PlayerViewTransition.fullscreenAfter(M, prevFullscreen = false, nextKind = V))
        assertFalse("flag fullscreen basi tidak membuka fullscreen", PlayerViewTransition.fullscreenAfter(M, prevFullscreen = true, nextKind = V))
        assertTrue(PlayerViewTransition.fullscreenAfter(M, false, V, inheritedLandscape = true))
    }

    @Test fun inheritedLandscapeDoesNotAffectOtherTransitions() {
        assertFalse(PlayerViewTransition.fullscreenAfter(V, false, M, inheritedLandscape = true))
        assertFalse(PlayerViewTransition.fullscreenAfter(V, false, V, inheritedLandscape = true))
    }
}
