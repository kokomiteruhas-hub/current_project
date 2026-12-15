package com.localify.app.domain.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoGestureSettingsTest {
    @Test fun defaultsEqualOldBehavior() {
        val d = VideoGestureSettings()
        assertTrue(d.seek && d.brightness && d.volume && d.doubleTap && d.zoom && d.subtitle && d.exitTap)
        assertEquals(SeekSensitivity.NORMAL, d.seekSensitivity)
        // Tanpa panjang video diketahui dipakai batas bawah 120 dtk per lebar layar.
        assertEquals(60_000L, VideoGestureSettings.seekDeltaMs(540f, 1080f, SeekSensitivity.NORMAL))
    }

    @Test fun sensitivityScalesSeek() {
        assertEquals(30_000L, VideoGestureSettings.seekDeltaMs(540f, 1080f, SeekSensitivity.SLOW))
        assertEquals(120_000L, VideoGestureSettings.seekDeltaMs(540f, 1080f, SeekSensitivity.FAST))
        assertEquals(-60_000L, VideoGestureSettings.seekDeltaMs(-540f, 1080f, SeekSensitivity.NORMAL))
    }

    @Test fun storedValues_onlyZeroDisables() {
        assertEquals(VideoGestureSettings(), VideoGestureSettings.fromStored(null, null, null, null, null, null))
        val s = VideoGestureSettings.fromStored("0", "1", "0", "garbage", null, "2")
        assertEquals(false, s.seek); assertEquals(true, s.brightness); assertEquals(false, s.volume); assertEquals(true, s.doubleTap); assertEquals(true, s.zoom)
        assertEquals(SeekSensitivity.FAST, s.seekSensitivity)
        assertEquals(true, s.exitTap)
        assertEquals(false, VideoGestureSettings.fromStored(null, null, null, null, null, null, null, "0").exitTap)
    }

    @Test fun seekScalesWithVideoLength_withinBounds() {
        assertEquals(120_000f, VideoGestureSettings.seekMsPerWidth(180_000L), 0f)       // 40% = 72 dtk, naik ke batas bawah 120 dtk
        assertEquals(240_000f, VideoGestureSettings.seekMsPerWidth(600_000L), 0f)       // 40% dari 10 menit
        assertEquals(600_000f, VideoGestureSettings.seekMsPerWidth(7_200_000L), 0f)     // dibatasi 10 menit
        assertEquals(120_000f, VideoGestureSettings.seekMsPerWidth(0L), 0f)
        assertEquals(120_000L, VideoGestureSettings.seekDeltaMs(1080f, 1080f, SeekSensitivity.NORMAL, 180_000L))
    }

    @Test fun sensitivityCyclesAndUnknownIsNormal() {
        assertEquals(SeekSensitivity.NORMAL, SeekSensitivity.SLOW.next()); assertEquals(SeekSensitivity.FAST, SeekSensitivity.NORMAL.next()); assertEquals(SeekSensitivity.SLOW, SeekSensitivity.FAST.next())
        assertEquals(SeekSensitivity.NORMAL, SeekSensitivity.fromStored(7)); assertEquals(SeekSensitivity.NORMAL, SeekSensitivity.fromStored(null))
    }

    @Test fun speedSnapAndLabel() {
        assertEquals(1.25f, PlaybackSpeeds.snap(1.2531f), 1e-4f); assertEquals(0.25f, PlaybackSpeeds.snap(0.01f), 0f); assertEquals(4f, PlaybackSpeeds.snap(9f), 0f)
        assertEquals("1x", PlaybackSpeeds.label(1f)); assertEquals("0.25x", PlaybackSpeeds.label(0.25f)); assertEquals("1.5x", PlaybackSpeeds.label(1.5f)); assertEquals("0.75x", PlaybackSpeeds.label(0.75f))
        assertTrue(PlaybackSpeeds.PRESETS.contains(1f) && PlaybackSpeeds.PRESETS.first() == 0.25f && PlaybackSpeeds.PRESETS.last() == 4f)
    }
}
