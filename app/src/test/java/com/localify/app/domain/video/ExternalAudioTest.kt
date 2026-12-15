package com.localify.app.domain.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ExternalAudioTest {
    @Test fun roundTrip() {
        val a = ExternalAudio("content://docs/audio/1", "lagu.mp3")
        assertEquals(a, ExternalAudio.decode(a.encode()))
    }

    @Test fun nameWithNewlineIsFlattened_andStillDecodes() {
        val decoded = ExternalAudio.decode(ExternalAudio("content://x", "a\nb.flac").encode())
        assertEquals("content://x", decoded?.uri)
        assertEquals("a b.flac", decoded?.name)
    }

    @Test fun emptyOrBlankIsNull() {
        assertNull(ExternalAudio.decode(null))
        assertNull(ExternalAudio.decode(""))
        assertNull(ExternalAudio.decode("   "))
        assertNull(ExternalAudio.decode("\nnama"))
    }

    @Test fun missingNameGetsDefaultLabel() = assertEquals("Audio eksternal", ExternalAudio.decode("content://x")?.name)
}
