package com.localify.app.domain.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sin

class VirtualSurroundTest {
    private val out = FloatArray(2)

    private fun settle(v: VirtualSurround) { repeat(30_000) { v.process(0f, 0f, out) } }

    @Test fun off_isBypass() {
        val v = VirtualSurround(44_100)
        assertTrue(v.isBypass)
    }

    @Test fun leaving_andReturningToOff_becomesBypassAgain() {
        val v = VirtualSurround(44_100)
        v.setLevel(SurroundLevel.HIGH); settle(v)
        assertTrue(!v.isBypass)
        v.setLevel(SurroundLevel.OFF); settle(v)
        assertTrue(v.isBypass)
    }

    @Test fun monoSignal_keepsCenterAndIsNotWidened() {
        val v = VirtualSurround(44_100)
        v.setLevel(SurroundLevel.HIGH); settle(v)
        v.reset()
        var maxDiff = 0f
        for (i in 0 until 2_000) {
            val x = 0.4f * sin(i * 0.05f)
            v.process(x, x, out)
            maxDiff = maxOf(maxDiff, abs(out[0] - out[1]))
        }
        assertEquals(0f, maxDiff, 1e-6f) // kiri = kanan: tidak ada sisi untuk dilebarkan
    }

    @Test fun sideSignal_isWiderThanOff() {
        fun sideEnergy(level: SurroundLevel): Float {
            val v = VirtualSurround(44_100)
            v.setLevel(level); settle(v); v.reset()
            var e = 0f
            for (i in 0 until 4_000) {
                val x = 0.3f * sin(i * 0.07f)
                v.process(x, -x, out) // sisi murni
                e += abs(out[0] - out[1])
            }
            return e
        }
        assertTrue(sideEnergy(SurroundLevel.HIGH) > sideEnergy(SurroundLevel.LOW))
        assertTrue(sideEnergy(SurroundLevel.LOW) > 0f)
    }

    @Test fun outputNeverExceedsFullScale() {
        val v = VirtualSurround(44_100)
        v.setLevel(SurroundLevel.HIGH); settle(v); v.reset()
        for (i in 0 until 20_000) {
            val x = if ((i / 50) % 2 == 0) 1f else -1f
            v.process(x, -x, out)
            assertTrue(abs(out[0]) <= 1f && abs(out[1]) <= 1f)
        }
    }

    @Test fun levelParse() {
        assertEquals(SurroundLevel.OFF, SurroundLevel.fromStored(null))
        assertEquals(SurroundLevel.MEDIUM, SurroundLevel.fromStored("medium"))
        assertEquals(SurroundLevel.OFF, SurroundLevel.fromStored("???"))
    }
}
