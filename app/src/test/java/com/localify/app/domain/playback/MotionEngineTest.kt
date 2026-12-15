package com.localify.app.domain.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MotionEngineTest {
    private val n = 40
    private val dt = 1f / 30f

    private fun run(e: MusicalMotionEngine, x: FloatArray, frames: Int) { repeat(frames) { e.step(x, dt) } }

    @Test fun silence_staysAtZero() {
        val e = MusicalMotionEngine(n)
        run(e, FloatArray(n), 60)
        assertTrue(e.shaped.all { it == 0f })
        assertEquals(0f, e.impact, 0f)
    }

    @Test fun steadyTone_lightsItsBand_notFarBands() {
        val e = MusicalMotionEngine(n)
        val x = FloatArray(n) { 0.15f }; x[20] = 0.9f
        run(e, x, 90)
        assertTrue("nada sempit tetap menonjol walau dihaluskan: ${e.shaped[20]}", e.shaped[20] > 0.5f && e.shaped[20] > e.shaped[12] * 5f)
        assertTrue(e.shaped[2] < 0.1f && e.shaped[37] < 0.1f)
    }

    @Test fun quietMusic_isStillVisible() {
        val e = MusicalMotionEngine(n)
        val x = FloatArray(n) { 0.12f }; x[10] = 0.6f // pelan, tetapi di atas lantai hening
        run(e, x, 90)
        assertTrue(e.shaped[10] > 0.5f)
    }

    @Test fun attackIsFasterThanRelease() {
        val e = MusicalMotionEngine(n)
        val loud = FloatArray(n) { 0.1f }; loud[15] = 0.9f
        run(e, loud, 3)
        val afterAttack = e.shaped[15]
        run(e, loud, 60)
        val full = e.shaped[15]
        run(e, FloatArray(n) { 0.1f }, 3)
        val afterRelease = e.shaped[15]
        assertTrue("naik cukup cepat: $afterAttack vs $full", afterAttack > full * 0.45f)
        assertTrue("turun lebih lambat dari naik: $afterRelease", afterRelease > full * 0.3f && afterRelease < full)
    }

    @Test fun bassHit_raisesImpactOnce_andOnlyBoostsBassBars() {
        val e = MusicalMotionEngine(n, thumpThreshold = 0.09f)
        val calm = FloatArray(n) { 0.2f }
        run(e, calm, 60)
        val hit = FloatArray(n) { 0.2f }; for (b in 0 until 6) hit[b] = 0.85f
        e.step(hit, dt)
        assertEquals(1f, e.impact, 0f)
        e.step(hit, dt)
        assertTrue("tidak memicu ulang berturut-turut", e.impact < 1f)
        val noBoostMid = e.shaped[25]
        assertTrue(noBoostMid < 0.2f)
    }

    @Test fun peaksHoldThenFall() {
        val e = MusicalMotionEngine(n)
        val loud = FloatArray(n) { 0.1f }; loud[12] = 0.9f
        run(e, loud, 30)
        val top = e.peaks[12]
        run(e, FloatArray(n) { 0.1f }, 3) // masih di masa tahan
        assertEquals(top, e.peaks[12], 0.001f)
        run(e, FloatArray(n) { 0.1f }, 60)
        assertTrue(e.peaks[12] < top * 0.5f)
    }

    @Test fun variantsAreDifferentCharacters_andValuesStayInRange() {
        val x = FloatArray(n) { if (it % 5 == 0) 0.9f else 0.2f }
        val heights = BarsVariant.entries.map { v ->
            val e = MusicalMotionEngine(n, v)
            run(e, x, 5)
            assertTrue(e.shaped.all { it in 0f..1f && it.isFinite() })
            e.shaped[5]
        }
        assertTrue(heights.toSet().size > 1)
    }

    @Test fun variantParse() {
        assertEquals(BarsVariant.FLOWING, BarsVariant.fromStored(null))
        assertEquals(BarsVariant.ORGANIC, BarsVariant.fromStored("organic"))
    }
}
