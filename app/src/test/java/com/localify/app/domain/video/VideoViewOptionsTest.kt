package com.localify.app.domain.video

import com.localify.app.domain.repository.VideoItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoViewOptionsTest {
    private fun v(
        title: String, added: Long = 0, modified: Long = 0, dur: Long = 0, size: Long = 0, w: Int = 0, h: Int = 0, mime: String? = null
    ) = VideoItem(
        id = title, title = title, durationMs = dur, width = w, height = h, sizeBytes = size, dateAdded = added, folderId = null,
        volumeName = null, relativePath = null, isMissing = false, playable = true, unsupportedReason = null,
        lastModified = modified, mimeType = mime
    )

    @Test fun viewModeFromStored() {
        assertEquals(VideoViewMode.DETAILS, VideoViewMode.fromStored("details"))
        assertEquals(VideoViewMode.LARGE, VideoViewMode.fromStored(null))
        assertEquals(VideoViewMode.LARGE, VideoViewMode.fromStored("tidak ada"))
        assertTrue(VideoViewMode.SMALL.isGrid)
        assertFalse(VideoViewMode.LIST.isGrid)
        assertEquals(listOf(2, 3, 4), listOf(VideoViewMode.LARGE, VideoViewMode.MEDIUM, VideoViewMode.SMALL).map { it.columns })
    }

    @Test fun sortKeyFromStored() {
        assertEquals(VideoSortKey.RESOLUTION, VideoSortKey.fromStored("resolution"))
        assertEquals(VideoSortKey.NAME, VideoSortKey.fromStored("x"))
    }

    @Test fun formatLabels() {
        assertEquals("MP4", VideoFormat.label("video/mp4"))
        assertEquals("MKV", VideoFormat.label("video/x-matroska"))
        assertEquals("3GP", VideoFormat.label("video/3gpp"))
        assertEquals("WMV", VideoFormat.label("video/x-wmv"))
        assertEquals("", VideoFormat.label(null))
    }

    @Test fun sortByName_ascAndDesc_caseInsensitive() {
        val list = listOf(v("b"), v("A"), v("c"))
        assertEquals(listOf("A", "b", "c"), VideoSorter.sort(list, VideoSortKey.NAME, false).map { it.title })
        assertEquals(listOf("c", "b", "A"), VideoSorter.sort(list, VideoSortKey.NAME, true).map { it.title })
    }

    @Test fun sortByDates() {
        val list = listOf(v("a", added = 3, modified = 1), v("b", added = 1, modified = 3), v("c", added = 2, modified = 2))
        assertEquals(listOf("b", "c", "a"), VideoSorter.sort(list, VideoSortKey.ADDED, false).map { it.title })
        assertEquals(listOf("a", "c", "b"), VideoSorter.sort(list, VideoSortKey.ADDED, true).map { it.title })
        assertEquals(listOf("a", "c", "b"), VideoSorter.sort(list, VideoSortKey.MODIFIED, false).map { it.title })
    }

    @Test fun sortByDurationAndSize() {
        val list = listOf(v("a", dur = 30, size = 5), v("b", dur = 10, size = 9), v("c", dur = 20, size = 1))
        assertEquals(listOf("b", "c", "a"), VideoSorter.sort(list, VideoSortKey.DURATION, false).map { it.title })
        assertEquals(listOf("b", "a", "c"), VideoSorter.sort(list, VideoSortKey.SIZE, true).map { it.title })
    }

    @Test fun sortByResolution_heightThenWidth() {
        val list = listOf(v("a", w = 1920, h = 1080), v("b", w = 1280, h = 720), v("c", w = 1440, h = 1080))
        assertEquals(listOf("b", "c", "a"), VideoSorter.sort(list, VideoSortKey.RESOLUTION, false).map { it.title })
    }

    @Test fun sortByFormat_tiesBreakByName() {
        val list = listOf(v("z", mime = "video/mp4"), v("a", mime = "video/mp4"), v("m", mime = "video/x-matroska"))
        assertEquals(listOf("m", "a", "z"), VideoSorter.sort(list, VideoSortKey.FORMAT, false).map { it.title })
    }

    @Test fun tiesInOtherKeys_areStableByName() {
        val list = listOf(v("b", size = 1), v("a", size = 1))
        assertEquals(listOf("a", "b"), VideoSorter.sort(list, VideoSortKey.SIZE, false).map { it.title })
        assertEquals(listOf("a", "b"), VideoSorter.sort(list, VideoSortKey.SIZE, true).map { it.title })
    }
}
