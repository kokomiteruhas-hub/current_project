package com.localify.app.domain.tags

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverPolicyTest {
    @Test fun smallOptimalImage_isPassThrough_noRecompress() {
        assertTrue(CoverPolicy.isPassThrough("image/jpeg", 600, 600, 200_000))
        assertTrue(CoverPolicy.isPassThrough("image/png", 1200, 1200, 1_000_000))
    }

    @Test fun tooBigOrOtherFormat_isProcessed() {
        assertFalse(CoverPolicy.isPassThrough("image/jpeg", 3000, 3000, 400_000))      // resolusi berlebih
        assertFalse(CoverPolicy.isPassThrough("image/jpeg", 800, 800, 2_500_000))      // ukuran berlebih
        assertFalse(CoverPolicy.isPassThrough("image/webp", 500, 500, 10_000))         // format tidak didukung tag
        assertFalse(CoverPolicy.isPassThrough(null, 500, 500, 10_000))
        assertFalse(CoverPolicy.isPassThrough("image/jpeg", 0, 0, 10))
    }

    @Test fun scaled_keepsAspectRatio_neverUpscales() {
        assertEquals(1200 to 600, CoverPolicy.scaled(4000, 2000, 1200))
        assertEquals(600 to 1200, CoverPolicy.scaled(2000, 4000, 1200))
        assertEquals(500 to 300, CoverPolicy.scaled(500, 300, 1200))
        assertEquals(1200 to 1, CoverPolicy.scaled(100_000, 5, 1200).let { it.first to minOf(it.second, 1) })
    }

    @Test fun smallerEdge_shrinksUntilMinimum() {
        assertEquals(960, CoverPolicy.smallerEdge(1200))
        assertEquals(CoverPolicy.MIN_EDGE, CoverPolicy.smallerEdge(350))
        assertNull(CoverPolicy.smallerEdge(CoverPolicy.MIN_EDGE))
    }
}
