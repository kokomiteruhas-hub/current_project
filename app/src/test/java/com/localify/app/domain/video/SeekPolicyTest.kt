package com.localify.app.domain.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SeekPolicyTest {
    private fun p(exact: Boolean, reason: SeekReason = SeekReason.NORMAL, video: Boolean = true, jump: Long = 10_000, playing: Boolean = false) = SeekPolicy.choose(exact, reason, video, jump, playing)

    @Test fun exactOff_isFastEverywhere_exceptAbLoop() {
        assertEquals(SeekPrecision.CLOSEST_SYNC, p(false))
        assertEquals(SeekPrecision.CLOSEST_SYNC, p(false, jump = 120_000))
        assertEquals(SeekPrecision.EXACT, p(false, SeekReason.AB_LOOP))
    }

    @Test fun exactOn_isExactForShortJumps() {
        assertEquals(SeekPrecision.EXACT, p(true, jump = 5_000))
        assertEquals(SeekPrecision.EXACT, p(true, jump = -30_000))
        assertEquals(SeekPrecision.EXACT, p(true, jump = 0))
    }

    @Test fun exactOn_longJumpsAreLocateSeeks() {
        assertEquals(SeekPrecision.CLOSEST_SYNC, p(true, jump = 30_001))
        assertEquals(SeekPrecision.CLOSEST_SYNC, p(true, jump = -300_000))
    }

    @Test fun playingVideo_neverWaitsForExactDecode_evenWhenExactIsOn() {
        assertEquals(SeekPrecision.CLOSEST_SYNC, p(true, jump = 5_000, playing = true))
        assertEquals(SeekPrecision.CLOSEST_SYNC, p(true, jump = -10_000, playing = true))
        assertEquals(SeekPrecision.CLOSEST_SYNC, p(false, playing = true))
    }

    @Test fun playingVideo_abLoopStillExact() = assertEquals(SeekPrecision.EXACT, p(true, SeekReason.AB_LOOP, playing = true))

    @Test fun pausedVideo_followsUserSetting() {
        assertEquals(SeekPrecision.EXACT, p(true, jump = 5_000, playing = false))
        assertEquals(SeekPrecision.CLOSEST_SYNC, p(false, playing = false))
    }

    @Test fun abLoop_isAlwaysExact_evenForLongJump() = assertEquals(SeekPrecision.EXACT, p(true, SeekReason.AB_LOOP, jump = 500_000))

    @Test fun audio_followsUserSetting() {
        assertEquals(SeekPrecision.EXACT, p(true, video = false, jump = 999_999))
        assertEquals(SeekPrecision.CLOSEST_SYNC, p(false, video = false))
    }

    @Test fun skip_usesLivePositionWhenNotChained() {
        assertEquals(110_000L, SkipMath.target(100_000, null, 0, 5_000, 10_000, 200_000))
        assertEquals(110_000L, SkipMath.target(100_000, 50_000L, 1_000, 5_000, 10_000, 200_000)) // ketukan lama, tak menumpuk
    }

    @Test fun skip_chainsFromPreviousTarget() {
        assertTrue(SkipMath.isChained(110_000L, 1_000, 1_500))
        assertEquals(120_000L, SkipMath.target(100_000, 110_000L, 1_000, 1_500, 10_000, 200_000))
        assertEquals(90_000L, SkipMath.target(100_000, 100_000L, 1_000, 1_600, -10_000, 200_000)) // ketuk kiri sesudah posisi sama
        assertFalse(SkipMath.isChained(110_000L, 1_000, 1_000 + SkipMath.CHAIN_MS + 1))
    }

    @Test fun skip_clampsToBounds() {
        assertEquals(0L, SkipMath.target(3_000, null, 0, 10, -10_000, 200_000))
        assertEquals(200_000L, SkipMath.target(195_000, null, 0, 10, 10_000, 200_000))
        assertEquals(15_000L, SkipMath.target(5_000, null, 0, 10, 10_000, 0)) // durasi tak diketahui: tanpa batas atas
    }

    @Test fun scrub_followsUserSetting_likeMxWhenExactOff() {
        assertEquals(SeekPrecision.CLOSEST_SYNC, p(false, SeekReason.SCRUB, jump = 600_000))
        assertEquals(SeekPrecision.CLOSEST_SYNC, p(false, SeekReason.SCRUB, playing = true))
        assertEquals(SeekPrecision.CLOSEST_SYNC, p(false, SeekReason.SCRUB, jump = 2_000))
    }

    @Test fun scrub_isExactWhenUserExactOn_evenForLongJumpOrPlaying() {
        assertEquals(SeekPrecision.EXACT, p(true, SeekReason.SCRUB, jump = 600_000))
        assertEquals(SeekPrecision.EXACT, p(true, SeekReason.SCRUB, playing = true))
    }

    @Test fun scrub_audioStillFollowsUserSetting() {
        assertEquals(SeekPrecision.CLOSEST_SYNC, p(false, SeekReason.SCRUB, video = false))
        assertEquals(SeekPrecision.EXACT, p(true, SeekReason.SCRUB, video = false))
    }
}
