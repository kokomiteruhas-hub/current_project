package com.localify.app.domain.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThumbnailPrunePlannerTest {
    private fun f(id: String, size: Long, used: Long) = ThumbFile(id, size, used)

    @Test fun orphansAreDeleted() {
        val out = ThumbnailPrunePlanner.plan(listOf(f("a", 10, 1), f("gone", 10, 2)), setOf("a"), 1000)
        assertEquals(listOf("gone"), out)
    }

    @Test fun underLimit_keepsValid() {
        assertTrue(ThumbnailPrunePlanner.plan(listOf(f("a", 10, 1), f("b", 10, 2)), setOf("a", "b"), 100).isEmpty())
    }

    @Test fun overLimit_deletesOldestFirstUntilUnderLimit() {
        val files = listOf(f("old", 60, 1), f("mid", 60, 2), f("new", 60, 3))
        val out = ThumbnailPrunePlanner.plan(files, setOf("old", "mid", "new"), 100)
        assertEquals(listOf("old", "mid"), out)
    }

    @Test fun orphansDoNotCountTowardLimit() {
        val files = listOf(f("a", 90, 1), f("x", 500, 2))
        assertEquals(listOf("x"), ThumbnailPrunePlanner.plan(files, setOf("a"), 100))
    }

    @Test fun emptyInput() {
        assertTrue(ThumbnailPrunePlanner.plan(emptyList(), emptySet()).isEmpty())
    }
}
