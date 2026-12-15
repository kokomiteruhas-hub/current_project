package com.localify.app

import com.localify.app.domain.bluetooth.AutoPlayGate
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoPlayGateTest {
    @Test fun firstEvent_triggers() = assertTrue(AutoPlayGate.shouldTrigger("AA", 1_000, null, 0))

    @Test fun duplicateWithinWindow_isIgnored() =
        assertFalse(AutoPlayGate.shouldTrigger("AA", 10_000, "AA", 1_000))

    @Test fun sameDeviceAfterWindow_triggersAgain() =
        assertTrue(AutoPlayGate.shouldTrigger("AA", 1_000 + AutoPlayGate.DEFAULT_WINDOW_MS, "AA", 1_000))

    @Test fun differentDevice_triggers() = assertTrue(AutoPlayGate.shouldTrigger("BB", 2_000, "AA", 1_000))

    @Test fun clockMovedBackwards_triggers() = assertTrue(AutoPlayGate.shouldTrigger("AA", 500, "AA", 5_000))
}
