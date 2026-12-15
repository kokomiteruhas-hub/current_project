package com.localify.app.domain.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VideoDisplayDimensionsTest {
    @Test fun anamorphic_1280x720_par81over256_is_405x720() = assertEquals(405 to 720, VideoDisplayDimensions.of(1280, 720, 81, 256, 0))
    @Test fun anamorphic_1080x720_par3over8_is_405x720() = assertEquals(405 to 720, VideoDisplayDimensions.of(1080, 720, 3, 8, 0))
    @Test fun normalPar1_unchanged() = assertEquals(1920 to 1080, VideoDisplayDimensions.of(1920, 1080, 1, 1, 0))
    @Test fun missingOrInvalidPar_fallsBackTo1() {
        assertEquals(1280 to 720, VideoDisplayDimensions.of(1280, 720, null, null, 0))
        assertEquals(1280 to 720, VideoDisplayDimensions.of(1280, 720, 0, 5, 0))
        assertEquals(1280 to 720, VideoDisplayDimensions.of(1280, 720, -3, 4, 0))
        assertEquals(1280 to 720, VideoDisplayDimensions.of(1280, 720, 1, 1000, 0))
        assertEquals(1280 to 720, VideoDisplayDimensions.of(1280, 720, 100000, 1, 0))
    }
    @Test fun rotation90And270SwapSides() {
        assertEquals(720 to 1280, VideoDisplayDimensions.of(1280, 720, 1, 1, 90))
        assertEquals(720 to 405, VideoDisplayDimensions.of(405, 720, 1, 1, 270))
        assertEquals(720 to 405, VideoDisplayDimensions.of(1280, 720, 81, 256, 90))
    }
    @Test fun rotation180KeepsSides() = assertEquals(1280 to 720, VideoDisplayDimensions.of(1280, 720, 1, 1, 180))
    @Test fun invalidStoredSize_isNull() {
        assertNull(VideoDisplayDimensions.of(0, 720, 1, 1, 0))
        assertNull(VideoDisplayDimensions.of(1280, -1, 1, 1, 0))
    }
    @Test fun resultIsAtLeast1() = assertEquals(1 to 1, VideoDisplayDimensions.of(1, 1, 1, 10, 0))
    @Test fun parAndRotationCombos() {
        assertEquals(720 to 405, VideoDisplayDimensions.of(1280, 720, 81, 256, 270))
        assertEquals(405 to 720, VideoDisplayDimensions.of(1280, 720, 81, 256, 180))
        assertEquals(1080 to 1920, VideoDisplayDimensions.of(1920, 1080, 1, 1, 270))
        assertEquals(720 to 405, VideoDisplayDimensions.of(1080, 720, 3, 8, 90))
    }
}
