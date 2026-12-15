package com.localify.app

import com.localify.app.data.scanner.isSupportedAudio
import com.localify.app.data.scanner.parseTrackNumber
import com.localify.app.data.scanner.parseYear
import com.localify.app.data.scanner.stableSongId
import com.localify.app.data.scanner.titleFromFileName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScanUtilsTest {
    @Test fun supportedExtensions() {
        listOf("a.mp3", "b.FLAC", "c.wav", "d.m4a", "e.aac", "f.ogg").forEach { assertTrue(it, isSupportedAudio(it, null)) }
    }

    @Test fun unsupportedFiles() {
        assertFalse(isSupportedAudio("cover.jpg", "image/jpeg"))
        assertFalse(isSupportedAudio("list.m3u", "audio/x-mpegurl"))
        assertFalse(isSupportedAudio("notes.txt", null))
    }

    @Test fun mimeFallback() = assertTrue(isSupportedAudio("track", "audio/mpeg"))

    @Test fun trackNumberAndYear() {
        assertEquals(3, parseTrackNumber("3/12"))
        assertNull(parseTrackNumber("abc"))
        assertNull(parseTrackNumber("0"))
        assertEquals(2019, parseYear("2019-05-01"))
        assertNull(parseYear(null))
    }

    @Test fun titleFromFileName() {
        assertEquals("Lagu Satu", titleFromFileName("Lagu Satu.mp3"))
        assertEquals("tanpa_ekstensi", titleFromFileName("tanpa_ekstensi"))
    }

    @Test fun stableIdIsDeterministic() {
        assertEquals(stableSongId("content://a"), stableSongId("content://a"))
        assertNotEquals(stableSongId("content://a"), stableSongId("content://b"))
    }
}
