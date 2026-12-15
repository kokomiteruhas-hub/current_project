package com.localify.app.domain.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LastMediaTest {
    private fun v(id: String) = VideoMediaIds.mediaIdOf(id)

    @Test fun emptyOrInvalidIndex_returnsNull() {
        assertNull(LastMedia.of(emptyList(), 0))
        assertNull(LastMedia.of(listOf("a"), 3))
    }

    @Test fun musicCurrent_isAudio() {
        val s = LastMedia.of(listOf("a", v("1")), 0)!!
        assertEquals(LastMedia.KIND_AUDIO, s.kind)
    }

    @Test fun videoCurrent_keepsOnlyVideosAndIndex() {
        val s = LastMedia.of(listOf("a", v("1"), "b", v("2"), v("3")), 3)!!
        assertEquals(LastMedia.KIND_VIDEO, s.kind)
        assertEquals(listOf("1", "2", "3"), s.videoIds)
        assertEquals(1, s.videoIndex)
    }

    @Test fun hugeQueue_isWindowedAroundCurrent() {
        val ids = (0 until 2000).map { v("$it") }
        val s = LastMedia.of(ids, 1500)!!
        assertEquals(LastMedia.MAX_VIDEO_QUEUE, s.videoIds.size)
        assertEquals("1500", s.videoIds[s.videoIndex])
    }
}
