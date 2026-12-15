package com.localify.app.domain.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImmersivePolicyTest {
    private val off = ImmersiveSettings(music = false)
    private val on = ImmersiveSettings(music = true, lyrics = true, library = true, home = true, settings = true)

    @Test fun videoFullscreen_alwaysHidden_regardlessOfSettings() {
        assertTrue(ImmersivePolicy.wantsHidden(ImmersivePage.VIDEO_FULLSCREEN, off))
        assertTrue(ImmersivePolicy.wantsHidden(ImmersivePage.VIDEO_FULLSCREEN, on))
    }

    @Test fun otherPages_defaultVisible() {
        for (p in listOf(ImmersivePage.LYRICS, ImmersivePage.MUSIC_NOW_PLAYING, ImmersivePage.VIDEO_LIBRARY, ImmersivePage.HOME, ImmersivePage.SETTINGS, ImmersivePage.OTHER))
            assertFalse("$p", ImmersivePolicy.wantsHidden(p, off))
    }

    @Test fun switchesApplyPerPage() {
        assertTrue(ImmersivePolicy.wantsHidden(ImmersivePage.MUSIC_NOW_PLAYING, ImmersiveSettings(music = true)))
        assertFalse(ImmersivePolicy.wantsHidden(ImmersivePage.LYRICS, ImmersiveSettings(music = true)))
        assertTrue(ImmersivePolicy.wantsHidden(ImmersivePage.LYRICS, ImmersiveSettings(lyrics = true)))
        assertTrue(ImmersivePolicy.wantsHidden(ImmersivePage.VIDEO_LIBRARY, ImmersiveSettings(library = true)))
        assertTrue(ImmersivePolicy.wantsHidden(ImmersivePage.HOME, ImmersiveSettings(home = true)))
        assertFalse(ImmersivePolicy.wantsHidden(ImmersivePage.HOME, ImmersiveSettings(settings = true)))
        assertTrue(ImmersivePolicy.wantsHidden(ImmersivePage.SETTINGS, ImmersiveSettings(settings = true)))
    }

    @Test fun musicDefaultOn_homeLibrarySettingsDefaultOff() {
        val d = ImmersiveSettings()
        assertTrue(ImmersivePolicy.wantsHidden(ImmersivePage.MUSIC_NOW_PLAYING, d))
        for (p in listOf(ImmersivePage.HOME, ImmersivePage.VIDEO_LIBRARY, ImmersivePage.SETTINGS, ImmersivePage.LYRICS)) assertFalse("$p", ImmersivePolicy.wantsHidden(p, d))
    }

    @Test fun otherPage_followsHomeLibrarySettingsSwitches() {
        assertTrue(ImmersivePolicy.wantsHidden(ImmersivePage.OTHER, on))
        assertTrue(ImmersivePolicy.wantsHidden(ImmersivePage.OTHER, off.copy(home = true)))
        assertTrue(ImmersivePolicy.wantsHidden(ImmersivePage.OTHER, off.copy(library = true)))
        assertTrue(ImmersivePolicy.wantsHidden(ImmersivePage.OTHER, off.copy(settings = true)))
        assertFalse(ImmersivePolicy.wantsHidden(ImmersivePage.OTHER, off.copy(music = true, lyrics = true)))
    }

    @Test fun effectiveMode_immersivePagesHideOnlyNavigation_videoFullscreenHidesAll() {
        val r = ImmersiveRequests()
        assertEquals(BarsMode.SHOWN, r.effectiveMode(on))
        val h = r.register(ImmersivePage.HOME); assertEquals(BarsMode.NAV_HIDDEN, r.effectiveMode(on)); assertEquals(BarsMode.SHOWN, r.effectiveMode(off))
        val m = r.register(ImmersivePage.MUSIC_NOW_PLAYING); assertEquals(BarsMode.NAV_HIDDEN, r.effectiveMode(ImmersiveSettings(music = true)))
        val v = r.register(ImmersivePage.VIDEO_FULLSCREEN); assertEquals(BarsMode.HIDDEN_ALL, r.effectiveMode(off)) // layar penuh video: status bar ikut disembunyikan
        r.unregister(v); assertEquals(BarsMode.NAV_HIDDEN, r.effectiveMode(ImmersiveSettings(music = true)))
        r.unregister(m); r.unregister(h); assertEquals(BarsMode.SHOWN, r.effectiveMode(on))
    }

    @Test fun effectiveMode_consistentWithEffectiveHidden() {
        for (p in ImmersivePage.entries) for (s in listOf(off, on, ImmersiveSettings())) {
            val r = ImmersiveRequests(); r.register(p)
            assertEquals("$p", r.effectiveHidden(s), r.effectiveMode(s) != BarsMode.SHOWN)
        }
    }

    @Test fun searchAndThemeStudio_alwaysImmersive_hideOnlyNavigation_andRestoreOnLeave() {
        for (s in listOf(off, on, ImmersiveSettings())) for (p in listOf(ImmersivePage.SEARCH, ImmersivePage.THEME_STUDIO)) assertTrue("$p", ImmersivePolicy.wantsHidden(p, s))
        val r = ImmersiveRequests()
        val a = r.register(ImmersivePage.THEME_STUDIO); assertEquals(BarsMode.NAV_HIDDEN, r.effectiveMode(off)); r.unregister(a); assertEquals(BarsMode.SHOWN, r.effectiveMode(off))
        val b = r.register(ImmersivePage.SEARCH); val m = r.register(ImmersivePage.MUSIC_NOW_PLAYING)
        assertEquals(BarsMode.SHOWN, r.effectiveMode(off)) // pengaturan Now Playing (mati) tetap menang di atas Search
        r.unregister(m); assertEquals(BarsMode.NAV_HIDDEN, r.effectiveMode(off)); r.unregister(b)
    }

    @Test fun statusBarToggle_defaultOn_offHidesStatusBarOnEveryImmersivePage_nonImmersiveUntouched() {
        assertTrue(ImmersiveSettings().statusBarImmersive) // bawaan ON
        val allOn = ImmersiveSettings(music = true, lyrics = true, library = true, home = true, settings = true)
        for (p in listOf(ImmersivePage.SEARCH, ImmersivePage.THEME_STUDIO, ImmersivePage.HOME, ImmersivePage.SETTINGS, ImmersivePage.VIDEO_LIBRARY, ImmersivePage.MUSIC_NOW_PLAYING, ImmersivePage.LYRICS)) {
            val r = ImmersiveRequests(); r.register(p)
            assertEquals("$p ON", BarsMode.NAV_HIDDEN, r.effectiveMode(allOn))                              // status bar tampil, hanya navigasi disembunyikan
            assertEquals("$p OFF", BarsMode.HIDDEN_ALL, r.effectiveMode(allOn.copy(statusBarImmersive = false))) // semua bar disembunyikan (perilaku imersif lama)
        }
        // halaman yang saklar imersifnya mati / OTHER tidak terpengaruh saklar status bar
        val off = ImmersiveSettings(music = false, statusBarImmersive = false)
        val r = ImmersiveRequests(); r.register(ImmersivePage.HOME)
        assertEquals(BarsMode.SHOWN, r.effectiveMode(off)); r.register(ImmersivePage.OTHER); assertEquals(BarsMode.SHOWN, r.effectiveMode(off))
        // video layar penuh selalu sembunyi total, apa pun saklarnya
        val v = ImmersiveRequests(); v.register(ImmersivePage.VIDEO_FULLSCREEN)
        assertEquals(BarsMode.HIDDEN_ALL, v.effectiveMode(ImmersiveSettings())); assertEquals(BarsMode.HIDDEN_ALL, v.effectiveMode(ImmersiveSettings(statusBarImmersive = false)))
    }
}
