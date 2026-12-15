package com.localify.app.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import com.localify.app.domain.playback.SpectrumAnalyzer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.ln
import kotlin.math.sin

/**
 * Tes regresi untuk jalur masuk audio yang SEBENARNYA: sinyal diubah menjadi buffer byte direct berurutan byte little-endian (seperti yang
 * diberikan ExoPlayer ke AudioProcessor), dilewatkan lewat [SpectrumTapProcessor] asli, lalu dianalisis dengan [SpectrumAnalyzer].
 * Menangkap bug urutan byte (buffer duplicate() selalu BIG_ENDIAN) yang membuat sampel terbaca sebagai derau lebar.
 */
@OptIn(UnstableApi::class)
class SpectrumTapProcessorTest {
    private val sr = 44_100
    private val bands = 40

    private fun newTap(encoding: Int, channels: Int): SpectrumTapProcessor {
        val t = SpectrumTapProcessor()
        t.retain()
        t.configure(AudioProcessor.AudioFormat(sr, channels, encoding))
        @Suppress("DEPRECATION") t.flush()
        return t
    }

    /** Buffer direct little-endian: PCM 16-bit atau float 32-bit, [channels] saluran berisi sinyal yang sama. */
    private fun buffer(signal: FloatArray, from: Int, frames: Int, channels: Int, encoding: Int): ByteBuffer {
        val bps = if (encoding == C.ENCODING_PCM_FLOAT) 4 else 2
        val bb = ByteBuffer.allocateDirect(frames * channels * bps).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until frames) repeat(channels) {
            val v = signal[from + i]
            if (encoding == C.ENCODING_PCM_FLOAT) bb.putFloat(v) else bb.putShort((v * 32767f).toInt().coerceIn(-32768, 32767).toShort())
        }
        bb.flip()
        return bb
    }

    private fun tones(vararg tones: Pair<Double, Double>, seconds: Double = 0.5): FloatArray =
        FloatArray((sr * seconds).toInt()) { i -> tones.sumOf { (f, a) -> a * sin(2 * PI * f * i / sr) }.toFloat() }

    private fun spectrumOf(signal: FloatArray, encoding: Int, channels: Int): Pair<FloatArray, ByteBuffer> {
        val tap = newTap(encoding, channels)
        var last: ByteBuffer? = null
        var pos = 0
        while (pos < signal.size) {
            val n = minOf(1470, signal.size - pos) // sekitar 33 ms per buffer, seperti pengiriman nyata
            val b = buffer(signal, pos, n, channels, encoding)
            tap.queueInput(b)
            last = tap.output
            pos += n
        }
        val w = FloatArray(1024)
        assertTrue(tap.snapshot(w))
        val raw = FloatArray(bands)
        SpectrumAnalyzer(sr, bands, 1024).analyze(w, raw)
        return raw to last!!
    }

    private fun expectedBand(freq: Double) = (bands * ln(freq / 40.0) / ln(300.0)).toInt()
    private fun peak(raw: FloatArray) = raw.indices.maxByOrNull { raw[it] }!!
    private fun active(raw: FloatArray) = raw.count { it > 0.4f }

    @Test fun tone440_littleEndian16bit_isOneClearPeak_notNoise() {
        val (raw, _) = spectrumOf(tones(440.0 to 0.5), C.ENCODING_PCM_16BIT, 2)
        assertTrue("puncak ${peak(raw)} jauh dari ${expectedBand(440.0)}", kotlin.math.abs(peak(raw) - expectedBand(440.0)) <= 2)
        assertTrue("batang aktif ${active(raw)} (derau lebar bila banyak)", active(raw) <= 6)
    }

    @Test fun bassTone80Hz_peaksInBassRegion_withQuietTreble() {
        val (raw, _) = spectrumOf(tones(80.0 to 0.5), C.ENCODING_PCM_16BIT, 2)
        assertTrue("puncak ${peak(raw)}", peak(raw) <= 8)
        assertTrue(raw.slice(28 until bands).all { it < 0.25f })
    }

    @Test fun midTone1kHz_peaksInMidRegion() {
        val (raw, _) = spectrumOf(tones(1000.0 to 0.5), C.ENCODING_PCM_16BIT, 2)
        assertTrue(kotlin.math.abs(peak(raw) - expectedBand(1000.0)) <= 3)
        assertTrue(raw.slice(0 until 12).all { it < 0.25f })
    }

    @Test fun trebleTone8kHz_peaksInTrebleRegion() {
        val (raw, _) = spectrumOf(tones(8000.0 to 0.5), C.ENCODING_PCM_16BIT, 2)
        assertTrue("puncak ${peak(raw)}", kotlin.math.abs(peak(raw) - expectedBand(8000.0)) <= 3)
        assertTrue(raw.slice(0 until 24).all { it < 0.25f })
    }

    @Test fun mixedSignal_showsAllThreePeaks() {
        val (raw, _) = spectrumOf(tones(100.0 to 0.25, 1000.0 to 0.25, 8000.0 to 0.25), C.ENCODING_PCM_16BIT, 2)
        for (f in listOf(100.0, 1000.0, 8000.0)) {
            val e = expectedBand(f)
            val local = raw.slice((e - 3).coerceAtLeast(0)..(e + 3).coerceAtMost(bands - 1)).max()
            assertTrue("tidak ada puncak dekat $f Hz (band $e): $local", local > 0.45f)
        }
        // Di antara puncak harus jelas lebih rendah (bukan lantai derau).
        assertTrue(raw[expectedBand(300.0)] < raw[expectedBand(1000.0)])
        assertTrue(raw[expectedBand(3000.0)] < raw[expectedBand(1000.0)])
    }

    @Test fun float32Pcm_givesTheSameResultAs16bit() {
        val signal = tones(440.0 to 0.5)
        val (a, _) = spectrumOf(signal, C.ENCODING_PCM_16BIT, 2)
        val (b, _) = spectrumOf(signal, C.ENCODING_PCM_FLOAT, 2)
        assertEquals(peak(a), peak(b))
        assertTrue(active(b) <= 6)
        for (i in 0 until bands) assertEquals(a[i], b[i], 0.03f)
    }

    @Test fun everyBassResolutionMode_worksThroughTheRealTapPath() {
        val signal = tones(80.0 to 0.25, 1000.0 to 0.25, 8000.0 to 0.25, seconds = 0.5)
        val tap = newTap(C.ENCODING_PCM_16BIT, 2)
        var pos = 0
        while (pos < signal.size) { val n = minOf(1470, signal.size - pos); tap.queueInput(buffer(signal, pos, n, 2, C.ENCODING_PCM_16BIT)); pos += n }
        for (m in com.localify.app.domain.playback.BassResolution.entries) {
            val an = m.newAnalyzer(sr, bands)
            val w = FloatArray(an.windowSize)
            assertTrue("snapshot $m", tap.snapshot(w))
            val raw = FloatArray(bands)
            an.analyze(w, raw)
            for (f in listOf(80.0, 1000.0, 8000.0)) {
                val e = expectedBand(f)
                assertTrue("$m: tidak ada puncak dekat $f Hz", raw.slice((e - 3).coerceAtLeast(0)..(e + 3).coerceAtMost(bands - 1)).max() > 0.45f)
            }
        }
    }

    @Test fun monoInput_works() {
        val (raw, _) = spectrumOf(tones(1000.0 to 0.5), C.ENCODING_PCM_16BIT, 1)
        assertTrue(kotlin.math.abs(peak(raw) - expectedBand(1000.0)) <= 3)
    }

    @Test fun audioIsPassedThroughUnchanged() {
        val signal = tones(440.0 to 0.5, seconds = 0.05)
        val inBuf = buffer(signal, 0, signal.size, 2, C.ENCODING_PCM_16BIT)
        val expected = ByteArray(inBuf.remaining()).also { inBuf.duplicate().get(it) }
        val tap = newTap(C.ENCODING_PCM_16BIT, 2)
        tap.queueInput(inBuf)
        val out = tap.output
        val got = ByteArray(out.remaining()).also { out.get(it) }
        assertArrayEquals(expected, got)
    }

    @Test fun nothingIsCaptured_whenNoVisualizerIsShowing() {
        val tap = SpectrumTapProcessor() // tanpa retain()
        tap.configure(AudioProcessor.AudioFormat(sr, 2, C.ENCODING_PCM_16BIT))
        @Suppress("DEPRECATION") tap.flush()
        val signal = tones(440.0 to 0.5)
        tap.queueInput(buffer(signal, 0, 4096, 2, C.ENCODING_PCM_16BIT))
        val w = FloatArray(1024)
        tap.snapshot(w)
        assertTrue(w.all { it == 0f })
    }
}
