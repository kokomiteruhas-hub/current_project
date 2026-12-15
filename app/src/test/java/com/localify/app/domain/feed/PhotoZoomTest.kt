package com.localify.app.domain.feed

import androidx.compose.ui.geometry.Offset
import com.localify.app.data.feed.PhotoInfo
import com.localify.app.data.feed.PhotoInfoReader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoZoomTest {
    @Test fun scaleIsBounded() {
        assertEquals(1f, PhotoZoom.clampScale(0.3f), 0f)
        assertEquals(PhotoZoom.MAX_SCALE, PhotoZoom.clampScale(40f), 0f)
    }

    @Test fun doubleTap_togglesBetweenOneAndZoomed() {
        assertEquals(PhotoZoom.DOUBLE_TAP_SCALE, PhotoZoom.doubleTapScale(1f), 0f)
        assertEquals(1f, PhotoZoom.doubleTapScale(2.5f), 0f)
    }

    @Test fun offset_isZeroAtOneX_andClampedWhenZoomed() {
        assertEquals(Offset.Zero, PhotoZoom.clampOffset(Offset(500f, 500f), 1f, 1000f, 2000f))
        assertEquals(Offset(500f, -1000f), PhotoZoom.clampOffset(Offset(900f, -5000f), 2f, 1000f, 2000f))
    }

    @Test fun infoRows_onlyContainAvailableFields() {
        val none = PhotoInfo(null, null, null, null, null, null, null, null, null, null, null, null, null, null)
        assertTrue(PhotoInfoReader.rows(none, { "$it B" }, { "d" }).isEmpty())
        val some = PhotoInfo("a.jpg", "image/jpeg", 2048, 4000, 3000, "DCIM/Camera/", null, 1_000L, null, "Pixel", null, null, null, null)
        val rows = PhotoInfoReader.rows(some, { "$it B" }, { "tgl" }).toMap()
        assertEquals("4000 × 3000 px", rows["Resolusi"]); assertEquals("JPEG", rows["Format"]); assertEquals("/DCIM/Camera", rows["Folder"])
        assertEquals("tgl", rows["Tanggal diubah"]); assertEquals("Pixel", rows["Kamera"])
        assertTrue("ISO" !in rows)
    }
}
