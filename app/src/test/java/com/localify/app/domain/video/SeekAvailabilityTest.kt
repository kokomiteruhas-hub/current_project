package com.localify.app.domain.video

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SeekAvailabilityTest {
    @Test fun readyAndCommandAvailable_canSeek() = assertTrue(SeekAvailability.canSeek(commandAvailable = true, ready = true))

    @Test fun readyButCommandUnavailable_cannotSeek() = assertFalse(SeekAvailability.canSeek(commandAvailable = false, ready = true))

    @Test fun notReadyYet_isTreatedAsSeekable_toAvoidFlicker() {
        assertTrue(SeekAvailability.canSeek(commandAvailable = false, ready = false))
        assertTrue(SeekAvailability.canSeek(commandAvailable = true, ready = false))
    }

    @Test fun messagesMentionTheCause() {
        assertTrue(SeekAvailability.UNSUPPORTED_MESSAGE.contains("seek"))
        assertTrue(SeekAvailability.AB_UNSUPPORTED_MESSAGE.contains("A-B"))
    }
}
