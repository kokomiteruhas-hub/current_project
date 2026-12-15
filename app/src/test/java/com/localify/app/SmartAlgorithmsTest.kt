package com.localify.app

import com.localify.app.domain.model.PlayStat
import com.localify.app.domain.model.Track
import com.localify.app.domain.smart.RadioItem
import com.localify.app.domain.smart.radioWeight
import com.localify.app.domain.smart.selectRadio
import com.localify.app.domain.smart.smartShuffle
import com.localify.app.domain.smart.smartShuffleWeight
import com.localify.app.domain.smart.weightedShuffle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class SmartAlgorithmsTest {
    private val now = 10L * 24 * 60 * 60 * 1000
    private val day = 24L * 60 * 60 * 1000

    private fun track(i: Int, missing: Boolean = false) = Track("id$i", "T$i", null, null, "content://$i", 1000L, missing)

    @Test fun weightedShuffle_isPermutation() {
        val items = (1..20).toList()
        val result = weightedShuffle(items, items.map { it.toDouble() }, Random(1))
        assertEquals(items.sorted(), result.sorted())
    }

    @Test fun weightedShuffle_heavyItemUsuallyFirst() {
        var heavyFirst = 0
        val random = Random(42)
        repeat(200) {
            if (weightedShuffle(listOf("heavy", "a", "b", "c"), listOf(1000.0, 1.0, 1.0, 1.0), random).first() == "heavy") heavyFirst++
        }
        assertTrue("heavyFirst=$heavyFirst", heavyFirst >= 190)
    }

    @Test fun smartShuffleWeight_ordering() {
        val fresh = smartShuffleWeight(false, null, now)
        val favoriteNew = smartShuffleWeight(true, null, now)
        val playedToday = smartShuffleWeight(false, PlayStat("x", 3, now - 1000), now)
        val playedLastWeek = smartShuffleWeight(false, PlayStat("x", 3, now - 3 * day), now)
        val playedLongAgo = smartShuffleWeight(false, PlayStat("x", 3, now - 9 * day), now)
        assertTrue(favoriteNew > fresh)
        assertTrue(fresh > playedLongAgo)
        assertTrue(playedLongAgo > playedLastWeek)
        assertTrue(playedLastWeek > playedToday)
    }

    @Test fun smartShuffle_dropsMissingAndKeepsAll() {
        val tracks = listOf(track(1), track(2, missing = true), track(3), track(4))
        val result = smartShuffle(tracks, emptyMap(), emptySet(), now, Random(7))
        assertEquals(setOf("id1", "id3", "id4"), result.map { it.id }.toSet())
        assertEquals(3, result.size)
    }

    @Test fun radioWeight_prefersSameArtistThenAlbumAndGenre() {
        val seed = RadioItem("s", 1L, 10L, "Rock", 1995)
        val sameArtist = RadioItem("a", 1L, null, null, null)
        val sameAlbumAndGenre = RadioItem("b", 2L, 10L, "rock ", 1999)
        val unrelated = RadioItem("c", 3L, 30L, "Jazz", 2020)
        assertEquals(3.2, radioWeight(seed, sameArtist, false), 1e-9)
        assertEquals(0.2 + 2.0 + 2.0 + 1.0, radioWeight(seed, sameAlbumAndGenre, false), 1e-9)
        assertEquals(0.2, radioWeight(seed, unrelated, false), 1e-9)
        assertEquals(0.7, radioWeight(seed, unrelated, true), 1e-9)
    }

    @Test fun selectRadio_excludesSeed_noDuplicates_respectsSize() {
        val seed = RadioItem("s", 1L, null, null, null)
        val candidates = listOf(seed) + (1..30).map { RadioItem("c$it", 1L, null, null, null) } +
            RadioItem("c1", 1L, null, null, null)
        val ids = selectRadio(seed, candidates, emptySet(), 10, Random(3))
        assertEquals(10, ids.size)
        assertFalse("s" in ids)
        assertEquals(ids.size, ids.toSet().size)
    }
}
