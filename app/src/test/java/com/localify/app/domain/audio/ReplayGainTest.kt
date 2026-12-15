package com.localify.app.domain.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReplayGainTest {
    @Test fun parseDb_variants() {
        assertEquals(-6.5f, ReplayGain.parseDb("-6.50 dB")!!, 0.001f)
        assertEquals(3.2f, ReplayGain.parseDb("+3.2dB")!!, 0.001f)
        assertEquals(-4.1f, ReplayGain.parseDb("−4,1 dB")!!, 0.001f)
        assertEquals(0f, ReplayGain.parseDb("0 dB")!!, 0.001f)
        assertNull(ReplayGain.parseDb("abc")); assertNull(ReplayGain.parseDb(null))
    }

    @Test fun off_isUnity() = assertEquals(1f, ReplayGain.factor(ReplayGainSettings(), -10f, -10f), 0f)

    @Test fun track_attenuatesLoudTracks_neverBoosts() {
        val s = ReplayGainSettings(ReplayGainMode.TRACK, 0)
        assertEquals(0.5012f, ReplayGain.factor(s, -6f, null), 0.001f)
        assertEquals(1f, ReplayGain.factor(s, +4f, null), 0f) // lagu pelan tidak bisa dinaikkan tanpa ruang
        assertEquals(1f, ReplayGain.factor(s, null, null), 0f) // tanpa tag = 0 dB
    }

    @Test fun headroom_letsQuietTracksRiseRelatively() {
        val s = ReplayGainSettings(ReplayGainMode.TRACK, 6)
        assertEquals(0.794f, ReplayGain.factor(s, +4f, null), 0.002f)   // -2 dB
        assertEquals(0.1995f, ReplayGain.factor(s, -8f, null), 0.002f)  // -14 dB
    }

    @Test fun album_fallsBackToTrackGain() {
        val s = ReplayGainSettings(ReplayGainMode.ALBUM, 0)
        assertEquals(0.7079f, ReplayGain.factor(s, -6f, -3f), 0.001f)
        assertEquals(0.5012f, ReplayGain.factor(s, -6f, null), 0.001f)
    }

    @Test fun settingsParse() {
        assertEquals(ReplayGainSettings(), ReplayGainSettings.fromStored(null, null))
        assertEquals(ReplayGainSettings(ReplayGainMode.ALBUM, 6), ReplayGainSettings.fromStored("album", "6"))
        assertEquals(0, ReplayGainSettings.fromStored("track", "5").headroomDb)
    }
}
