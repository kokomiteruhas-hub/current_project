package com.localify.app.domain.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RemainingTimeTest {
    @Test fun formatsMinutesAndHours() {
        assertEquals("-12:35", RemainingTime.format(0, 755_000))
        assertEquals("-1:02:03", RemainingTime.format(0, 3_723_000))
        assertEquals("-0:30", RemainingTime.format(70_000, 100_000))
    }
    @Test fun roundsUpAndNeverNegative() {
        assertEquals("-0:01", RemainingTime.format(9_100, 10_000))
        assertEquals("-0:00", RemainingTime.format(12_000, 10_000))
        assertEquals("-0:10", RemainingTime.format(-5, 10_000))
    }
    @Test fun unknownDurationIsNull() {
        assertNull(RemainingTime.format(1000, 0)); assertNull(RemainingTime.format(0, -1))
    }
    @Test fun clampSize() {
        assertEquals(10f, RemainingTime.clampSp(2f)); assertEquals(28f, RemainingTime.clampSp(99f)); assertEquals(14f, RemainingTime.clampSp(Float.NaN))
    }
}

class RemainingTimeBothTest {
    @Test fun elapsedSlashRemaining() {
        assertEquals("30:36 / -1:43:58", RemainingTime.formatBoth(1_836_000, 8_074_000))
        assertEquals("0:00 / -0:10", RemainingTime.formatBoth(0, 10_000))
        assertEquals("0:10 / -0:00", RemainingTime.formatBoth(99_000, 10_000))
    }
    @Test fun unknownDurationIsNull() { assertNull(RemainingTime.formatBoth(500, 0)) }
}

class RemainingPositionTest {
    @Test fun storedRoundTripAndDefault() {
        RemainingPosition.entries.forEach { assertEquals(it, RemainingPosition.fromStored(it.stored)) }
        assertEquals(RemainingPosition.TOP_LEFT, RemainingPosition.fromStored(null))
        assertEquals(RemainingPosition.TOP_LEFT, RemainingPosition.fromStored("zzz"))
    }
}
