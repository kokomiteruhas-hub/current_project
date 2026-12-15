package com.localify.app

import com.localify.app.domain.model.RepeatMode
import com.localify.app.domain.model.Track
import com.localify.app.domain.usecase.MAX_QUEUE_SIZE
import com.localify.app.domain.usecase.buildPlaybackQueue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackQueueTest {
    private fun track(i: Int, missing: Boolean = false) = Track("id$i", "T$i", null, null, "content://$i", 1000L, missing)

    @Test fun emptyOrInvalidIndex_returnsNull() {
        assertNull(buildPlaybackQueue(emptyList(), 0))
        assertNull(buildPlaybackQueue(listOf(track(0)), 5))
    }

    @Test fun clickedMissingTrack_returnsNull() {
        assertNull(buildPlaybackQueue(listOf(track(0, missing = true), track(1)), 0))
    }

    @Test fun missingTracksAreFiltered_andStartIdPreserved() {
        val q = buildPlaybackQueue(listOf(track(0, true), track(1), track(2, true), track(3)), 3)
        assertNotNull(q)
        assertEquals(listOf("id1", "id3"), q!!.tracks.map { it.id })
        assertEquals("id3", q.tracks[q.startIndex].id)
    }

    @Test fun largeList_isWindowedAroundStart() {
        val tracks = (0 until 1000).map { track(it) }
        val q = buildPlaybackQueue(tracks, 500)!!
        assertEquals(MAX_QUEUE_SIZE, q.tracks.size)
        assertEquals("id500", q.tracks[q.startIndex].id)
        val last = buildPlaybackQueue(tracks, 999)!!
        assertEquals("id999", last.tracks[last.startIndex].id)
        assertTrue(last.tracks.size <= MAX_QUEUE_SIZE)
    }

    @Test fun repeatModeCycles() {
        assertEquals(RepeatMode.ALL, RepeatMode.OFF.next())
        assertEquals(RepeatMode.ONE, RepeatMode.ALL.next())
        assertEquals(RepeatMode.OFF, RepeatMode.ONE.next())
    }
}
