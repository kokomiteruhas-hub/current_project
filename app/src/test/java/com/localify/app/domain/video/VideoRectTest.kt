package com.localify.app.domain.video

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoRectTest {
    @Test fun letterboxedVideo_blackBarsAreOutside() {
        // Wadah 400x800, video 16:9 dipasang pas: gambar 400x225 di tengah (offsetY 287.5).
        val r = VideoScale.layout(400f, 800f, 1600f, 900f, VideoScaleMode.FIT)
        assertTrue(r.isOutside(200f, 100f))
        assertTrue(r.isOutside(200f, 700f))
        assertFalse(r.isOutside(200f, 400f))
    }

    @Test fun fullBleedVideo_hasNoOutsideArea() {
        val r = VideoScale.layout(800f, 400f, 1600f, 800f, VideoScaleMode.FIT)
        assertFalse(r.isOutside(0f, 0f))
        assertFalse(r.isOutside(800f, 400f))
        assertFalse(r.isOutside(400f, 200f))
    }
}
