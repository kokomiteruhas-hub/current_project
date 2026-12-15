package com.localify.app.domain.video

import com.localify.app.data.scanner.isSupportedAudio
import com.localify.app.data.scanner.isSupportedVideo
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SupportedVideoTest {
    @Test fun knownContainers() {
        for (n in listOf("a.mp4", "A.MKV", "b.webm", "c.3gp", "d.mov", "e.avi", "f.flv", "g.m4v")) assertTrue(n, isSupportedVideo(n, null))
    }

    @Test fun videoMimeWithoutKnownExtension() {
        assertTrue(isSupportedVideo("clip.ts", "video/mp2t"))
    }

    @Test fun typescriptFileIsNotVideo() {
        assertFalse(isSupportedVideo("app.ts", "text/typescript"))
        assertFalse(isSupportedVideo("app.ts", null))
    }

    @Test fun audioAndTextAreNotVideo() {
        assertFalse(isSupportedVideo("a.mp3", "audio/mpeg"))
        assertFalse(isSupportedVideo("a.lrc", null))
    }

    @Test fun videoFilesAreNotAudio() {
        assertFalse(isSupportedAudio("a.mp4", "video/mp4"))
        assertFalse(isSupportedAudio("a.mkv", "video/x-matroska"))
    }
}
