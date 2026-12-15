package com.localify.app.domain.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImmersiveRequestsTest {
    private val off = ImmersiveSettings()

    @Test fun noRequests_barsVisible() = assertFalse(ImmersiveRequests().effectiveHidden(off))

    @Test fun videoFullscreen_hidesWhileRegistered_andRestoresOnRelease() {
        val r = ImmersiveRequests()
        val id = r.register(ImmersivePage.VIDEO_FULLSCREEN)
        assertTrue(r.effectiveHidden(off))
        r.unregister(id)
        assertFalse(r.effectiveHidden(off))
    }

    @Test fun higherPriorityPageDecides() {
        val r = ImmersiveRequests()
        r.register(ImmersivePage.MUSIC_NOW_PLAYING)
        r.register(ImmersivePage.LYRICS)
        val s = ImmersiveSettings(music = true, lyrics = false)
        assertFalse("Lirik (prioritas lebih tinggi) tidak immersive", r.effectiveHidden(s))
        assertTrue(r.effectiveHidden(ImmersiveSettings(music = true, lyrics = true)))
    }

    @Test fun releasingOnePage_fallsBackToTheNextOne() {
        val r = ImmersiveRequests()
        val s = ImmersiveSettings(music = true)
        r.register(ImmersivePage.MUSIC_NOW_PLAYING)
        val lyrics = r.register(ImmersivePage.LYRICS)
        assertFalse(r.effectiveHidden(s))
        r.unregister(lyrics)
        assertTrue(r.effectiveHidden(s))
    }

    @Test fun videoFullscreenOverridesAnyPage() {
        val r = ImmersiveRequests()
        r.register(ImmersivePage.OTHER)
        val v = r.register(ImmersivePage.VIDEO_FULLSCREEN)
        assertTrue(r.effectiveHidden(off))
        r.unregister(v)
        assertFalse(r.effectiveHidden(off))
    }

    @Test fun duplicateRegistrationsAreIndependent() {
        val r = ImmersiveRequests()
        val a = r.register(ImmersivePage.VIDEO_FULLSCREEN)
        val b = r.register(ImmersivePage.VIDEO_FULLSCREEN)
        r.unregister(a)
        assertTrue("masih ada satu permintaan", r.effectiveHidden(off))
        r.unregister(b)
        assertFalse(r.effectiveHidden(off))
    }
}
