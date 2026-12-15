package com.localify.app.domain.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class SpectrumTest {
    private val sr = 44_100

    @Test fun fft_ofImpulse_isFlat() {
        val re = FloatArray(8); val im = FloatArray(8); re[0] = 1f
        Fft.transform(re, im)
        for (i in 0 until 8) { assertEquals(1f, re[i], 1e-5f); assertEquals(0f, im[i], 1e-5f) }
    }

    @Test fun fft_ofSine_peaksAtItsBin() {
        val n = 64
        val re = FloatArray(n) { sin(2.0 * PI * 4 * it / n).toFloat() }; val im = FloatArray(n)
        Fft.transform(re, im)
        val mag = FloatArray(n / 2) { kotlin.math.sqrt(re[it] * re[it] + im[it] * im[it]) }
        assertEquals(4, mag.indices.maxByOrNull { mag[it] })
    }

    private fun tone(freq: Float, amp: Float = 0.8f) = FloatArray(1024) { (amp * sin(2.0 * PI * freq * it / sr)).toFloat() }

    @Test fun silence_isAllZero() {
        val a = SpectrumAnalyzer(sr); val out = FloatArray(a.bands)
        a.analyze(FloatArray(1024), out)
        assertTrue(out.all { it == 0f })
    }

    @Test fun tone_lightsTheBandContainingIt() {
        val a = SpectrumAnalyzer(sr); val out = FloatArray(a.bands)
        a.analyze(tone(1000f), out)
        val top = out.indices.maxByOrNull { out[it] }!!
        // 1 kHz berada kira-kira di sepertiga atas skala logaritmik 40 Hz..16 kHz: batang puncak jelas menonjol dari yang jauh.
        assertTrue(out[top] > 0.5f)
        assertTrue(out[top] > out[(top + 12).coerceAtMost(a.bands - 1)] || top + 12 >= a.bands)
        assertTrue(out[top] > out[(top - 12).coerceAtLeast(0)] || top - 12 < 0)
        val lowTone = FloatArray(a.bands); a.analyze(tone(100f), lowTone)
        assertTrue(lowTone.indices.maxByOrNull { lowTone[it] }!! < top)
    }

    @Test fun louderTone_givesTallerBar() {
        val a = SpectrumAnalyzer(sr)
        val quiet = FloatArray(a.bands); val loud = FloatArray(a.bands)
        a.analyze(tone(1000f, 0.05f), quiet); a.analyze(tone(1000f, 0.8f), loud)
        assertTrue(loud.max() > quiet.max())
    }

    @Test fun delayParse() {
        assertEquals(250, VisualizerSettings.parseDelay(null))
        assertEquals(300, VisualizerSettings.parseDelay("300"))
        assertEquals(250, VisualizerSettings.parseDelay("77"))
    }

    @Test fun enumsParse() {
        assertEquals(VisualizerStyle.OFF, VisualizerStyle.fromStored(null))
        assertEquals(VisualizerStyle.WAVEFORM, VisualizerStyle.fromStored("line"))
        assertEquals(VisualizerStyle.BARS, VisualizerStyle.fromStored("mirror"))
        assertEquals(VisualizerStyle.CIRCULAR, VisualizerStyle.fromStored("circular"))
        assertEquals(VisualizerIntensity.MEDIUM, VisualizerIntensity.fromStored("x"))
        assertTrue(abs(VisualizerIntensity.HIGH.gain - 1.4f) < 1e-6f)
    }
}
