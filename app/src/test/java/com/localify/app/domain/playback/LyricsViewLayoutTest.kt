package com.localify.app.domain.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsViewLayoutTest {
    private val none = LInsets()
    private val screens = listOf(640f to 360f, 800f to 360f, 915f to 412f, 568f to 320f, 1280f to 800f, 720f to 330f)

    private fun overlaps(a: LRect, b: LRect) = a.left < b.right && b.left < a.right && a.top < b.bottom && b.top < a.bottom
    private fun inside(r: LRect, s: LRect) = r.left >= s.left - 0.01f && r.top >= s.top - 0.01f && r.right <= s.right + 0.01f && r.bottom <= s.bottom + 0.01f

    // ---- 12-13. Masuk dan keluar tampilan Lirik di potret dan lanskap (mode tata letak) ----
    @Test fun enteringAndLeavingLyrics_portrait_usesTheNormalLayoutBothWays() {
        assertEquals(PlayerLayoutMode.FIT_PORTRAIT, PlayerLayout.mode(false, false, 780f, 1f))   // pemutar biasa
        assertEquals(PlayerLayoutMode.FIT_PORTRAIT, PlayerLayout.mode(false, true, 780f, 1f))    // lirik potret = tetap seperti biasa
        assertEquals(PlayerLayoutMode.FIT_PORTRAIT, PlayerLayout.mode(false, false, 780f, 1f))   // kembali
    }

    @Test fun enteringAndLeavingLyrics_landscape_usesTheSimplifiedViewThenTheTwoPanePlayer() {
        assertEquals(PlayerLayoutMode.LANDSCAPE_PANES, PlayerLayout.mode(true, false, 360f, 1f))
        assertEquals(PlayerLayoutMode.LYRICS_LANDSCAPE, PlayerLayout.mode(true, true, 360f, 1f))
        assertEquals(PlayerLayoutMode.LANDSCAPE_PANES, PlayerLayout.mode(true, false, 360f, 1f))  // tombol Kembali
    }

    @Test fun rotatingWhileLyricsAreOpen_switchesBetweenTheTwoLyricsLayouts_withoutLosingTheLyricsState() {
        // Status "lirik terbuka" tidak ikut berubah; hanya tata letaknya.
        val portrait = PlayerLayout.mode(false, true, 780f, 1f); val land = PlayerLayout.mode(true, true, 360f, 1f)
        assertTrue(portrait == PlayerLayoutMode.FIT_PORTRAIT && land == PlayerLayoutMode.LYRICS_LANDSCAPE)
    }

    // ---- 14. Visualizer proporsional dan dalam batas layar di lanskap ----
    @Test fun landscape_everythingStaysInsideTheSafeArea_withoutOverlap_forManyScreens() {
        for ((w, h) in screens) for (viz in listOf(true, false)) {
            val c = LRect(0f, 0f, w, h); val sys = LInsets(top = 24f, bottom = 16f); val cut = LInsets(left = 40f, right = 0f)
            val l = LyricsViewLayout.landscape(c, sys, cut, viz)
            val safe = VisualizerLayout.safeArea(c, sys, cut)
            val parts = listOfNotNull(l.back, l.menu, l.viz, l.lyrics)
            for (p in parts) assertTrue("$w x $h viz=$viz di luar zona aman: $p", inside(p, safe))
            for (i in parts.indices) for (j in i + 1 until parts.size) assertFalse("$w x $h tumpang tindih ${parts[i]} ${parts[j]}", overlaps(parts[i], parts[j]))
        }
    }

    @Test fun visualizer_isProportionalToTheScreenWidth_andNeverStarvesTheLyrics() {
        for ((w, h) in screens) {
            val l = LyricsViewLayout.landscape(LRect(0f, 0f, w, h), none, none, true)
            val v = l.viz
            assertNotNull("$w x $h", v)
            assertTrue("lebar visualizer ${v!!.width} dari $w", v.width >= LyricsViewLayout.MIN_COLUMN_WIDTH_DP - 0.01f && v.width <= w * 0.4f + 0.01f)
            assertTrue("lirik terlalu sempit: ${l.lyrics.width}", l.lyrics.width >= LyricsViewLayout.MIN_LYRICS_WIDTH_DP - 0.01f)
            assertTrue("visualizer harus tinggi (mengisi kolom)", v.height >= (h - 2 * LyricsViewLayout.MARGIN_DP - LyricsViewLayout.BUTTON_DP - LyricsViewLayout.MARGIN_DP) - 0.01f)
        }
    }

    @Test fun wideScreens_getAProportionallyWiderVisualizerColumn() {
        val small = LyricsViewLayout.landscape(LRect(0f, 0f, 640f, 360f), none, none, true).viz!!.width
        val big = LyricsViewLayout.landscape(LRect(0f, 0f, 1280f, 800f), none, none, true).viz!!.width
        assertTrue("$small < $big", big > small)
    }

    @Test fun tooNarrowForBoth_hidesTheVisualizerAndLetsTheLyricsFillTheWidth() {
        val l = LyricsViewLayout.landscape(LRect(0f, 0f, 300f, 300f), none, none, true)      // sisa lebar tidak cukup untuk kolom + lirik minimal
        assertNull(l.viz)
        assertTrue(l.lyrics.width >= 300f - 2 * LyricsViewLayout.MARGIN_DP - 0.01f)
        assertTrue("lirik di bawah baris tombol", l.lyrics.top >= l.back.bottom)
    }

    @Test fun styleWithoutALyricsStrip_keepsTheColumnForLyricsOnly_andButtonsStayVisible() {
        val l = LyricsViewLayout.landscape(LRect(0f, 0f, 800f, 360f), none, none, false)
        assertNull(l.viz)
        assertTrue(l.back.width == LyricsViewLayout.BUTTON_DP && l.menu.width == LyricsViewLayout.BUTTON_DP)
        assertFalse(overlaps(l.back, l.lyrics)); assertFalse(overlaps(l.menu, l.lyrics))
    }

    @Test fun cutoutAndSystemBars_pushEverythingInward() {
        val l = LyricsViewLayout.landscape(LRect(0f, 0f, 800f, 360f), LInsets(top = 24f, bottom = 48f), LInsets(left = 60f), true)
        assertTrue(l.back.left >= 60f + LyricsViewLayout.MARGIN_DP - 0.01f && l.back.top >= 24f + LyricsViewLayout.MARGIN_DP - 0.01f)
        assertTrue(l.lyrics.bottom <= 360f - 48f - LyricsViewLayout.MARGIN_DP + 0.01f)
    }

    @Test fun layoutIsPure_sameInputsSameOutput() {
        val a = LyricsViewLayout.landscape(LRect(0f, 0f, 800f, 360f), none, none, true)
        assertEquals(a, LyricsViewLayout.landscape(LRect(0f, 0f, 800f, 360f), none, none, true))
    }
}
