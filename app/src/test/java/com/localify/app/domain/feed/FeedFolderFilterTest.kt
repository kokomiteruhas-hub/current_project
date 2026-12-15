package com.localify.app.domain.feed

import com.localify.app.domain.home.FeaturedFolderRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class FeedFolderFilterTest {
    private fun c(i: Int, rel: String?) = FeedVideoCandidate("v$i", 1920, 1080, 1000, i.toLong(), "external_primary", rel)
    private val blocked = setOf(FeaturedFolderRules.videoKey("external_primary", "Movies/A/"), FeaturedFolderRules.videoKey("external_primary", "Movies/B/Sub/"))

    @Test fun matchesTheUnmemoizedRuleForEveryItem() {
        val list = (0 until 500).map { c(it, "Movies/${listOf("A", "B", "C", "D")[it % 4]}/${listOf("Sub", "Other", "")[it % 3]}/") }
        val expected = list.filter { FeaturedFolderRules.isVideoAllowed(blocked, it.volumeName, it.relativePath) }
        assertEquals(expected, FeedFolderFilter.videos(list, blocked))
    }

    @Test fun emptyBlockedListReturnsTheSameListWithoutWork() {
        val list = (0 until 10).map { c(it, "Movies/A/") }
        assertSame(list, FeedFolderFilter.videos(list, emptySet()))
    }

    @Test fun nullPathsAreHandled() { assertEquals(2, FeedFolderFilter.videos(listOf(c(1, null), c(2, null)), blocked).size) }
}
