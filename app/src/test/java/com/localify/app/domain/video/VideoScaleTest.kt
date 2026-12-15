package com.localify.app.domain.video

import org.junit.Assert.assertEquals
import org.junit.Test

class VideoScaleTest {
    private val eps = 0.01f

    private fun assertRect(r: VideoRect, x: Float, y: Float, w: Float, h: Float) {
        assertEquals(x, r.offsetX, eps); assertEquals(y, r.offsetY, eps)
        assertEquals(w, r.width, eps); assertEquals(h, r.height, eps)
    }

    @Test fun fit_wideVideoInSquare_hasBarsTopAndBottom() {
        // Kotak sampul 400x400, video 16:9 1920x1080.
        assertRect(VideoScale.layout(400f, 400f, 1920f, 1080f, VideoScaleMode.FIT), 0f, 87.5f, 400f, 225f)
    }

    @Test fun fit_tallVideoInSquare_hasBarsLeftAndRight() {
        assertRect(VideoScale.layout(400f, 400f, 1080f, 1920f, VideoScaleMode.FIT), 87.5f, 0f, 225f, 400f)
    }

    @Test fun fit_inLandscapeScreen() {
        assertRect(VideoScale.layout(2000f, 1000f, 1920f, 1080f, VideoScaleMode.FIT), 111.11f, 0f, 1777.78f, 1000f)
    }

    @Test fun stretch_fillsContainer() {
        assertRect(VideoScale.layout(300f, 500f, 1920f, 1080f, VideoScaleMode.STRETCH), 0f, 0f, 300f, 500f)
    }

    @Test fun crop_fillsContainerAndOverflowsLongSide() {
        val r = VideoScale.layout(400f, 400f, 1920f, 1080f, VideoScaleMode.CROP)
        assertRect(r, -155.56f, 0f, 711.11f, 400f)
    }

    @Test fun original_isNativePixelSizeCentered() {
        assertRect(VideoScale.layout(400f, 400f, 640f, 360f, VideoScaleMode.ORIGINAL), -120f, 20f, 640f, 360f)
    }

    @Test fun custom_aspectOverride_changesShape() {
        // Video 16:9 dipaksa 4:3 di wadah 400x400: lebar 400, tinggi 300.
        assertRect(VideoScale.layout(400f, 400f, 1920f, 1080f, VideoScaleMode.CUSTOM, aspectOverride = 4f / 3f), 0f, 50f, 400f, 300f)
    }

    @Test fun custom_withoutOverride_behavesLikeFit() {
        assertRect(VideoScale.layout(400f, 400f, 1920f, 1080f, VideoScaleMode.CUSTOM), 0f, 87.5f, 400f, 225f)
    }

    @Test fun zoom_scalesAroundCenter() {
        assertRect(VideoScale.layout(400f, 400f, 1920f, 1080f, VideoScaleMode.FIT, zoom = 2f), -200f, -25f, 800f, 450f)
    }

    @Test fun pan_isClampedToAvoidGaps() {
        // Setelah zoom 2x lebar 800: geser maksimal 200 ke tiap sisi.
        val r = VideoScale.layout(400f, 400f, 1920f, 1080f, VideoScaleMode.FIT, zoom = 2f, panX = 999f, panY = 999f)
        assertEquals(0f, r.offsetX, eps)
        assertEquals(0f, r.offsetY, eps)
    }

    @Test fun noPanWhenVideoSmallerThanContainer() {
        val r = VideoScale.layout(400f, 400f, 1920f, 1080f, VideoScaleMode.FIT, panX = 50f, panY = 50f)
        assertRect(r, 0f, 87.5f, 400f, 225f)
    }

    @Test fun zoomIsClamped() {
        assertEquals(500, VideoScale.zoomPercent(99f))
        assertEquals(25, VideoScale.zoomPercent(0.1f))
        assertEquals(150, VideoScale.zoomPercent(1.5f))
    }

    @Test fun invalidSizes_fallBackToContainer() {
        assertRect(VideoScale.layout(400f, 300f, 0f, 0f, VideoScaleMode.FIT), 0f, 0f, 400f, 300f)
        assertRect(VideoScale.layout(0f, 0f, 100f, 100f, VideoScaleMode.FIT), 0f, 0f, 0f, 0f)
    }

    @Test fun displaySize_appliesPixelRatioAndRotation() {
        assertEquals(1440f, VideoScale.displaySize(1080, 1080, 1.3333f, 0).first, 0.5f)
        assertEquals(1080f to 1920f, VideoScale.displaySize(1920, 1080, 1f, 90))
        assertEquals(1920f to 1080f, VideoScale.displaySize(1920, 1080, 0f, 0))
    }

    @Test fun next_cyclesThroughAllModesAndWraps() {
        assertEquals(VideoScaleMode.STRETCH, VideoScaleMode.FIT.next())
        assertEquals(VideoScaleMode.CROP, VideoScaleMode.STRETCH.next())
        assertEquals(VideoScaleMode.ORIGINAL, VideoScaleMode.CROP.next())
        assertEquals(VideoScaleMode.CUSTOM, VideoScaleMode.ORIGINAL.next())
        assertEquals(VideoScaleMode.FIT, VideoScaleMode.CUSTOM.next())
    }

    @Test fun storedValues() {
        assertEquals(VideoScaleMode.CROP, VideoScaleMode.fromStored("crop"))
        assertEquals(VideoScaleMode.FIT, VideoScaleMode.fromStored(null))
        assertEquals(VideoAspectPreset.R4_3, VideoAspectPreset.fromStored("1.3333"))
        assertEquals(VideoAspectPreset.ORIGINAL, VideoAspectPreset.fromStored("x"))
    }
}
