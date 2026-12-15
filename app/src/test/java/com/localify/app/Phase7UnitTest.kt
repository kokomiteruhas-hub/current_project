package com.localify.app

import com.localify.app.domain.model.ScanResult
import com.localify.app.feature.stats.StatsPeriod
import org.junit.Assert.assertEquals
import org.junit.Test

class Phase7UnitTest {
    private val day = 24L * 60 * 60 * 1000

    @Test fun statsPeriod_sinceMs() {
        val now = 100 * day
        assertEquals(now - 7 * day, StatsPeriod.Week.sinceMs(now))
        assertEquals(now - 30 * day, StatsPeriod.Month.sinceMs(now))
        assertEquals(0L, StatsPeriod.All.sinceMs(now))
    }

    @Test fun scanResult_plus_sumsAllFields() {
        val a = ScanResult(1, 2, 3, 4, 5, 6, 7)
        val b = ScanResult(10, 20, 30, 40, 50, 60, 70)
        assertEquals(ScanResult(11, 22, 33, 44, 55, 66, 77), a + b)
    }
}
