package com.localify.app.domain.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoPlaybackRulesTest {
    @Test fun mediaIds_roundTrip() {
        val id = VideoMediaIds.mediaIdOf("abc")
        assertEquals("video:abc", id)
        assertTrue(VideoMediaIds.isVideo(id))
        assertEquals("abc", VideoMediaIds.videoIdOf(id))
    }

    @Test fun songIdsAreNotVideo() {
        assertFalse(VideoMediaIds.isVideo("0a1b2c"))
        assertFalse(VideoMediaIds.isVideo(null))
        assertFalse(VideoMediaIds.isVideo(""))
    }

    @Test fun queueWithAnyVideo_isNotPersistedAsMusicQueue() {
        assertTrue(VideoMediaIds.isPersistableMusicQueue(listOf("a", "b")))
        assertTrue(VideoMediaIds.isPersistableMusicQueue(emptyList()))
        assertFalse(VideoMediaIds.isPersistableMusicQueue(listOf("a", "video:x")))
        assertFalse(VideoMediaIds.isPersistableMusicQueue(listOf("video:x")))
    }

    @Test fun resume_skipsVeryEarlyAndAlmostFinished() {
        assertEquals(0L, VideoResume.startPosition(3_000, 600_000))
        assertEquals(0L, VideoResume.startPosition(595_000, 600_000))
        assertEquals(120_000L, VideoResume.startPosition(120_000, 600_000))
    }

    @Test fun resume_unknownDuration_resumesIfPastMinimum() {
        assertEquals(30_000L, VideoResume.startPosition(30_000, 0))
        assertEquals(0L, VideoResume.startPosition(1_000, 0))
    }

    @Test fun positionToSave_clampsAndResets() {
        assertEquals(0L, VideoResume.positionToSave(-5, 100_000))
        assertEquals(0L, VideoResume.positionToSave(99_000, 100_000))
        assertEquals(50_000L, VideoResume.positionToSave(50_000, 100_000))
    }

    @Test fun persistableMusicPart_dropsVideosAndMapsIndex() {
        val ids = listOf("a", "video:1", "b", "video:2", "c")
        assertEquals(listOf("a", "b", "c") to 2, VideoMediaIds.persistableMusicPart(ids, 4))
        assertEquals(listOf("a", "b", "c") to 1, VideoMediaIds.persistableMusicPart(ids, 2))
        // di atas video: pakai lagu terakhir sebelumnya
        assertEquals(listOf("a", "b", "c") to 0, VideoMediaIds.persistableMusicPart(ids, 1))
        assertEquals(listOf("a", "b", "c") to 1, VideoMediaIds.persistableMusicPart(ids, 3))
    }

    @Test fun persistableMusicPart_pureVideoQueueIsNotSaved() {
        assertEquals(null, VideoMediaIds.persistableMusicPart(listOf("video:1", "video:2"), 0))
        assertEquals(null, VideoMediaIds.persistableMusicPart(emptyList(), 0))
    }
}
