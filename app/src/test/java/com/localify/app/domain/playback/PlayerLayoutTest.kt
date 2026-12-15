package com.localify.app.domain.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerLayoutTest {
    private val strip = VisualizerLayout.MIN_BARS_DP

    // ---- VisualizerSize slider ----
    @Test fun size_anchorsMatchOldChoices_andMaxIsLargerThanOldLarge() {
        assertEquals(0.30f, VisualizerSize.SMALL.fraction, 1e-4f); assertEquals(40f, VisualizerSize.SMALL.stripDp, 1e-3f)
        assertEquals(0.42f, VisualizerSize.MEDIUM.fraction, 1e-4f); assertEquals(56f, VisualizerSize.MEDIUM.stripDp, 1e-3f)
        assertEquals(0.55f, VisualizerSize.LARGE.fraction, 1e-4f); assertEquals(80f, VisualizerSize.LARGE.stripDp, 1e-3f)
        assertTrue(VisualizerSize.MAX.fraction > VisualizerSize.LARGE.fraction && VisualizerSize.MAX.stripDp > VisualizerSize.LARGE.stripDp)
        assertTrue(VisualizerSize.MAX.cornerDp > VisualizerSize.LARGE.cornerDp && VisualizerSize.MAX.dockDp > VisualizerSize.LARGE.dockDp)
    }

    @Test fun size_isMonotonicAndContinuousOverTheWholeSlider() {
        var prevF = -1f; var prevS = -1f
        for (p in 0..100) {
            val s = VisualizerSize(p)
            assertTrue("fraksi turun di $p", s.fraction >= prevF); assertTrue("strip turun di $p", s.stripDp >= prevS)
            prevF = s.fraction; prevS = s.stripDp
        }
        assertTrue(VisualizerSize(51).stripDp - VisualizerSize(50).stripDp < 2f) // tak ada lompatan
    }

    @Test fun size_legacyStoredValuesStillRead_andNewRoundTrips() {
        assertEquals(VisualizerSize.SMALL, VisualizerSize.fromStored("small")); assertEquals(VisualizerSize.MEDIUM, VisualizerSize.fromStored("medium"))
        assertEquals(VisualizerSize.LARGE, VisualizerSize.fromStored("large"))
        assertEquals(VisualizerSize(85), VisualizerSize.fromStored(VisualizerSize(85).stored))
        assertEquals(VisualizerSize.MEDIUM, VisualizerSize.fromStored(null)); assertEquals(VisualizerSize.MEDIUM, VisualizerSize.fromStored("xyz"))
        assertEquals(100, VisualizerSize.fromStored("999").pct); assertEquals(0, VisualizerSize.fromStored("-5").pct)
    }

    @Test fun size_labelShowsNameAndPercent() {
        assertEquals("Kecil (0%)", VisualizerSize.SMALL.label); assertEquals("Sedang (50%)", VisualizerSize.MEDIUM.label)
        assertEquals("Besar (75%)", VisualizerSize.LARGE.label); assertEquals("Maks (100%)", VisualizerSize.MAX.label)
        assertEquals("30%", VisualizerSize(30).label)
    }

    // ---- mode tata letak ----
    @Test fun mode_portraitFitsWhenTallEnough_otherwiseScrollFallback() {
        assertEquals(PlayerLayoutMode.FIT_PORTRAIT, PlayerLayout.mode(false, false, 780f, 1f))
        assertEquals(PlayerLayoutMode.FIT_PORTRAIT, PlayerLayout.mode(false, true, 780f, 1f))
        assertEquals(PlayerLayoutMode.SCROLL, PlayerLayout.mode(false, false, 480f, 1f))
        assertEquals(PlayerLayoutMode.SCROLL, PlayerLayout.mode(false, true, 520f, 1f))
    }

    @Test fun mode_largerSystemFontAndBetweenStripNeedMoreHeight() {
        val h = PlayerLayout.HEADER_DP + PlayerLayout.BOTTOM_BLOCK_DP + PlayerLayout.MIN_COVER_DP + 5f
        assertEquals(PlayerLayoutMode.FIT_PORTRAIT, PlayerLayout.mode(false, false, h, 1f))
        assertEquals(PlayerLayoutMode.SCROLL, PlayerLayout.mode(false, false, h, 1.3f)) // font besar
        assertEquals(PlayerLayoutMode.SCROLL, PlayerLayout.mode(false, false, h, 1f, extraFixed = 64f))
    }

    @Test fun mode_landscapeMusicUsesPanes_landscapeLyricsUsesTheSimplifiedLyricsView() {
        assertEquals(PlayerLayoutMode.LANDSCAPE_PANES, PlayerLayout.mode(true, false, 360f, 1f))
        assertEquals(PlayerLayoutMode.LYRICS_LANDSCAPE, PlayerLayout.mode(true, true, 360f, 1f)) // Lirik lanskap: tampilan sederhana
    }

    // ---- sampul dan strip ----
    @Test fun coverAndStrip_noStrip_coverTakesAllSquareSpace() {
        val c = PlayerLayout.coverAndStrip(360f, 500f, 80f, false)
        assertEquals(360f, c.coverSide, 0.01f); assertEquals(0f, c.strip, 0f)
        assertEquals(300f, PlayerLayout.coverAndStrip(360f, 300f, 80f, false).coverSide, 0.01f)
    }

    @Test fun coverAndStrip_stripShrinksBeforeCoverBelowMinimum_thenHides() {
        val roomy = PlayerLayout.coverAndStrip(360f, 520f, 80f, true)
        assertEquals(80f, roomy.strip, 0.01f); assertEquals(360f, roomy.coverSide, 0.01f).also { assertTrue(roomy.coverSide + roomy.strip + PlayerLayout.GAP_DP <= 520f + 0.01f) }
        val tight = PlayerLayout.coverAndStrip(360f, 140f + 8f + 50f, 120f, true) // sisa 50 dp
        assertEquals(50f, tight.strip, 0.01f); assertEquals(PlayerLayout.MIN_COVER_DP, tight.coverSide, 0.01f)
        val none = PlayerLayout.coverAndStrip(360f, 140f + 8f + 10f, 120f, true) // sisa 10 dp < 24
        assertEquals(0f, none.strip, 0f); assertEquals(158f, none.coverSide, 0.01f)
    }

    @Test fun coverAndStrip_matrixNeverOverflowsAndKeepsCoverAboveMinimum() {
        for (w in listOf(320f, 360f, 412f, 600f)) for (h in listOf(120f, 200f, 300f, 400f, 520f, 700f)) for (wanted in listOf(40f, 80f, 120f)) {
            val c = PlayerLayout.coverAndStrip(w, h, wanted, true)
            val used = c.coverSide + (if (c.strip > 0f) c.strip + PlayerLayout.GAP_DP else 0f)
            assertTrue("meluap w=$w h=$h wanted=$wanted: $used", used <= h + 0.01f)
            assertTrue(c.coverSide <= w + 0.01f)
            if (c.strip > 0f) { assertTrue(c.strip >= strip - 0.01f); assertTrue(c.coverSide >= minOf(w, PlayerLayout.MIN_COVER_DP) - 0.01f) }
        }
    }

    // ---- lirik potret: strip dan panel lirik ----
    @Test fun lyricsPortrait_maxSizeNeverShrinksLyricsBelowMinimum() {
        for (h in listOf(250f, 330f, 420f, 560f)) {
            val area = LRect(0f, 0f, 360f, h)
            val l = VisualizerLayout.lyricsPortrait(area, area, LInsets(), LInsets(), VisualizerSize.MAX.stripDp)
            val strip = l.bars?.height ?: 0f
            val lyrics = h - strip - (if (strip > 0f) VisualizerLayout.STRIP_GAP_DP else 0f)
            assertTrue("h=$h lirik=$lyrics", lyrics >= minOf(h, VisualizerLayout.MIN_LYRICS_PORTRAIT_DP) - 0.01f)
        }
    }

    // ---- video: ukuran dok mengikuti slider tetapi dibatasi ruang ----
    @Test fun videoDock_growsWithSlider_butStaysWithinCapAndSafeArea() {
        val c = LRect(0f, 0f, 800f, 360f); val pic = LRect(0f, 0f, 800f, 360f)
        var prev = 0f
        for (p in listOf(0, 25, 50, 75, 100)) {
            val s = VisualizerSize(p)
            val l = VisualizerLayout.video(c, pic, LInsets(), LInsets(), s.stripDp, 56f, 0f, false, dockMax = s.dockDp)
            val h = l.bars!!.height
            assertTrue(h >= prev); assertTrue(h <= s.dockDp + 0.01f); assertTrue(l.bars!!.bottom <= 360f + 0.01f)
            prev = h
        }
        assertFalse(VisualizerSize.MAX.dockDp > 80f)
    }

    @Test fun betweenStrip_notShownTwiceOnLyricsPage() {
        assertFalse(PlayerLayout.showBetweenStrip(onBetweenPosition = true, lyrics = true, barsStyle = true))   // strip Lirik sudah tampil
        assertTrue(PlayerLayout.showBetweenStrip(true, lyrics = false, barsStyle = true))                      // halaman album: tetap
        assertTrue(PlayerLayout.showBetweenStrip(true, lyrics = true, barsStyle = false))                      // gaya lain (Gelombang) tak punya strip Lirik
        assertFalse(PlayerLayout.showBetweenStrip(false, lyrics = false, barsStyle = true))
    }
}
