package com.localify.app.domain.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

class LowShelfFilterTest {
    private val fs = 44_100

    /** Mengukur penguatan (dB) nada sinus [freq] setelah melewati filter (amplitudo kecil: pembatas bass tidak bekerja), transien dibuang. */
    private fun measureGainDb(gainDb: Float, freq: Float, rate: Int = fs, channels: Int = 1): Float {
        val f = LowShelfFilter(rate, channels)
        f.setGainDb(gainDb)
        val n = rate * 2
        var inSq = 0.0
        var outSq = 0.0
        for (i in 0 until n) {
            val s = (0.1 * sin(2 * PI * freq * i / rate)).toFloat()
            val y = f.process(s, 0)
            if (i >= n / 2) { inSq += s * s; outSq += y * y }
        }
        return (20 * log10(sqrt(outSq) / sqrt(inSq))).toFloat()
    }

    private val levels = listOf(0.25f, 0.5f, 0.75f, 1f)           // kekuatan Bass 25%, 50%, 75%, 100%
    private fun gainFor(strength: Float) = DigitalBass.gainDb(true, (strength * 1000).toInt())

    // ---- Bass OFF ----
    @Test fun bassOff_isBitExactPassthrough() {
        val f = LowShelfFilter(fs, 2)
        for (v in listOf(0f, 0.3f, -0.77f, 1f, -1f, 0.123456789f)) { assertEquals(v, f.process(v, 0), 0f); assertEquals(v, f.process(v, 1), 0f) }
        // juga setelah dinyalakan lalu dimatikan lagi
        f.setGainDb(9f); repeat(500) { f.process(0.5f, 0) }; f.setGainDb(0f)
        for (v in listOf(0.25f, -0.5f, 0.9f)) assertEquals(v, f.process(v, 0), 0f)
    }

    // ---- Respons frekuensi per tingkat ----
    @Test fun response_isFlatAboveShelf_andNearlyUnattenuated_atEveryStrength() {
        for (s in levels) {
            val g = gainFor(s)
            val headroom = g / LowShelfFilter.HEADROOM_DIVISOR.toFloat()          // maks. 1 dB
            val mid = measureGainDb(g, 1000f)
            assertTrue("kekuatan $s: 1 kHz $mid", mid in (-headroom - 0.15f)..(-headroom + 0.15f))
            for (f in listOf(500f, 4000f, 14000f)) {
                val v = measureGainDb(g, f)
                assertEquals("kekuatan $s: ${f.toInt()} Hz vs 1 kHz", mid, v, 0.15f)
            }
            assertTrue("peredaman global <= 1 dB (sebelumnya sampai 4 dB): $mid", mid >= -1.15f)
        }
    }

    @Test fun response_bassIsBoostedBelowShelf_andRisesWithStrength() {
        var prev40 = -99f
        for (s in levels) {
            val g = gainFor(s)
            val b40 = measureGainDb(g, 40f); val b60 = measureGainDb(g, 60f); val b100 = measureGainDb(g, 100f); val b230 = measureGainDb(g, 230f)
            val mid = measureGainDb(g, 1000f)
            assertTrue("kekuatan $s: 40 Hz $b40 vs mid $mid", b40 - mid >= 0.85f * g)
            assertTrue("60 Hz $b60", b60 - mid >= 0.7f * g)
            assertTrue("urutan 40 > 60 > 100 > 230: $b40 $b60 $b100 $b230", b40 > b60 && b60 > b100 && b100 > b230)
            assertTrue("100 Hz di titik tengah shelf (+-1,5 dB dari g/2): $b100", abs((b100 - mid) - g / 2f) < 1.5f)
            assertTrue("230 Hz hampir kembali ke tengah (<= 25% g): ${b230 - mid}", b230 - mid <= 0.25f * g + 0.3f)
            assertTrue("naik menurut kekuatan", b40 > prev40); prev40 = b40
        }
    }

    @Test fun response_isConsistentAcrossSupportedSampleRates() {
        val g = gainFor(1f)
        val ref = mapOf(60f to measureGainDb(g, 60f, 44_100), 1000f to measureGainDb(g, 1000f, 44_100), 14000f to measureGainDb(g, 14000f, 44_100))
        for (rate in listOf(32_000, 48_000, 88_200, 96_000)) for ((f, expected) in ref) {
            assertEquals("${f.toInt()} Hz @ $rate", expected, measureGainDb(g, f, rate), 0.8f)
        }
    }

    // ---- Puncak dan clipping ----
    private fun peakOf(gainDb: Float, freq: Float, amp: Float, rate: Int = fs): Float {
        val f = LowShelfFilter(rate, 1); f.setGainDb(gainDb)
        var peak = 0f
        for (i in 0 until rate) peak = maxOf(peak, abs(f.process((amp * sin(2 * PI * freq * i / rate)).toFloat(), 0)))
        return peak
    }

    @Test fun neverExceedsFullScale_atAnyStrengthAndFrequency_evenForLoudInput() {
        for (s in levels) for (freq in listOf(30f, 40f, 60f, 100f, 230f, 1000f, 10000f)) for (amp in listOf(0.5f, 0.9f, 0.99f, 1f)) {
            val p = peakOf(gainFor(s), freq, amp)
            assertTrue("s=$s f=$freq a=$amp puncak $p", p <= 1.0f)
        }
    }

