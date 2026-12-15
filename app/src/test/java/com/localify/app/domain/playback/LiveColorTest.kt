package com.localify.app.domain.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveColorTest {
    @Test fun dynamicHue_cyclesFullCircle_andNeverNegative() {
        assertEquals(0f, LiveColor.dynamicHue(0f), 0.001f)
        assertEquals(180f, LiveColor.dynamicHue(LiveColor.CYCLE_S / 2f), 0.01f)
        assertEquals(0f, LiveColor.dynamicHue(LiveColor.CYCLE_S), 0.01f)
        assertTrue(LiveColor.dynamicHue(-5f) in 0f..360f)
    }

    @Test fun spectrumHue_redToViolet() {
        assertEquals(0f, LiveColor.spectrumHue(0f), 0f)
        assertEquals(270f, LiveColor.spectrumHue(1f), 0f)
        assertEquals(0f, LiveColor.spectrumHue(-1f), 0f)
        assertEquals(270f, LiveColor.spectrumHue(2f), 0f)
    }

    private fun bars(vararg peaks: Pair<Int, Float>, n: Int = 40) = FloatArray(n).also { a -> peaks.forEach { (i, v) -> a[i] = v } }

    @Test fun silence_returnsNull() {
        assertNull(LiveColor.frequencyHue(FloatArray(40)))
        assertNull(LiveColor.frequencyHue(FloatArray(1)))
    }

    @Test fun bassIsRed_trebleIsViolet_midBetween() {
        val bass = LiveColor.frequencyHue(bars(0 to 0.9f, 1 to 0.8f))!!
        val mid = LiveColor.frequencyHue(bars(14 to 0.9f))!!
        val treble = LiveColor.frequencyHue(bars(36 to 0.9f, 37 to 0.8f))!!
        assertEquals(0f, bass, 0.001f)
        assertEquals(270f, treble, 0.001f)
        assertTrue(mid > bass && mid < treble)
    }

    @Test fun highFrequencyGivesHigherHueThanLow() {
        val a = LiveColor.frequencyHue(bars(8 to 0.7f))!!
        val b = LiveColor.frequencyHue(bars(20 to 0.7f))!!
        assertTrue(b > a)
    }

    @Test fun smooth_movesTowardTarget() {
        assertEquals(50f, LiveColor.smooth(0f, 100f, 0.5f), 0.001f)
        assertEquals(100f, LiveColor.smooth(0f, 100f, 5f), 0.001f)
        assertEquals(0f, LiveColor.smooth(0f, 100f, -1f), 0.001f)
    }

    @Test fun fromHue_isReadableAndWraps() {
        for (h in listOf(0f, 60f, 120f, 240f, 270f, 359f, -30f, 400f)) {
            val c = AuroraPalette.fromHue(h)
            assertTrue("hue $h terlalu gelap", AuroraPalette.luminance(c.low) >= AuroraPalette.MIN_LUMINANCE - 0.001)
            assertTrue(AuroraPalette.luminance(c.high) >= AuroraPalette.MIN_LUMINANCE - 0.001)
        }
        assertEquals(AuroraPalette.fromHue(10f), AuroraPalette.fromHue(370f))
        assertNotNull(AuroraPalette.fromHue(Float.MAX_VALUE.coerceAtMost(1e6f)))
    }

    @Test fun colorModes_livePerPlayer_andManualStillAvailable() {
        val music = ColorMode.options(VisualizerPlayer.MUSIC); val video = ColorMode.options(VisualizerPlayer.VIDEO)
        assertTrue(ColorMode.DYNAMIC in music && ColorMode.FREQUENCY in music && ColorMode.MANUAL in music && ColorMode.PALETTE in music && ColorMode.COVER in music)
        assertTrue(ColorMode.DYNAMIC in video && ColorMode.FREQUENCY in video && ColorMode.MANUAL in video && ColorMode.PALETTE in video)
        assertTrue(ColorMode.COVER !in video) // Video tidak menawarkan "Dari sampul"
        assertTrue(ColorMode.isLive(ColorMode.DYNAMIC) && ColorMode.isLive(ColorMode.FREQUENCY) && !ColorMode.isLive(ColorMode.MANUAL))
        assertEquals(ColorMode.FREQUENCY, ColorMode.resolve(VisualizerPlayer.VIDEO, "frequency"))
        assertEquals(ColorMode.PALETTE, ColorMode.resolve(VisualizerPlayer.VIDEO, "cover")) // nilai lama tetap aman
        assertEquals(ColorMode.MANUAL, ColorMode.effective(ColorMode.MANUAL, onCover = false))
        assertEquals(ColorMode.DYNAMIC, ColorMode.effective(ColorMode.DYNAMIC, onCover = false))
    }
}
