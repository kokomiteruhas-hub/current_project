package com.localify.app.domain.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoPlayabilityTest {
    private val all: (String) -> Boolean = { true }
    private val none: (String) -> Boolean = { false }

    @Test fun supportedTracks_arePlayable_noReason() {
        val r = VideoPlayability.evaluate(listOf("video/avc"), listOf("audio/mp4a-latm"), all, all)
        assertTrue(r.playable)
        assertNull(r.reason)
    }

    @Test fun noVideoTrack_isNotPlayable() {
        val r = VideoPlayability.evaluate(emptyList(), listOf("audio/mp4a-latm"), all, all)
        assertFalse(r.playable)
    }

    @Test fun unsupportedVideoCodec_isNotPlayable_namedInReason() {
        val r = VideoPlayability.evaluate(listOf("video/av01"), listOf("audio/opus"), none, all)
        assertFalse(r.playable)
        assertTrue(r.reason!!.contains("AV1"))
    }

    @Test fun oneDecodableVideoTrack_isEnough() {
        val r = VideoPlayability.evaluate(listOf("video/av01", "video/avc"), emptyList(), { it == "video/avc" }, none)
        assertTrue(r.playable)
        assertNull(r.reason)
    }

    @Test fun unsupportedAudio_isPlayableWithWarning() {
        val r = VideoPlayability.evaluate(listOf("video/avc"), listOf("audio/vnd.dts"), all, none)
        assertTrue(r.playable)
        assertTrue(r.reason!!.contains("DTS"))
    }

    @Test fun noAudioTrack_isFine() {
        assertTrue(VideoPlayability.evaluate(listOf("video/avc"), emptyList(), all, none).playable)
    }

    @Test fun codecNames() {
        assertEquals("H.265 (HEVC)", VideoPlayability.codecName("video/hevc"))
        assertEquals("xyz", VideoPlayability.codecName("audio/xyz"))
    }
}
