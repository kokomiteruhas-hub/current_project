package com.localify.app.domain.video

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThumbnailQualityTest {
    @Test fun allBlackIsBlank() = assertTrue(ThumbnailQuality.isBlank(IntArray(100) { 0 }))
    @Test fun emptyIsBlank() = assertTrue(ThumbnailQuality.isBlank(IntArray(0)))
    @Test fun brightImageIsNotBlank() = assertFalse(ThumbnailQuality.isBlank(IntArray(100) { 150 }))
    @Test fun mostlyBlackWithSmallSubjectIsBlank() = assertTrue(ThumbnailQuality.isBlank(IntArray(100) { if (it < 5) 200 else 5 }))
    @Test fun darkSceneWithRealContentIsNotBlank() = assertFalse(ThumbnailQuality.isBlank(IntArray(100) { if (it < 40) 120 else 10 }))
}
