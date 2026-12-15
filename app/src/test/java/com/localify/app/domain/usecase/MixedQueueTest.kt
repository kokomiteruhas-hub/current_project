package com.localify.app.domain.usecase

import com.localify.app.domain.model.QueueEntry
import com.localify.app.domain.model.Track
import com.localify.app.domain.model.VideoPlayItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MixedQueueTest {
    private fun song(id: String, missing: Boolean = false) =
        QueueEntry.Song(Track(id, id, null, null, "u", 1000, missing))
    private fun video(id: String, playable: Boolean = true) = QueueEntry.Video(VideoPlayItem(id, id, "u"), playable)

    @Test fun keepsOrderAcrossSongsAndVideos() {
        val list = listOf(song("a"), video("v1"), song("b"), video("v2"))
        val q = buildMixedQueue(list, 2)!!
        assertEquals(list, q.entries)
        assertEquals(2, q.startIndex)
    }

    @Test fun dropsMissingSongsAndUnplayableVideosAndRemapsStart() {
        val list = listOf(song("a", missing = true), video("v1", playable = false), song("b"), video("v2"))
        val q = buildMixedQueue(list, 3)!!
        assertEquals(2, q.entries.size)
        assertEquals(1, q.startIndex)
    }

    @Test fun tappedEntryNotPlayableGivesNull() {
        assertNull(buildMixedQueue(listOf(song("a"), video("v", playable = false)), 1))
        assertNull(buildMixedQueue(emptyList(), 0))
    }

    @Test fun windowIsLimited() {
        val list = (1..500).map { if (it % 5 == 0) video("v$it") else song("s$it") }
        val q = buildMixedQueue(list, 249, maxSize = 100)!!
        assertEquals(100, q.entries.size)
        assertEquals(list[249], q.entries[q.startIndex])
    }
}
