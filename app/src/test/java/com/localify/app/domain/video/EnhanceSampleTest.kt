package com.localify.app.domain.video

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EnhanceSampleTest {
    private fun gray(v: Int) = (0xFF shl 24) or (v shl 16) or (v shl 8) or v
    private fun lumOf(px: Int) = (((px shr 16) and 255) + ((px shr 8) and 255) + (px and 255)) / 3

    @Test fun neutralMaskReturnsSameImage() {
        val src = IntArray(16) { gray(it * 10) }
        assertArrayEquals(src, EnhanceSample.apply(src, 4, 4, EnhanceParams()))
    }

    @Test fun sharpenIncreasesContrastAcrossEdge() {
        val w = 8; val h = 3
        val src = IntArray(w * h) { gray(if ((it % w) < 4) 100 else 160) }
        val out = EnhanceSample.apply(src, w, h, EnhanceParams(sharpen = 1f, mask = EnhanceParams.SHARPEN))
        val row = h / 2 * w
        assertTrue(lumOf(out[row + 3]) < 100)  // sisi gelap makin gelap
        assertTrue(lumOf(out[row + 4]) > 160)  // sisi terang makin terang
    }

    @Test fun denoiseReducesSpeckle() {
        val w = 5; val h = 5
        val src = IntArray(w * h) { gray(100) }.also { it[12] = gray(120) }
        val out = EnhanceSample.apply(src, w, h, EnhanceParams(denoise = 1f, mask = EnhanceParams.DENOISE))
        assertTrue(lumOf(out[12]) < 120)
    }

    @Test fun gammaAboveOneBrightensMidtones() {
        val src = IntArray(4) { gray(128) }
        val out = EnhanceSample.apply(src, 2, 2, EnhanceParams(gamma = 1.5f, mask = EnhanceParams.BRIGHT_GAMMA))
        assertTrue(lumOf(out[0]) > 128)
    }

    @Test fun brightnessKeepsBlackAndWhite() {
        val src = intArrayOf(gray(0), gray(255), gray(0), gray(255))
        val out = EnhanceSample.apply(src, 2, 2, EnhanceParams(brightness = 0.5f, gamma = 1f, mask = EnhanceParams.BRIGHT_GAMMA))
        assertTrue(lumOf(out[0]) == 0 && lumOf(out[1]) == 255)
    }

    @Test fun vibranceIncreasesSaturationOfMutedColor() {
        val muted = (0xFF shl 24) or (120 shl 16) or (110 shl 8) or 140 // ungu pudar
        val out = EnhanceSample.apply(IntArray(4) { muted }, 2, 2, EnhanceParams(color = 1f, mask = EnhanceParams.COLOR))
        fun spread(px: Int) = maxOf((px shr 16) and 255, (px shr 8) and 255, px and 255) - minOf((px shr 16) and 255, (px shr 8) and 255, px and 255)
        assertTrue(spread(out[0]) > spread(muted))
    }

    @Test fun contrastExpandsMidtoneSpread() {
        val src = intArrayOf(gray(100), gray(160), gray(100), gray(160))
        val out = EnhanceSample.apply(src, 2, 2, EnhanceParams(contrast = 1f, mask = EnhanceParams.CONTRAST))
        assertTrue(lumOf(out[1]) - lumOf(out[0]) > 60)
    }
}
