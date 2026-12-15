package com.localify.app.domain.home

import com.localify.app.domain.home.FeaturedCandidate.Song
import com.localify.app.domain.home.FeaturedCandidate.Video
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeaturedPickerTest {
    @Test fun songWithoutArtworkIsNeverPicked() {
        val pool = listOf(Song("a", null, false), Song("b", "", false), Song("c", "/x.jpg", false))
        repeat(20) { assertEquals(listOf("s:c"), FeaturedPicker.pick(pool, Random(it)).map { c -> c.key }) }
    }

    @Test fun missingOrUnplayableAreSkipped() {
        val pool = listOf(Song("a", "/a", true), Video("v1", true, true), Video("v2", false, false), Video("v3", false, true))
        assertEquals(listOf("v:v3"), FeaturedPicker.pick(pool, Random(1)).map { it.key })
    }

    @Test fun picksFiveWithoutDuplicatesAndAtLeastThreeVideos() {
        val pool = (1..10).map { Video("v$it", false, true) } + (1..10).map { Song("s$it", "/p", false) } + Song("s1", "/p", false)
        repeat(30) {
            val picked = FeaturedPicker.pick(pool, Random(it))
            assertEquals(5, picked.size)
            assertEquals(5, picked.map { c -> c.key }.toSet().size)
            assertTrue(picked.count { c -> c is Video } >= 3)
        }
    }

    @Test fun videosAreForcedEvenWhenSongsDominate() {
        val pool = (1..50).map { Song("s$it", "/p", false) } + (1..3).map { Video("v$it", false, true) }
        repeat(30) { assertEquals(3, FeaturedPicker.pick(pool, Random(it)).count { c -> c is Video }) }
    }

    @Test fun fewVideosFillRestWithSongs() {
        val pool = (1..9).map { Song("s$it", "/p", false) } + Video("v1", false, true)
        val picked = FeaturedPicker.pick(pool, Random(2))
        assertEquals(5, picked.size)
        assertEquals(1, picked.count { c -> c is Video })
    }

    @Test fun differentSeedsGiveDifferentPicks() {
        val pool = (1..30).map { Video("v$it", false, true) }
        val results = (1..10).map { FeaturedPicker.pick(pool, Random(it)).map { c -> c.key } }.toSet()
        assertTrue(results.size > 1)
    }

    @Test fun smallPoolReturnsWhatExists() {
        assertEquals(1, FeaturedPicker.pick(listOf(Video("v", false, true)), Random(0)).size)
        assertFalse(FeaturedPicker.pick(emptyList(), Random(0)).isNotEmpty())
    }

    @Test fun sessionRepicksWhenVideosArriveLate() {
        FeaturedSession.reset()
        val songs = (1..8).map { Song("s$it", "/p", false) }
        val first = FeaturedSession.resolve(songs, Random(1))
        assertEquals(0, first.count { it is Video })
        val later = FeaturedSession.resolve(songs + (1..5).map { Video("v$it", false, true) }, Random(2))
        assertEquals(5, later.size)
        assertTrue(later.count { it is Video } >= 3)
        // stabil setelah terpilih
        assertEquals(later.map { it.key }, FeaturedSession.resolve(songs + (1..5).map { Video("v$it", false, true) }, Random(3)).map { it.key })
        FeaturedSession.reset()
    }

    @Test fun atLeastOneSongEvenWhenVideosDominate() {
        val pool = (1..50).map { Video("v$it", false, true) } + Song("s1", "/p", false)
        repeat(30) {
            val p = FeaturedPicker.pick(pool, Random(it))
            assertEquals(5, p.size)
            assertTrue(p.any { c -> c is Song })
            assertTrue(p.count { c -> c is Video } >= 3)
        }
    }

    @Test fun alwaysOneVideoOverFiveMinutesWhenAvailable() {
        val short = (1..30).map { Video("v$it", false, true, durationMs = 60_000L) }
        val long = Video("long", false, true, durationMs = 6 * 60_000L)
        val pool = short + long + (1..5).map { Song("s$it", "/p", false) }
        repeat(40) {
            val p = FeaturedPicker.pick(pool, Random(it))
            assertTrue(p.any { c -> c is Video && c.isLong })
            assertEquals(5, p.size)
            assertTrue(p.count { c -> c is Video } >= 3)
        }
    }

    @Test fun noLongVideoAvailableStillFillsFive() {
        val pool = (1..10).map { Video("v$it", false, true, durationMs = 60_000L) } + Song("s", "/p", false)
        assertEquals(5, FeaturedPicker.pick(pool, Random(1)).size)
    }

    @Test fun restingLongVideoIsUsedWhenItIsTheOnlyLongOne() {
        val long = Video("long", false, true, durationMs = 9 * 60_000L)
        val pool = (1..10).map { Video("v$it", false, true, durationMs = 1_000L) } + long + Song("s", "/p", false)
        val hist = FeaturedHistory(mapOf(long.key to FeaturedHistory.Entry(0, 9_999L)))
        repeat(20) { assertTrue(FeaturedPicker.pickRespectingRest(pool, hist, 0L, Random(it)).any { c -> c is Video && c.isLong }) }
    }

    @Test fun refreshInvalidatesSessionSoNextResolvePicksAgain() {
        FeaturedSession.reset()
        val pool = (1..20).map { Video("v$it", false, true) } + (1..6).map { Song("s$it", "/p", false) }
        val first = FeaturedSession.resolve(pool, Random(1)).map { it.key }
        assertEquals(first, FeaturedSession.resolve(pool, Random(2)).map { it.key }) // stabil selama tidak diminimize
        FeaturedSession.markShown(first.first(), FeaturedHistory(), 0L)
        FeaturedSession.takePendingHistory()
        FeaturedSession.invalidate()
        val again = FeaturedSession.resolve(pool, Random(3)).map { it.key }
        assertEquals(5, again.size)
        assertTrue(FeaturedSession.markShown(again.first(), FeaturedHistory(), 0L)) // pilihan baru boleh dihitung lagi saat terlihat
        FeaturedSession.reset()
    }

    @Test fun refreshEpochOnlyAdvancesAfterLongEnoughInBackground() {
        val old = FeaturedRefresh.refreshAfterMs
        FeaturedRefresh.refreshAfterMs = 30 * 60_000L
        val before = FeaturedRefresh.epoch.value
        FeaturedRefresh.onAppStarted(1_000L) // belum pernah berhenti: tidak ada perubahan
        assertEquals(before, FeaturedRefresh.epoch.value)
        FeaturedRefresh.onAppStopped(0L)
        FeaturedRefresh.onAppStarted(60_000L) // minimize semenit: pilihan dipertahankan
        assertEquals(before, FeaturedRefresh.epoch.value)
        FeaturedRefresh.onAppStopped(0L)
        FeaturedRefresh.onAppStarted(30 * 60_000L) // tepat di ambang: segar-ulang
        assertEquals(before + 1, FeaturedRefresh.epoch.value)
        FeaturedRefresh.onAppStarted(99 * 60_000L) // tanpa berhenti lagi: tidak berubah
        assertEquals(before + 1, FeaturedRefresh.epoch.value)
        FeaturedRefresh.refreshAfterMs = 0L // "hanya saat dibuka ulang": tidak pernah
        FeaturedRefresh.onAppStopped(0L)
        FeaturedRefresh.onAppStarted(10_000_000L)
        assertEquals(before + 1, FeaturedRefresh.epoch.value)
        FeaturedRefresh.refreshAfterMs = old
    }

    @Test fun tenSlotsKeepCompositionRules() {
        val pool = (1..30).map { Video("v$it", false, true, durationMs = if (it == 7) 9 * 60_000L else 60_000L) } + (1..30).map { Song("s$it", "/p", false) }
        repeat(30) {
            val p = FeaturedPicker.pickRespectingRest(pool, FeaturedHistory(), 0L, Random(it), count = 10)
            assertEquals(10, p.size)
            assertEquals(10, p.map { c -> c.key }.toSet().size)
            assertTrue(p.count { c -> c is Video } >= 3)
            assertTrue(p.any { c -> c is Song })
            assertTrue(p.any { c -> c is Video && c.isLong })
        }
    }

    @Test fun customMinimumsAreHonored() {
        val pool = (1..30).map { Video("v$it", false, true) } + (1..30).map { Song("s$it", "/p", false) }
        repeat(20) {
            val p = FeaturedPicker.pickRespectingRest(pool, FeaturedHistory(), 0L, Random(it), count = 8, minVideos = 5, minSongs = 2)
            assertEquals(8, p.size)
            assertTrue(p.count { c -> c is Video } >= 5)
            assertTrue(p.count { c -> c is Song } >= 2)
        }
        // minimal lagu 0: boleh tanpa lagu bila kolam hanya video
        val onlyVideos = (1..10).map { Video("v$it", false, true) }
        assertEquals(5, FeaturedPicker.pickRespectingRest(onlyVideos, FeaturedHistory(), 0L, Random(1), minSongs = 0).size)
    }

    @Test fun sessionUsesSlotCountForKeepCheck() {
        FeaturedSession.reset()
        val pool = (1..20).map { Video("v$it", false, true) } + (1..20).map { Song("s$it", "/p", false) }
        val ten = FeaturedSession.resolve(pool, Random(1), count = 10)
        assertEquals(10, ten.size)
        // pilihan 10 dipertahankan selama pengaturan sama
        assertEquals(ten.map { it.key }, FeaturedSession.resolve(pool, Random(2), count = 10).map { it.key })
        // jumlah slot diubah menjadi 5: dipilih ulang
        assertEquals(5, FeaturedSession.resolve(pool, Random(3), count = 5).size)
        FeaturedSession.reset()
    }
}