    @Test fun loudBass_isLimitedBelowFullScale_butStillNotAttenuatedBelowTheInput() {
        val p = peakOf(12f, 50f, 0.95f)
        assertTrue("puncak $p", p <= LowShelfFilter.CEILING.toFloat() + 1e-4f)
        assertTrue("bass keras tidak lebih pelan dari masukan setelah headroom: $p", p >= 0.95f * 0.89f)
    }

    /** Amplitudo komponen [freq] pada sinyal (Goertzel disederhanakan lewat korelasi). */
    private fun component(sig: FloatArray, freq: Float, rate: Int): Double {
        var re = 0.0; var im = 0.0
        for (i in sig.indices) { val w = 2 * PI * freq * i / rate; re += sig[i] * cos(w); im += sig[i] * sin(w) }
        return 2 * sqrt(re * re + im * im) / sig.size
    }

    @Test fun vocalBand_isNotDuckedWhenBassIsLoud_limiterActsOnTheBassAdditionOnly() {
        val rate = fs
        val f = LowShelfFilter(rate, 1); f.setGainDb(12f)
        val n = rate                                     // 1 detik; 1000 Hz dan 50 Hz tepat memuat siklus bulat
        val out = FloatArray(n)
        for (i in 0 until n) out[i] = f.process((0.5 * sin(2 * PI * 1000 * i / rate) + 0.45 * sin(2 * PI * 50 * i / rate)).toFloat(), 0)
        val expectedMid = 0.5 * 10.0.pow(-1.0 / 20.0)       // hanya headroom 1 dB
        val mid = component(out, 1000f, rate)
        assertTrue("vokal 1 kHz: $mid vs $expectedMid", abs(20 * log10(mid / expectedMid)) < 0.6)
        assertTrue(out.maxOf { abs(it) } <= 1.0f)
    }

    @Test fun limiterRecovers_afterLoudPassage() {
        val f = LowShelfFilter(fs, 1); f.setGainDb(12f)
        for (i in 0 until fs) f.process((0.98 * sin(2 * PI * 45 * i / fs)).toFloat(), 0)   // paksa pembatas bekerja
        var peak = 0f
        for (i in 0 until fs * 2) { val y = abs(f.process((0.1 * sin(2 * PI * 45 * i / fs)).toFloat(), 0)); if (i > fs) peak = maxOf(peak, y) }
        assertTrue("setelah lagu tenang bass kembali penuh: $peak", peak > 0.1f * 10.0.pow(9.0 / 20.0))
    }

    @Test fun gain_isClampedToTwelveDb() {
        val f = LowShelfFilter(fs, 1)
        f.setGainDb(40f); assertEquals(12f, f.gainDb, 0f)
        f.setGainDb(-3f); assertEquals(0f, f.gainDb, 0f)
    }

    @Test fun softClip_neverExceedsOne_andKeepsQuietSamples() {
        assertEquals(0.5f, LowShelfFilter.softClip(0.5f), 0f)
        assertEquals(-0.8f, LowShelfFilter.softClip(-0.8f), 0f)
        for (x in listOf(0.95f, 1f, 1.5f, 3f, 100f)) {
            val y = LowShelfFilter.softClip(x)
            assertTrue("clip($x)=$y", y < 1.0f + 1e-6f && y > 0.9f)
            assertEquals(-y, LowShelfFilter.softClip(-x), 1e-6f)
        }
    }

    @Test fun channelsKeepSeparateState() {
        val f = LowShelfFilter(fs, 2)
        f.setGainDb(12f)
        var rightMax = 0f
        for (i in 0 until 2_000) {
            f.process((0.5 * sin(2 * PI * 50 * i / fs)).toFloat(), 0)
            rightMax = maxOf(rightMax, abs(f.process(0f, 1)))
        }
        assertEquals(0f, rightMax, 0f)
    }

    @Test fun mapping_slider_to_gain() {
        assertEquals(0f, DigitalBass.gainDb(false, 1000), 0f)
        assertEquals(0f, DigitalBass.gainDb(true, 0), 0f)
        assertEquals(6f, DigitalBass.gainDb(true, 500), 0.0001f)
        assertEquals(12f, DigitalBass.gainDb(true, 1000), 0.0001f)
        assertEquals(12f, DigitalBass.gainDb(true, 5000), 0.0001f)
    }

    private fun Double.pow(e: Double) = Math.pow(this, e)
}

class DigitalBassSlewTest {
    @Test fun slew_movesInSmallSteps_andReachesTarget() {
        var g = 0f
        var steps = 0
        while (g != 12f && steps < 100) {
            val next = DigitalBass.slew(g, 12f)
            assertTrue(next - g <= DigitalBass.MAX_STEP_DB + 1e-6f)
            g = next
            steps++
        }
        assertEquals(12f, g, 0f)
        assertEquals(24, steps)
    }

    @Test fun slew_downwardAndNoOvershoot() {
        var g = 12f
        while (g != 0f) { val n = DigitalBass.slew(g, 0f); assertTrue(g - n <= DigitalBass.MAX_STEP_DB + 1e-6f); g = n }
        assertEquals(5f, DigitalBass.slew(5f, 5f), 0f)
        assertEquals(5.3f, DigitalBass.slew(5f, 5.3f), 0f)
    }
}
