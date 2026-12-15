package com.localify.app.domain.ai

import org.junit.Assert.assertEquals
import org.junit.Test

class AiJobRetentionTest {
    @Test fun cutoff_isThirtyDaysBeforeNow() {
        val now = 100L * 86_400_000L
        assertEquals(70L * 86_400_000L, AiJobRetention.cutoffMs(now))
    }

    @Test fun retentionIsThirtyDays() {
        assertEquals(30, AiJobRetention.RETENTION_DAYS)
    }
}
