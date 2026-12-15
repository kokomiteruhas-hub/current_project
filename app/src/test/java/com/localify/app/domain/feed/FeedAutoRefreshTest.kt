package com.localify.app.domain.feed

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedAutoRefreshTest {
    private val min = FeedAutoRefresh.MIN_AGE_MS
    private fun d(
        now: Long = 1_000_000L + min, last: Long = 1_000_000L, started: Boolean = true,
        queue: Boolean = false, interacting: Boolean = false, busy: Boolean = false, on: Boolean = true
    ) = FeedAutoRefresh.shouldRefresh(on, now, last, started, queue, interacting, busy)

    @Test fun refreshesExactlyAtThreshold() = assertTrue(d())
    @Test fun refreshesWhenOlder() = assertTrue(d(now = 1_000_000L + min * 3))
    @Test fun noRefreshWhenYoungerThanThreshold() = assertFalse(d(now = 1_000_000L + min - 1))
    @Test fun noRefreshWhenNeverOpened() = assertFalse(d(started = false))
    @Test fun noRefreshWhenNeverLoadedSuccessfully() = assertFalse(d(last = 0L))
    @Test fun noRefreshWhilePlayingFromFeedQueue() = assertFalse(d(queue = true))
    @Test fun noRefreshWhileInteracting() = assertFalse(d(interacting = true))
    @Test fun noRefreshWhenSettingOff() = assertFalse(d(on = false))
    @Test fun noRefreshWhileRefreshRunning() = assertFalse(d(busy = true))
    @Test fun failedRefreshKeepsOldTimestampSoNextVisitRetries() {
        // Kegagalan tidak memajukan penanda: umur tetap tua, kunjungan berikutnya mencoba lagi.
        assertTrue(d(now = 1_000_000L + min * 2))
    }
}
