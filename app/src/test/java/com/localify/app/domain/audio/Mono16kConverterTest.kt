package com.localify.app.domain.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

class Mono16kConverterTest {

    private fun convert(conv: Mono16kConverter, input: ShortArray, chunk: Int = input.size): FloatArray {
        val out = ArrayList<Float>()
        var i = 0
        while (i < input.size) {
            val n = min(chunk, input.size - i)
            conv.process(input.copyOfRange(i, i + n), n).forEach { out.add(it) }
            i += n
        }
        conv.finish().forEach { out.add(it) }
        return out.toFloatArray()
    }

    private fun sine(rate: Int, freq: Double, seconds: Double, amp: Double, channels: Int): ShortArray {
        val frames = (rate * seconds).toInt()
        val data = ShortArray(frames * channels)
        for (n in 0 until frames) {
            val v = (amp * 32767.0 * sin(2.0 * PI * freq * n / rate)).toInt().toShort()
            for (c in 0 until channels) data[n * channels + c] = v
        }
        return data
    }

    @Test fun sameRateMono_passesValuesThroughScaled() {
        val out = convert(Mono16kConverter(16_000, 1), shortArrayOf(0, 16384, -16384, 32767))
        assertEquals(4, out.size)
        assertEquals(0f, out[0], 1e-6f)
        assertEquals(0.5f, out[1], 1e-6f)
        assertEquals(-0.5f, out[2], 1e-6f)
        assertEquals(32767f / 32768f, out[3], 1e-6f)
    }

    @Test fun stereo_isAveragedIntoMono() {
        val out = convert(Mono16kConverter(16_000, 2), shortArrayOf(16384, -16384, 16384, 16384))
        assertEquals(2, out.size)
        assertEquals(0f, out[0], 1e-6f)
        assertEquals(0.5f, out[1], 1e-6f)
    }

    @Test fun rate48k_keepsLengthFrequencyAndLevel() {
        val out = convert(Mono16kConverter(48_000, 1), sine(48_000, 1000.0, 1.0, 0.5, 1))
        assertEquals(16_000, out.size)
        val rms = sqrt(out.map { (it * it).toDouble() }.average())
        assertTrue("rms=" + rms, rms in 0.34..0.36)
        var crossings = 0
        for (i in 1 until out.size) if (out[i - 1] * out[i] < 0f) crossings++
        assertTrue("crossings=" + crossings, crossings in 1990..2010)
    }

    @Test fun rate44100Stereo_givesExactlyOneSecondOfSamples() {
        val out = convert(Mono16kConverter(44_100, 2), sine(44_100, 440.0, 1.0, 0.5, 2))
        assertEquals(16_000, out.size)
    }

    @Test fun oddChunkSizes_giveSameResultAsOneShot() {
        val input = sine(44_100, 523.0, 0.5, 0.6, 2)
        val whole = convert(Mono16kConverter(44_100, 2), input)
        val chunked = convert(Mono16kConverter(44_100, 2), input, chunk = 1001)
        assertEquals(whole.size, chunked.size)
        var maxDiff = 0f
        for (i in whole.indices) maxDiff = maxOf(maxDiff, abs(whole[i] - chunked[i]))
        assertTrue("maxDiff=" + maxDiff, maxDiff < 1e-5f)
    }

    @Test fun upsample8kTo16k_doublesLengthAndKeepsLevel() {
        val out = convert(Mono16kConverter(8_000, 1), ShortArray(8_000) { 1000 })
        assertEquals(16_000, out.size)
        assertTrue(out.all { abs(it - 1000f / 32768f) < 1e-6f })
    }

    @Test fun emptyInput_givesEmptyOutput() {
        assertEquals(0, convert(Mono16kConverter(48_000, 2), ShortArray(0)).size)
    }

    @Test fun buffer_respectsLimitAndKeepsData() {
        val b = FloatPcmBuffer(maxSamples = 10, initialCapacity = 4)
        b.append(floatArrayOf(1f, 2f, 3f, 4f, 5f, 6f))
        b.append(floatArrayOf(7f, 8f, 9f, 10f))
        assertEquals(10, b.size)
        assertFalse(b.overflowed)
        b.append(floatArrayOf(11f))
        assertTrue(b.overflowed)
        assertEquals(10, b.size)
        assertEquals(listOf(1f, 2f, 3f, 4f, 5f, 6f, 7f, 8f, 9f, 10f), b.toExactArray().toList())
    }

    @Test fun buffer_growsBeyondInitialCapacity() {
        val b = FloatPcmBuffer(maxSamples = 1000, initialCapacity = 16)
        b.append(FloatArray(100) { it.toFloat() })
        assertEquals(100, b.size)
        val exact = b.toExactArray()
        assertEquals(100, exact.size)
        assertEquals(99f, exact[99], 0f)
    }
}
