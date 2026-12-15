package com.localify.app.domain.video

import org.junit.Assert.assertEquals
import org.junit.Test

class VideoSeekSettingsTest {
    @Test fun defaults() = assertEquals(VideoSeekSettings(false, 10), VideoSeekSettings.fromStored(null, null))

    @Test fun parsesAndRejectsBadValues() {
        val s = VideoSeekSettings.fromStored("1", "30")
        assertEquals(true, s.exact); assertEquals(30_000L, s.skipMs)
        assertEquals(10, VideoSeekSettings.fromStored("x", "7").skipSeconds)
    }
}
