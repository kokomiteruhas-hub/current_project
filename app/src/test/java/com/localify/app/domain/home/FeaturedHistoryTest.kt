package com.localify.app.domain.home

import com.localify.app.domain.home.FeaturedCandidate.Song
import com.localify.app.domain.home.FeaturedCandidate.Video
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeaturedHistoryTest {
    private val rest = 1_000L

    @Test fun limitIsBetweenThreeAndFiveAndStablePerKey() {
        for (k in (1..300).map { "v:$it" }) {
            val l = FeaturedHistory.limitFor(k)
            assertTrue(l in 3..5)
            assertEquals(l, FeaturedHistory.limitFor(k))
        }
    }

    @Test fun itemRestsAfterReachingItsLimitThenCounterRestarts() {
        val k = "v:abc"
        val limit = FeaturedHistory.limitFor(k)
        var h = FeaturedHistory()
        repeat(limit - 1) { h = h.recordShown(listOf(k), 0L, rest); assertFalse(h.isResting(k, 0L)) }
        h = h.recordShown(listOf(k), 0L, rest)
        assertTrue(h.isResting(k, 500L))
        assertFalse(h.isResting(k, 1_000L)) // setelah istirahat boleh muncul lagi
        assertEquals(0, h.entries[k]?.shows)
    }

    @Test fun encodeParseRoundTrip() {
        val h = FeaturedHistory().recordShown(listOf("v:1", "s:2"), 10L, rest).recordShown(listOf("v:1"), 20L, rest)
        assertEquals(h, FeaturedHistory.parse(h.encode()))
        assertEquals(FeaturedHistory(), FeaturedHistory.parse(null))
        assertEquals(FeaturedHistory(), FeaturedHistory.parse("sampah|x"))
    }

    @Test fun restingItemsAreSkippedWhileOthersSuffice() {
        val pool = (1..20).map { Video("v$it", false, true) } + (1..5).map { Song("s$it", "/p", false) }
        val resting = FeaturedHistory(pool.take(10).associate { it.key to FeaturedHistory.Entry(0, 9_999L) })
        repeat(30) {
            val p = FeaturedPicker.pickRespectingRest(pool, resting, 0L, Random(it))
            assertEquals(5, p.size)
            assertTrue(p.none { c -> resting.isResting(c.key, 0L) })
        }
    }

    @Test fun neverShownItemsComeBeforeOftenShown() {
        val pool = (1..30).map { Video("v$it", false, true) } + (1..5).map { Song("s$it", "/p", false) }
        val seen = FeaturedHistory(pool.take(15).associate { it.key to FeaturedHistory.Entry(2, 0L) })
        repeat(20) {
            val p = FeaturedPicker.pickRespectingRest(pool, seen, 0L, Random(it))
            assertTrue(p.count { c -> c.key in seen.entries.keys } <= 2) // hanya sisa slot minimum yang boleh diisi yang sudah sering tampil
        }
    }

    @Test fun fallsBackToRestingWhenNotEnoughReady() {
        val pool = (1..4).map { Video("v$it", false, true) } + Song("s1", "/p", false)
        val all = FeaturedHistory(pool.associate { it.key to FeaturedHistory.Entry(0, 9_999L) })
        val p = FeaturedPicker.pickRespectingRest(pool, all, 0L, Random(1))
        assertEquals(5, p.size)
        assertTrue(p.count { it is Video } >= 3)
        assertTrue(p.any { it is Song })
    }

    @Test fun selectionAloneIsNotCountedOnlyWhatIsSeen() {
        FeaturedSession.reset()
        val pool = (1..8).map { Video("v$it", false, true) } + (1..4).map { Song("s$it", "/p", false) }
        val first = FeaturedSession.resolve(pool, Random(1), FeaturedHistory(), 0L)
        assertEquals(null, FeaturedSession.takePendingHistory()) // terpilih belum berarti terlihat
        val seen = first.first().key
        assertTrue(FeaturedSession.markShown(seen, FeaturedHistory(), 0L))
        assertFalse(FeaturedSession.markShown(seen, FeaturedHistory(), 0L)) // recomposition/ulang: tidak dihitung dua kali
        assertFalse(FeaturedSession.markShown("v:tidak-terpilih", FeaturedHistory(), 0L))
        val pending = FeaturedSession.takePendingHistory()!!
        assertEquals(setOf(seen), pending.entries.keys)
        assertEquals(1, pending.entries.getValue(seen).shows)
        // pilihan sama dipakai ulang: tidak ada catatan baru
        FeaturedSession.resolve(pool, Random(2), pending, 0L)
        assertEquals(null, FeaturedSession.takePendingHistory())
        FeaturedSession.reset()
    }

    @Test fun limitFollowsConfiguredRange() {
        for (k in listOf("a", "b", "song:1", "video:99", "xyz")) {
            assertTrue(FeaturedHistory.limitFor(k, 2, 7) in 2..7)
            assertEquals(4, FeaturedHistory.limitFor(k, 4, 4))
            assertEquals(1, FeaturedHistory.limitFor(k, 1, 1))
        }
    }

    @Test fun restFollowsConfiguredDuration() {
        val h = FeaturedHistory().recordShown(listOf("k"), 0L, restMs = 1000L, min = 1, max = 1)
        assertTrue(h.isResting("k", 999L)); assertFalse(h.isResting("k", 1000L))
    }
}
