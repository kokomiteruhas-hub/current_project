package com.localify.app.domain.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoDecoderChoiceTest {
    private data class Info(val name: String, val software: Boolean)

    private val hw = Info("c2.mtk.hevc.decoder", false)
    private val sw = Info("c2.android.hevc.decoder", true)
    private val isSw = { i: Info -> i.software }

    @Test fun automatic_keepsListUnchanged_forEveryMime() {
        val list = listOf(hw, sw)
        assertEquals(list, VideoDecoderChoice.pick("video/hevc", false, list, isSw))
        assertEquals(list, VideoDecoderChoice.pick("audio/mp4a-latm", false, list, isSw))
    }

    @Test fun software_keepsOnlySoftwareDecoders_forVideoMime() {
        assertEquals(listOf(sw), VideoDecoderChoice.pick("video/hevc", true, listOf(hw, sw), isSw))
    }

    @Test fun software_neverTouchesAudioMimes() {
        val list = listOf(hw, sw)
        assertEquals(list, VideoDecoderChoice.pick("audio/ac3", true, list, isSw))
    }

    @Test fun software_withoutSoftwareDecoder_yieldsEmpty_notHardware() {
        assertTrue(VideoDecoderChoice.pick("video/hevc", true, listOf(hw), isSw).isEmpty())
    }

    @Test fun hasSoftware_andMessages() {
        assertTrue(VideoDecoderChoice.hasSoftware(listOf(hw, sw), isSw))
        assertFalse(VideoDecoderChoice.hasSoftware(listOf(hw), isSw))
        assertFalse(VideoDecoderChoice.hasSoftware(emptyList(), isSw))
        assertTrue(VideoDecoderChoice.unavailableMessage("video/hevc").contains("video/hevc"))
        assertTrue(VideoDecoderChoice.unavailableMessage(null).contains("Otomatis"))
        assertTrue(VideoDecoderChoice.SOFTWARE_FAILED_MESSAGE.contains("Otomatis"))
    }
}
