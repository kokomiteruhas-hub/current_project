package com.localify.app.domain.playlist

import com.localify.app.domain.repository.VideoItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoPlaylistRulesTest {
    private fun v(id: String, title: String = id, plays: Int = 0, played: Long = 0, added: Long = 0, pos: Long = 0, dur: Long = 100_000, missing: Boolean = false) =
        VideoItem(id, title, dur, 1280, 720, 1, added, null, null, null, missing, true, null, 0, null, plays, played, pos)

    // --- Hitungan putar 30 detik ---
    @Test fun countsExactlyOnceAt30SecondsOfRealPlayTime() {
        val c = PlayTimeCounter()
        assertFalse(c.addPlaying(29_000))
        assertTrue(c.addPlaying(1_000))
        assertFalse(c.addPlaying(60_000)) // tidak dobel pada kemunculan yang sama
    }

    @Test fun pauseAndResumeDoNotCountNew() {
        val c = PlayTimeCounter()
        assertFalse(c.addPlaying(20_000))
        // jeda: tidak ada addPlaying; lanjut tidak mereset
        assertTrue(c.addPlaying(10_000))
    }

    @Test fun seekDoesNotAddTime() {
        val c = PlayTimeCounter()
        c.addPlaying(5_000)
        assertEquals(5_000, c.accumulated) // seek tidak memanggil addPlaying
        assertFalse(c.onEnded(600_000)) // video panjang yang di-seek ke akhir tidak terhitung
    }

    @Test fun shortVideoCountsOnlyWhenFinishedAndActuallyPlayed() {
        val c = PlayTimeCounter()
        c.addPlaying(9_000)
        assertTrue(c.onEnded(10_000))
        assertFalse(c.onEnded(10_000))
        val d = PlayTimeCounter()
        assertFalse(d.onEnded(10_000)) // langsung di-seek ke akhir
    }

    @Test fun replayAfterResetCountsAgain() {
        val c = PlayTimeCounter()
        assertTrue(c.addPlaying(30_000))
        c.reset()
        assertTrue(c.addPlaying(30_000))
    }

    @Test fun longVideoEndingBelowThresholdDoesNotCount() {
        val c = PlayTimeCounter()
        c.addPlaying(10_000)
        assertFalse(c.onEnded(120_000))
    }

    // --- Sesi playlist ---
    @Test fun sessionCompletesOnlyWhenAllRequiredFinishedNaturally() {
        var s = PlaylistSession.start(1, 0, listOf("a", "b", "c"), 0)!!
        s = s.withCompleted("a"); assertFalse(s.isComplete)
        s = s.withCompleted("b"); assertFalse(s.isComplete)
        s = s.withCompleted("c"); assertTrue(s.isComplete)
    }

    @Test fun skippedUnavailableDoesNotBlockCompletion() {
        var s = PlaylistSession.start(1, 0, listOf("a", "b", "c"), 0)!!
        s = s.withCompleted("a").withSkipped("b")
        assertFalse(s.isComplete)
        assertTrue(s.withCompleted("c").isComplete)
    }

    @Test fun allSkippedIsNotComplete() {
        val s = PlaylistSession.start(1, 0, listOf("a"), 0)!!.withSkipped("a")
        assertFalse(s.isComplete)
    }

    @Test fun startingMidQueueRequiresRemainingOnly() {
        val s = PlaylistSession.start(1, 0, listOf("a", "b", "c"), 1)!!
        assertEquals(setOf("b", "c"), s.required)
        assertTrue(s.withCompleted("a").completed.isEmpty()) // di luar wajib: tidak dihitung
    }

    @Test fun matchesOnlySameQueueAndEncodeRoundTrips() {
        val s = PlaylistSession.start(7, 123, listOf("a", "b"), 0)!!.withCompleted("a")
        assertTrue(s.matches(listOf("a", "b")))
        assertFalse(s.matches(listOf("b", "a")))
        val d = PlaylistSession.decode(s.encode())
        assertEquals(s, d)
        assertNull(PlaylistSession.decode("rusak"))
        assertNull(PlaylistSession.decode(null))
    }

    @Test fun repeatedCompletionIsIdempotent() {
        val s = PlaylistSession.start(1, 0, listOf("a", "b"), 0)!!.withCompleted("a")
        assertTrue(s.withCompleted("a") === s)
    }

    // --- Sortir ---
    private fun rows() = listOf(
        PlaylistRow(PlaylistEntry("a", 0, 100), v("a", "Banana", plays = 5)),
        PlaylistRow(PlaylistEntry("b", 1, 300), v("b", "apple", plays = 9)),
        PlaylistRow(PlaylistEntry("c", 2, 200), v("c", "Cherry", plays = 0))
    )

    @Test fun sortModes() {
        fun ids(s: PlaylistSort) = PlaylistRules.sort(rows(), s).map { it.entry.videoId }
        assertEquals(listOf("b", "c", "a"), ids(PlaylistSort.NEWEST_ADDED))
        assertEquals(listOf("a", "c", "b"), ids(PlaylistSort.OLDEST_ADDED))
        assertEquals(listOf("b", "a", "c"), ids(PlaylistSort.MOST_PLAYED))
        assertEquals(listOf("c", "a", "b"), ids(PlaylistSort.LEAST_PLAYED))
        assertEquals(listOf("b", "a", "c"), ids(PlaylistSort.NAME_AZ))
        assertEquals(listOf("c", "a", "b"), ids(PlaylistSort.NAME_ZA))
        assertEquals(listOf("a", "b", "c"), ids(PlaylistSort.MANUAL))
    }

    @Test fun sortDoesNotChangeStoredManualPositions() {
        val r = rows()
        PlaylistRules.sort(r, PlaylistSort.NAME_ZA)
        assertEquals(listOf(0, 1, 2), r.map { it.entry.position })
    }

    @Test fun sortOptionsPerKind() {
        assertTrue(PlaylistSort.optionsFor(PlaylistKind.MOST_PLAYED).isEmpty())
        assertFalse(PlaylistSort.optionsFor(PlaylistKind.FAVORITES).contains(PlaylistSort.MANUAL))
        assertTrue(PlaylistSort.optionsFor(PlaylistKind.USER).contains(PlaylistSort.MANUAL))
    }

    // --- Reorder ---
    @Test fun moveAndMinimalPositionChanges() {
        val old = listOf("a", "b", "c", "d")
        val new = PlaylistRules.move(old, 3, 1)
        assertEquals(listOf("a", "d", "b", "c"), new)
        assertEquals(listOf("d" to 1, "b" to 2, "c" to 3), PlaylistRules.positionChanges(old, new))
        assertEquals(old, PlaylistRules.move(old, 9, 0))
        assertTrue(PlaylistRules.positionChanges(old, old).isEmpty())
    }

    // --- Playlist otomatis ---
    @Test fun mostPlayedAutoRule() {
        val vs = listOf(v("a", plays = 3, played = 10), v("b", plays = 7, played = 5), v("c", plays = 0), v("d", plays = 9, missing = true))
        assertEquals(listOf("b", "a"), PlaylistRules.autoEntries(PlaylistKind.MOST_PLAYED, vs, emptyMap()).map { it.videoId })
    }

    @Test fun continueWatchingAutoRule() {
        val vs = listOf(v("a", pos = 5_000, played = 10), v("b", pos = 0, played = 99), v("c", pos = 7_000, played = 20), v("d", pos = 100_000, dur = 100_000, played = 30))
        assertEquals(listOf("c", "a"), PlaylistRules.autoEntries(PlaylistKind.CONTINUE, vs, emptyMap()).map { it.videoId })
    }

    @Test fun recentAndFavoritesAutoRules() {
        val vs = listOf(v("a", added = 1), v("b", added = 3), v("c", added = 2, missing = true))
        assertEquals(listOf("b", "a"), PlaylistRules.autoEntries(PlaylistKind.RECENT, vs, emptyMap()).map { it.videoId })
        assertEquals(listOf("a", "z"), PlaylistRules.autoEntries(PlaylistKind.FAVORITES, vs, mapOf("z" to 1L, "a" to 5L)).map { it.videoId })
    }

    @Test fun fixedOrderPlaylistIgnoresSort() {
        val vs = listOf(v("a", plays = 1), v("b", plays = 5))
        val info = PlaylistInfo(1, PlaylistKind.MOST_PLAYED, "x", null, null, PlaylistSort.NAME_ZA, 0, 0)
        val rows = PlaylistSummaries.rowsFor(info, vs, vs.associateBy { it.id }, emptyList(), emptyMap())
        assertEquals(listOf("b", "a"), rows.map { it.entry.videoId })
    }

    // --- Cover ---
    @Test fun coverStyleFallbacks() {
        assertEquals(CoverStyle.COLLAGE, CoverStyle.effective(null, false, CoverStyle.COLLAGE))
        assertEquals(CoverStyle.FIRST_THUMBNAIL, CoverStyle.effective(CoverStyle.CUSTOM, false, CoverStyle.FIRST_THUMBNAIL)) // berkas hilang: aman
        assertEquals(CoverStyle.CUSTOM, CoverStyle.effective(CoverStyle.CUSTOM, true, CoverStyle.COLLAGE))
        assertEquals(CoverStyle.FIRST_THUMBNAIL, CoverStyle.effective(CoverStyle.FIRST_THUMBNAIL, false, CoverStyle.COLLAGE)) // cover khusus bertahan saat global berubah
    }

    @Test fun cardsCountOnlyAvailableAndReportUnavailable() {
        val vs = listOf(v("a"), v("b", missing = true))
        val info = PlaylistInfo(2, PlaylistKind.USER, "P", null, null, PlaylistSort.MANUAL, 3, 1)
        val card = PlaylistSummaries.build(listOf(info), mapOf(2L to listOf(PlaylistEntry("a", 0, 1), PlaylistEntry("b", 1, 1), PlaylistEntry("gone", 2, 1))), vs, emptyMap(), CoverStyle.COLLAGE) { false }.single()
        assertEquals(1, card.availableCount); assertEquals(2, card.unavailableCount)
        assertEquals(3, card.sessionsStarted); assertEquals(1, card.sessionsCompleted)
    }
}

