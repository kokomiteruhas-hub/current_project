package com.localify.app.domain.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoInfoFormatTest {
    @Test fun bitrate() {
        assertEquals("1,50 Mbps", VideoInfoFormat.bitrate(1_500_000))
        assertEquals("128 kbps", VideoInfoFormat.bitrate(128_000))
        assertEquals("tidak tersedia", VideoInfoFormat.bitrate(0))
    }

    @Test fun fileSize_humanAndExactBytes() {
        assertEquals("440,7 KB (451.316 byte)", VideoInfoFormat.fileSize(451_316))
        assertTrue(VideoInfoFormat.fileSize(14_532_115).startsWith("13,9 MB"))
        assertEquals("tidak diketahui", VideoInfoFormat.fileSize(0))
    }

    @Test fun duration() {
        assertTrue(VideoInfoFormat.duration(3_243).startsWith("0:03"))
        assertTrue(VideoInfoFormat.duration(3_723_000).startsWith("1:02:03"))
        assertEquals("tidak diketahui", VideoInfoFormat.duration(0))
    }

    @Test fun aspectRatio_namesCommonOnes() {
        assertEquals("16:9 (1,78)", VideoInfoFormat.aspectRatio(1280f, 720f))
        assertEquals("9:16 (0,56)", VideoInfoFormat.aspectRatio(720f, 1280f))
        assertEquals("4:3 (1,33)", VideoInfoFormat.aspectRatio(640f, 480f))
    }

    @Test fun aspectRatio_unusualIsDecimalOnly() {
        // 1080x2460 = 0,439: bukan rasio umum.
        assertEquals("(0,44)", VideoInfoFormat.aspectRatio(1080f, 2460f))
        assertEquals("tidak diketahui", VideoInfoFormat.aspectRatio(0f, 10f))
    }

    @Test fun frameRate() {
        assertEquals("30 fps", VideoInfoFormat.frameRate(30f))
        assertEquals("29,97 fps", VideoInfoFormat.frameRate(29.97f))
        assertEquals("≈ 24 fps", VideoInfoFormat.frameRate(24f, approximate = true))
        assertEquals("tidak tersedia", VideoInfoFormat.frameRate(0f))
    }

    @Test fun channelsAndSampleRate() {
        assertEquals("mono", VideoInfoFormat.channels(1))
        assertEquals("stereo", VideoInfoFormat.channels(2))
        assertEquals("5.1 (6 kanal)", VideoInfoFormat.channels(6))
        assertEquals("48 kHz", VideoInfoFormat.sampleRate(48000))
        assertEquals("44,1 kHz", VideoInfoFormat.sampleRate(44100))
    }

    @Test fun profileLevel_avc() {
        assertEquals("High, level 4.1", VideoInfoFormat.profileLevel("video/avc", 8, 4096))
        assertEquals("Constrained Baseline, level 3", VideoInfoFormat.profileLevel("video/avc", 65536, 256))
    }

    @Test fun profileLevel_hevcAndUnknown() {
        assertEquals("Main 10, level 5.1", VideoInfoFormat.profileLevel("video/hevc", 2, 65536))
        assertEquals("profil 99, level (kode 5)", VideoInfoFormat.profileLevel("video/mp4v-es", 99, 5))
        assertEquals("", VideoInfoFormat.profileLevel("video/avc", 0, 0))
    }

    @Test fun color() {
        assertEquals("BT.709", VideoInfoFormat.colorStandard(1))
        assertEquals("", VideoInfoFormat.colorStandard(0))
        assertEquals("PQ / HDR10 (ST 2084)", VideoInfoFormat.colorTransfer(6))
        assertEquals("Terbatas (limited)", VideoInfoFormat.colorRange(2))
    }

    @Test fun hdrDetection() {
        assertTrue(VideoInfoFormat.isHdr("video/hevc", 6))
        assertTrue(VideoInfoFormat.isHdr("video/hevc", 7))
        assertTrue(VideoInfoFormat.isHdr("video/dolby-vision", 0))
        assertFalse(VideoInfoFormat.isHdr("video/avc", 3))
    }

    @Test fun plainText() {
        val text = listOf(InfoSection("Berkas", listOf(InfoRow("Nama", "a.mp4"), InfoRow("Ukuran", "1 KB")))).toPlainText()
        assertEquals("Berkas\nNama: a.mp4\nUkuran: 1 KB", text)
    }
}
