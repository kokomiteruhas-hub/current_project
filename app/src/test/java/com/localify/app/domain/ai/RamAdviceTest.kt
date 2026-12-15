package com.localify.app.domain.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RamAdviceTest {
    private val gib = 1024L * 1024 * 1024

    @Test fun smallModelOnLowRam_warns() {
        assertTrue(RamAdvice.smallModelWarning(ModelCatalog.SMALL, 3 * gib))
        assertTrue(RamAdvice.smallModelWarning(ModelCatalog.SMALL, 2 * gib))
    }

    @Test fun nominalFourGbPhone_warnsBecauseReportedRamIsBelowFourGib() {
        // Ponsel 4 GB nominal biasanya melapor sekitar 3,7 GiB, di bawah ambang 4 GiB.
        assertTrue(RamAdvice.smallModelWarning(ModelCatalog.SMALL, (3.7 * gib).toLong()))
    }

    @Test fun fourGibOrMore_doesNotWarn() {
        assertFalse(RamAdvice.smallModelWarning(ModelCatalog.SMALL, 4 * gib))
    }

    @Test fun sixGib_doesNotWarn() {
        assertFalse(RamAdvice.smallModelWarning(ModelCatalog.SMALL, 6 * gib))
    }

    @Test fun baseModelNeverWarns() {
        assertFalse(RamAdvice.smallModelWarning(ModelCatalog.BASE, 2 * gib))
    }

    @Test fun unknownOrInvalidRam_doesNotWarn() {
        assertFalse(RamAdvice.smallModelWarning(ModelCatalog.SMALL, null))
        assertFalse(RamAdvice.smallModelWarning(ModelCatalog.SMALL, 0L))
    }

    @Test fun thresholdIsFourGib() {
        assertEquals(4 * gib, RamAdvice.LOW_RAM_BYTES)
    }
}
