package com.localify.app.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sin

/** Pengujian pemroses audio asli (Bass digital + preamp EQ) dengan buffer little-endian seperti yang diberikan ExoPlayer. */
@OptIn(UnstableApi::class)
class DigitalBassProcessorTest {
    private val sr = 44_100

    private fun newProcessor(encoding: Int = C.ENCODING_PCM_16BIT, bass: Pair<Boolean, Int> = false to 0, preamp: Float = 0f): DigitalBassProcessor {
        val p = DigitalBassProcessor()
        p.setBass(bass.first, bass.second); p.setPreampDb(preamp)
        p.configure(AudioProcessor.AudioFormat(sr, 2, encoding))
        @Suppress("DEPRECATION") p.flush()
        return p
    }

    private fun pcm16(samples: ShortArray): ByteBuffer {
        val b = ByteBuffer.allocateDirect(samples.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        samples.forEach { b.putShort(it) }; b.flip(); return b
    }

    private fun run16(p: DigitalBassProcessor, input: ShortArray): ShortArray {
        p.queueInput(pcm16(input))
        val out = p.output
        return ShortArray(out.remaining() / 2) { out.order(ByteOrder.LITTLE_ENDIAN).getShort(it * 2) }
    }

    private fun tone(freq: Double, amp: Double, n: Int) = ShortArray(n * 2) { i -> (amp * 32767 * sin(2 * PI * freq * (i / 2) / sr)).toInt().toShort() }

    @Test fun bassAndPreampOff_isBitExact_16bit() {
        val input = tone(440.0, 0.8, 4096)
        assertEquals(input.toList(), run16(newProcessor(), input).toList())
    }

    @Test fun bassAndPreampOff_isBitExact_float() {
        val p = newProcessor(C.ENCODING_PCM_FLOAT)
        val src = FloatArray(2048) { (0.7 * sin(2 * PI * 330 * it / sr)).toFloat() }
        val b = ByteBuffer.allocateDirect(src.size * 4).order(ByteOrder.LITTLE_ENDIAN); src.forEach { b.putFloat(it) }; b.flip()
        p.queueInput(b)
        val out = p.output.order(ByteOrder.LITTLE_ENDIAN)
        for (i in src.indices) assertEquals(src[i], out.getFloat(i * 4), 0f)
    }

    @Test fun preamp_attenuatesByTheRequestedDb_andNothingElseChanges() {
        val input = tone(1000.0, 0.5, 8192)
        val out = run16(newProcessor(preamp = -6f), input)
        var inP = 0; var outP = 0
        for (i in input.indices) { inP = maxOf(inP, abs(input[i].toInt())); outP = maxOf(outP, abs(out[i].toInt())) }
        assertEquals("preamp -6 dB: ${20 * log10(outP.toDouble() / inP)}", -6.0, 20 * log10(outP.toDouble() / inP), 0.15)
    }

    @Test fun preamp_isIndependentFromBass_bassOnlyDoesNotAttenuateMidMuchMore_thanOneDb() {
        val input = tone(1000.0, 0.5, 8192)
        val out = run16(newProcessor(bass = true to 1000), input)       // Bass 100%, tanpa preamp EQ
        var inP = 0; var outP = 0
        for (i in input.size / 2 until input.size) { inP = maxOf(inP, abs(input[i].toInt())); outP = maxOf(outP, abs(out[i].toInt())) }   // keadaan tunak (transien awal dibuang)
        val db = 20 * log10(outP.toDouble() / inP)
        assertTrue("1 kHz dengan Bass 100%: $db (sebelumnya -4 dB)", db in -1.2..-0.8)
    }

    @Test fun bassAndPreampTogether_stayWithinFullScale_forLoudMaterial() {
        val loud = tone(60.0, 0.97, 16384)
        val out = run16(newProcessor(bass = true to 1000, preamp = -3f), loud)
        assertTrue(out.all { abs(it.toInt()) <= 32767 })
    }

    @Test fun preampCapsAtItsLimit_andNeverAmplifies() {
        val input = tone(500.0, 0.4, 2048)
        val boosted = newProcessor(preamp = +9f)            // nilai positif ditolak: dibatasi ke 0 dB
        assertEquals(input.toList(), run16(boosted, input).toList())
    }
}