class CardOrderTest {
    @org.junit.Test fun appliesSavedOrderAppendsNewIgnoresGone() {
        org.junit.Assert.assertEquals(listOf(3L, 1L, 2L, 4L), CardOrder.apply(listOf(1, 2, 3, 4), listOf(3, 99, 1)))
        org.junit.Assert.assertEquals(listOf(1L, 2L), CardOrder.apply(listOf(1, 2), emptyList()))
    }
    @org.junit.Test fun codec() {
        org.junit.Assert.assertEquals(listOf(5L, 2L), CardOrder.decode(CardOrder.encode(listOf(5, 2))))
        org.junit.Assert.assertTrue(CardOrder.decode(null).isEmpty())
    }

    @Test fun playTimeCounter_shortVideoCountsAtHalfDurationWithoutEnding() {
        val c = PlayTimeCounter()
        assertFalse(c.addPlaying(2_000, 10_000))
        assertTrue(c.addPlaying(3_000, 10_000))
        assertFalse(c.addPlaying(5_000, 10_000))
        val d = PlayTimeCounter()
        assertTrue(d.addPlaying(1_000, 1_500)) // sangat pendek: minimal 1 dtk
        val e = PlayTimeCounter()
        assertFalse(e.addPlaying(20_000, 60_000)) // video panjang tetap 30 dtk
        assertTrue(e.addPlaying(10_000, 60_000))
    }
}
