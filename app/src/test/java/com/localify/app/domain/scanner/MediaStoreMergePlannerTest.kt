package com.localify.app.domain.scanner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaStoreMergePlannerTest {
    private val saf = SourceFlags.SAF
    private val ms = SourceFlags.MEDIASTORE

    private fun item(id: Long, key: String?) = StoreItem(id, "content://media/external/audio/media/$id", key)
    private fun song(
        id: String, key: String?, uri: String = "saf://$id", flags: Int = saf,
        msId: Long? = null, missing: Boolean = false
    ) = KnownSong(id, uri, key, msId, flags, missing)

    @Test fun unmatchedItem_isAdded() {
        val plan = MediaStoreMergePlanner.plan(listOf(item(1, "primary|music/a.mp3")), emptyList(), true)
        assertEquals(listOf(1L), plan.toAdd.map { it.mediaStoreId })
        assertTrue(plan.link.isEmpty())
    }

    @Test fun sameKeyAsSafRow_isLinked_notDuplicated() {
        val plan = MediaStoreMergePlanner.plan(
            listOf(item(7, "primary|music/a.mp3")), listOf(song("s1", "primary|music/a.mp3")), true
        )
        assertTrue(plan.toAdd.isEmpty())
        val l = plan.link.single()
        assertEquals("s1", l.songId)
        assertEquals(7L, l.mediaStoreId)
        assertEquals(saf or ms, l.newFlags)
        assertEquals(false, l.restore)
    }

    @Test fun existingMediaStoreOnlyRow_matchedByUri() {
        val it1 = item(5, "primary|music/b.mp3")
        val plan = MediaStoreMergePlanner.plan(
            listOf(it1), listOf(song("m1", "primary|music/b.mp3", uri = it1.uri, flags = ms, msId = 5)), true
        )
        assertTrue(plan.toAdd.isEmpty())
        assertTrue("sudah sinkron, tidak perlu pembaruan", plan.link.isEmpty())
    }

    @Test fun itemWithoutKey_matchedOnlyByUri() {
        val it1 = item(9, null)
        val known = listOf(song("m9", null, uri = it1.uri, flags = ms, msId = 9))
        assertTrue(MediaStoreMergePlanner.plan(listOf(it1), known, true).toAdd.isEmpty())
        assertEquals(1, MediaStoreMergePlanner.plan(listOf(item(10, null)), known, true).toAdd.size)
    }

    @Test fun duplicateStoreEntriesForSameLocation_collapseToOne() {
        val plan = MediaStoreMergePlanner.plan(
            listOf(item(1, "primary|a.mp3"), item(2, "primary|a.mp3")), emptyList(), true
        )
        assertEquals(listOf(1L), plan.toAdd.map { it.mediaStoreId })
    }

    @Test fun mediaStoreOnlyRowThatWasMissing_isRestored() {
        val it1 = item(5, "primary|b.mp3")
        val plan = MediaStoreMergePlanner.plan(
            listOf(it1), listOf(song("m1", "primary|b.mp3", uri = it1.uri, flags = ms, msId = 5, missing = true)), true
        )
        assertEquals(true, plan.link.single().restore)
    }

    @Test fun safRowMissing_isNotRestoredByMediaStore() {
        val plan = MediaStoreMergePlanner.plan(
            listOf(item(3, "primary|c.mp3")), listOf(song("s", "primary|c.mp3", missing = true)), true
        )
        assertEquals(false, plan.link.single().restore)
    }

    @Test fun mediaStoreOnlyRowNoLongerSeen_isMarkedMissing() {
        val plan = MediaStoreMergePlanner.plan(emptyList(), listOf(song("m1", "k", flags = ms, msId = 1)), true)
        assertEquals(listOf("m1"), plan.markMissing)
    }

    @Test fun rowKnownToSafAndStore_notSeenInStore_onlyLosesStoreBit() {
        val plan = MediaStoreMergePlanner.plan(emptyList(), listOf(song("s", "k", flags = saf or ms, msId = 1)), true)
        assertTrue(plan.markMissing.isEmpty())
        assertEquals(saf, plan.dropVisibility.single().newFlags)
    }

    @Test fun safOnlyRow_isNeverTouchedWhenStoreDoesNotSeeIt() {
        val plan = MediaStoreMergePlanner.plan(emptyList(), listOf(song("s", "k")), true)
        assertTrue(plan.markMissing.isEmpty())
        assertTrue(plan.dropVisibility.isEmpty())
    }

    @Test fun incompleteEnumeration_marksNothing() {
        val known = listOf(song("m1", "k", flags = ms, msId = 1), song("s", "k2", flags = saf or ms))
        val plan = MediaStoreMergePlanner.plan(emptyList(), known, complete = false)
        assertTrue(plan.markMissing.isEmpty())
        assertTrue(plan.dropVisibility.isEmpty())
    }

    @Test fun alreadyMissingMediaStoreOnlyRow_isNotReported() {
        val plan = MediaStoreMergePlanner.plan(emptyList(), listOf(song("m1", "k", flags = ms, missing = true)), true)
        assertTrue(plan.markMissing.isEmpty())
    }

    @Test fun keyMatchPrefersNonMissingRow() {
        val plan = MediaStoreMergePlanner.plan(
            listOf(item(1, "k")),
            listOf(song("old", "k", uri = "saf://old", missing = true), song("live", "k", uri = "saf://live")),
            true
        )
        assertEquals("live", plan.link.single().songId)
    }

    @Test fun rowIsLinkedAtMostOnce() {
        val plan = MediaStoreMergePlanner.plan(
            listOf(item(1, "k"), item(2, "k2")), listOf(song("s", "k")), true
        )
        assertEquals(1, plan.link.size)
        assertEquals(listOf(2L), plan.toAdd.map { it.mediaStoreId })
    }
}
