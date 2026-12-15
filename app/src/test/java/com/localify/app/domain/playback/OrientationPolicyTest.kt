package com.localify.app.domain.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OrientationPolicyTest {
    private val P = OrientationPolicy.PORTRAIT
    private val L = OrientationPolicy.LANDSCAPE
    private val A = OrientationPolicy.AUTO

    @Test fun entryIsPortraitUnlessInheritingLandscape() {
        assertEquals(P, OrientationPolicy.entryMode(false))
        assertEquals(L, OrientationPolicy.entryMode(true))
    }

    @Test fun outsideFullscreenAlwaysPortrait_forEveryMode() {
        for (m in 0..2) assertEquals(P, OrientationPolicy.target(inPip = false, fullscreen = false, mode = m, inheritedLandscape = false))
    }

    @Test fun fullscreenFollowsUserChoice() {
        assertEquals(A, OrientationPolicy.target(false, true, A, false))
        assertEquals(L, OrientationPolicy.target(false, true, L, false))
        assertEquals(P, OrientationPolicy.target(false, true, P, false))
    }

    @Test fun inheritedLandscapeKeepsMusicLandscape_untilReleased() {
        assertEquals(L, OrientationPolicy.target(false, false, P, inheritedLandscape = true))
        assertEquals(P, OrientationPolicy.target(false, false, P, inheritedLandscape = false))
    }

    @Test fun pip_neverChangesOrientation_fromLandscapeOrAutoFullscreen() {
        assertNull(OrientationPolicy.target(inPip = true, fullscreen = true, mode = L, inheritedLandscape = false))
        assertNull(OrientationPolicy.target(inPip = true, fullscreen = true, mode = A, inheritedLandscape = false))
        assertNull(OrientationPolicy.target(inPip = true, fullscreen = false, mode = P, inheritedLandscape = true))
    }

    @Test fun returningFromPip_restoresTheSameChoice_withoutResettingToPortrait() {
        assertEquals(L, OrientationPolicy.target(inPip = false, fullscreen = true, mode = L, inheritedLandscape = false))
        assertEquals(A, OrientationPolicy.target(inPip = false, fullscreen = true, mode = A, inheritedLandscape = false))
    }

    @Test fun landscapeDetection() {
        assertTrue(OrientationPolicy.isLandscape(L, false))
        assertTrue(OrientationPolicy.isLandscape(A, true))
        assertFalse(OrientationPolicy.isLandscape(A, false))
        assertFalse(OrientationPolicy.isLandscape(P, true))
    }

    @Test fun inheritOnlyWhenMediaChangesToMusicWhileFullscreenLandscape() {
        assertTrue(OrientationPolicy.inheritsLandscape(nowIsVideo = false, wasFullscreen = true, landscape = true))
        assertFalse(OrientationPolicy.inheritsLandscape(false, wasFullscreen = false, landscape = true)) // video ditutup / keluar layar penuh biasa
        assertFalse(OrientationPolicy.inheritsLandscape(false, true, landscape = false)) // Potret
        assertFalse(OrientationPolicy.inheritsLandscape(true, true, true)) // Video ke Video
    }
}
