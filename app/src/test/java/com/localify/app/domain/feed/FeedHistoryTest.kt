package com.localify.app.domain.feed

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedHistoryTest {
    @Test fun firstMediaFromOutside_previousDisabled() {
        val h = FeedHistory()
        assertFalse(h.canPrevious("a"))
        h.push("a")
        assertFalse(h.canPrevious("a")) // satu entri: tidak ada media sebelumnya
    }

    @Test fun nextThenPrevious_returnsToPreviousWithPosition() {
        val h = FeedHistory()
        h.push("a"); h.savePosition("a", 42_000); h.push("b")
        assertTrue(h.canPrevious("b"))
        val prev = h.previousCandidate()!!
        assertEquals("a", prev.mediaId); assertEquals(42_000L, prev.positionMs)
        h.commitBack()
        assertEquals(listOf("a"), h.snapshot().map { it.mediaId })
    }

    @Test fun mediaFromElsewhere_breaksHistory() {
        val h = FeedHistory()
        h.push("a"); h.push("b")
        h.syncWith("b"); assertTrue(h.canPrevious("b"))
        h.syncWith("home-song")
        assertEquals(0, h.size)
        assertFalse(h.canPrevious("home-song"))
    }

    @Test fun unavailablePrevious_isDroppedAndOlderUsed() {
        val h = FeedHistory()
        h.push("a"); h.push("b"); h.push("c")
        h.dropPrevious() // b hilang
        assertEquals("a", h.previousCandidate()!!.mediaId)
        assertEquals(listOf("a", "c"), h.snapshot().map { it.mediaId })
    }

    @Test fun duplicateConsecutivePush_ignored_andCapped() {
        val h = FeedHistory(maxSize = 3)
        h.push("a"); h.push("a"); assertEquals(1, h.size)
        h.push("b"); h.push("c"); h.push("d")
        assertEquals(listOf("b", "c", "d"), h.snapshot().map { it.mediaId })
    }

    @Test fun pickNext_prefersTopNotCurrentNotInHistory() {
        assertEquals("x", FeedHistory.pickNext(listOf("cur", "x", "y"), "cur", emptyList()))
        assertEquals("y", FeedHistory.pickNext(listOf("x", "y"), "cur", listOf("x")))
        assertEquals("x", FeedHistory.pickNext(listOf("x", "y"), "cur", listOf("x", "y"))) // semua pernah: tetap ada alternatif
        assertNull(FeedHistory.pickNext(listOf("cur"), "cur", emptyList()))
    }
}

class FramePreviewFpsTest {
    @Test fun frameCount_scalesWithFpsAndIsBounded() {
        assertEquals(5, FramePreview.frameCount(5, 1))
        assertEquals(10, FramePreview.frameCount(5, 2))
        assertEquals(20, FramePreview.frameCount(5, 4))
        assertEquals(40, FramePreview.frameCount(10, 4))
        assertEquals(FramePreview.MAX_FRAMES, FramePreview.frameCount(10, 15))
        assertEquals(FramePreview.MIN_FRAMES, FramePreview.frameCount(3, 1))
    }

    @Test fun invalidFps_fallsBackToDefault() = assertEquals(FramePreview.DEFAULT_FPS, FramePreview.clampFps(7))

    @Test fun timestamps_stayInsideVideo_andMatchCount() {
        val ts = FramePreview.timestampsMs(600_000L, kotlin.random.Random(1), 20)
        assertEquals(20, ts.size)
        assertTrue(ts.all { it in 0..599_500 })
        assertEquals(ts.sorted(), ts)
    }

    @Test fun fpsSetting_parsedAndStoredValueClamped() {
        assertEquals(2, com.localify.app.domain.feed.MediaFeedSettings.fromStored(null, null, null, null, null, null, null, null, null, null, null, "2").previewFps)
        assertEquals(1, com.localify.app.domain.feed.MediaFeedSettings.fromStored(null, null, null, null, null, null, null, null, null, null, null, "99").previewFps)
    }
}
