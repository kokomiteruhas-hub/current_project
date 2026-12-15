package com.localify.app.domain.playback

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.sin

/** Tes tiap mode uji "Resolusi bass": 1024, 2048, 4096, dan gabungan (bass 4096 + sisanya 1024). */
class BassResolutionTest {
    private val sr = 44_100
    private val bands = 40

    private fun tones(vararg t: Pair<Double, Double>, n: Int = 8192): FloatArray =
        FloatArray(n) { i -> t.sumOf { (f, a) -> a * sin(2 * PI * f * i / sr) }.toFloat() }

    private fun analyze(mode: BassResolution, signal: FloatArray): FloatArray {
        val an = mode.newAnalyzer(sr, bands)
        val w = signal.copyOfRange(signal.size - an.windowSize, signal.size) // sampel terbaru di ujung
        return FloatArray(bands).also { an.analyze(w, it) }
    }

    private fun expectedBand(f: Double) = (bands * ln(f / 40.0) / ln(300.0)).toInt()
    private fun peak(r: FloatArray, from: Int = 0, to: Int = bands) = (from until to).maxByOrNull { r[it] }!!

    @Test fun windowSizes_followTheMode() {
        assertEquals(1024, BassResolution.FFT_1024.newAnalyzer(sr, bands).windowSize)
        assertEquals(2048, BassResolution.FFT_2048.newAnalyzer(sr, bands).windowSize)
        assertEquals(4096, BassResolution.FFT_4096.newAnalyzer(sr, bands).windowSize)
        assertEquals(4096, BassResolution.COMBINED.newAnalyzer(sr, bands).windowSize)
    }

    @Test fun defaultIs1024_andResetValueRoundTrips() {
        assertEquals(BassResolution.FFT_1024, BassResolution.DEFAULT)
        assertEquals(BassResolution.FFT_1024, VisualizerSettings().bassRes)
        assertEquals(BassResolution.FFT_1024, BassResolution.fromStored(null))
        assertEquals(BassResolution.FFT_1024, BassResolution.fromStored("zzz"))
        for (m in BassResolution.entries) assertEquals(m, BassResolution.fromStored(m.stored))
        val changed = VisualizerSettings(bassRes = BassResolution.COMBINED)
        assertEquals(BassResolution.DEFAULT, changed.copy(bassRes = BassResolution.DEFAULT).bassRes)
    }

    @Test fun everyMode_singleToneIsOnePeakAtTheRightBand() {
        for (m in BassResolution.entries) for (f in listOf(440.0, 1000.0, 8000.0)) {
            val r = analyze(m, tones(f to 0.5))
            assertTrue("$m $f Hz: puncak ${peak(r)} vs ${expectedBand(f)}", abs(peak(r) - expectedBand(f)) <= 3)
            assertTrue("$m $f Hz: terlalu banyak batang aktif ${r.count { it > 0.4f }}", r.count { it > 0.4f } <= 8)
        }
    }

    @Test fun every_mode_bassTonePeaksInBassRegion() {
        for (m in BassResolution.entries) {
            val r = analyze(m, tones(80.0 to 0.5))
            assertTrue("$m puncak ${peak(r)}", peak(r) <= 8)
            assertTrue("$m treble harus tenang", r.slice(28 until bands).all { it < 0.25f })
        }
    }

    @Test fun biggerFft_separatesBassTonesBetter() {
        val fs = listOf(50.0, 65.0, 80.0, 100.0, 130.0, 160.0, 200.0, 250.0)
        fun distinct(m: BassResolution) = fs.map { peak(analyze(m, tones(it to 0.5)), 0, 20) }.toSet().size
        assertTrue("1024 menyatukan nada: ${distinct(BassResolution.FFT_1024)}", distinct(BassResolution.FFT_1024) <= 6)
        for (m in listOf(BassResolution.FFT_2048, BassResolution.FFT_4096, BassResolution.COMBINED)) {
            assertTrue("$m hanya ${distinct(m)} puncak berbeda", distinct(m) >= 7)
        }
    }

    @Test fun twoCloseBassTones_areSeparatedOnlyByLargeFft() {
        val sig = tones(60.0 to 0.4, 90.0 to 0.4)
        fun valleyDepth(m: BassResolution): Float {
            val r = analyze(m, sig)
            val a = r.slice(0..13)
            val p1 = a.indices.maxByOrNull { a[it] }!!
            // cari puncak kedua di sisi lain, lalu kedalaman lembah di antaranya
            val others = a.indices.filter { abs(it - p1) >= 3 }
            if (others.isEmpty()) return 0f
            val p2 = others.maxByOrNull { a[it] }!!
            val lo = minOf(p1, p2); val hi = maxOf(p1, p2)
            val valley = (lo..hi).minOf { a[it] }
            return minOf(a[p1], a[p2]) - valley
        }
        assertTrue(valleyDepth(BassResolution.FFT_4096) > valleyDepth(BassResolution.FFT_1024))
        assertTrue(valleyDepth(BassResolution.COMBINED) > valleyDepth(BassResolution.FFT_1024))
    }

    @Test fun combined_bassComesFrom4096_andTheRestFrom1024_exactly() {
        val sig = tones(80.0 to 0.3, 160.0 to 0.2, 1000.0 to 0.3, 8000.0 to 0.3)
        val combined = analyze(BassResolution.COMBINED, sig)
        val small = analyze(BassResolution.FFT_1024, sig)
        val big = analyze(BassResolution.FFT_4096, sig)
        for (b in 0 until SpectrumAnalyzer.DEFAULT_BASS_BANDS) assertEquals("bass $b", big[b], combined[b], 1e-6f)
        for (b in SpectrumAnalyzer.DEFAULT_BASS_BANDS until bands) assertEquals("sisanya $b", small[b], combined[b], 1e-6f)
    }

    @Test fun trebleResponseDoesNotUseLongWindowInCombined() {
        // Ledakan treble di 1024 sampel terakhir saja: gabungan harus melihatnya sama kuat seperti 1024 murni (jendela 4096 akan mengencerkannya).
        val burst = FloatArray(8192).also { x -> for (i in 8192 - 1024 until 8192) x[i] = (0.5 * sin(2 * PI * 8000 * i / sr)).toFloat() }
        val small = analyze(BassResolution.FFT_1024, burst)
        val combined = analyze(BassResolution.COMBINED, burst)
        val big = analyze(BassResolution.FFT_4096, burst)
        val e = expectedBand(8000.0)
        assertEquals(small[e], combined[e], 1e-6f)
        assertTrue(big[e] < small[e] - 0.05f)
    }

    @Test fun silence_isZeroInEveryMode() {
        for (m in BassResolution.entries) assertTrue(analyze(m, FloatArray(8192)).all { it == 0f })
    }

    @Test fun shortSamples_areRejected() {
        val an = BassResolution.COMBINED.newAnalyzer(sr, bands)
        var failed = false
        try { an.analyze(FloatArray(1024), FloatArray(bands)) } catch (e: IllegalArgumentException) { failed = true }
        assertTrue(failed)
    }

    @Test fun legacyConstructor_behavesAs1024() {
        val sig = tones(440.0 to 0.5, n = 1024)
        val legacy = FloatArray(bands).also { SpectrumAnalyzer(sr, bands, 1024).analyze(sig, it) }
        val viaMode = FloatArray(bands).also { BassResolution.FFT_1024.newAnalyzer(sr, bands).analyze(sig, it) }
        assertArrayEquals(legacy, viaMode, 0f)
        assertFalse(legacy.all { it == 0f })
    }
}
