package com.localify.app.domain.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class AudioEffectLevelsTest {
    @Test fun strength_isClampedToZeroThousand() {
        assertEquals(0, AudioEffectLevels.clampStrength(-5))
        assertEquals(1000, AudioEffectLevels.clampStrength(5000))
        assertEquals(640, AudioEffectLevels.clampStrength(640))
    }

    @Test fun loudness_isCappedAtTenDb() {
        assertEquals(1000, AudioEffectLevels.LOUDNESS_MAX_MB)
        assertEquals(1000, AudioEffectLevels.clampLoudnessMb(1500))
        assertEquals(0, AudioEffectLevels.clampLoudnessMb(-100))
    }

    @Test fun parse_usesDefaultForMissingOrBrokenValues() {
        assertEquals(AudioEffectLevels.DEFAULT_BASS, AudioEffectLevels.parseStrength(null, AudioEffectLevels.DEFAULT_BASS))
        assertEquals(AudioEffectLevels.DEFAULT_BASS, AudioEffectLevels.parseStrength("abc", AudioEffectLevels.DEFAULT_BASS))
        assertEquals(1000, AudioEffectLevels.parseStrength("99999", 600))
        assertEquals(250, AudioEffectLevels.parseStrength("250", 600))
        assertEquals(AudioEffectLevels.DEFAULT_LOUDNESS_MB, AudioEffectLevels.parseLoudnessMb(null))
        assertEquals(1000, AudioEffectLevels.parseLoudnessMb("1800"))
    }

    @Test fun percent_roundsToWholePercent() {
        assertEquals(0, AudioEffectLevels.percent(0))
        assertEquals(50, AudioEffectLevels.percent(500))
        assertEquals(100, AudioEffectLevels.percent(1000))
        assertEquals(63, AudioEffectLevels.percent(630))
        assertEquals("60%", AudioEffectLevels.percentLabel(600))
    }

    @Test fun gainLabel_formatsDecibels() {
        assertEquals("0 dB", AudioEffectLevels.gainLabel(0))
        assertEquals("+3 dB", AudioEffectLevels.gainLabel(300))
        assertEquals("+1,5 dB", AudioEffectLevels.gainLabel(150))
        assertEquals("+6 dB", AudioEffectLevels.gainLabel(600))
        assertEquals("+10 dB", AudioEffectLevels.gainLabel(1000))
        assertEquals("+9 dB", AudioEffectLevels.gainLabel(900))
    }

    @Test fun defaultsAreInRange() {
        assertEquals(AudioEffectLevels.DEFAULT_BASS, AudioEffectLevels.clampStrength(AudioEffectLevels.DEFAULT_BASS))
        assertEquals(AudioEffectLevels.DEFAULT_SPATIAL, AudioEffectLevels.clampStrength(AudioEffectLevels.DEFAULT_SPATIAL))
        assertEquals(AudioEffectLevels.DEFAULT_LOUDNESS_MB, AudioEffectLevels.clampLoudnessMb(AudioEffectLevels.DEFAULT_LOUDNESS_MB))
    }
}

class SpatialModeTest {
    @Test fun parse_defaultsToAuto_andRejectsOutOfRange() {
        assertEquals(SpatialMode.AUTO, SpatialMode.parse(null))
        assertEquals(SpatialMode.AUTO, SpatialMode.parse("x"))
        assertEquals(SpatialMode.AUTO, SpatialMode.parse("9"))
        assertEquals(SpatialMode.HEADPHONE, SpatialMode.parse("1"))
        assertEquals(SpatialMode.SPEAKER, SpatialMode.parse("2"))
    }

    @Test fun labels() {
        assertEquals("Otomatis", SpatialMode.label(SpatialMode.AUTO))
        assertEquals("Headphone", SpatialMode.label(SpatialMode.HEADPHONE))
        assertEquals("Speaker", SpatialMode.label(SpatialMode.SPEAKER))
    }
}
