package com.localify.app.domain.scanner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaReconcileTest {
    private fun item(vol: String = "external_primary", path: String = "Movies/B/", name: String = "x.mp4", size: Long = 100, mod: Long = 5000, uri: String = "content://media/external/video/media/1") =
        DiscoveredMedia(MediaKind.VIDEO, SourceFlags.MEDIASTORE, vol, path, name, "video/mp4", size, mod, 1000L, uri, 1L)

    private fun known(key: String? = "primary|movies/a/x.mp4", path: String? = "movies/a/", title: String = "x", size: Long = 100, mod: Long = 5000) =
        KnownLocation("id1", "primary", path, key, title, size, mod)

    @Test fun movedFileUpdatesLocationKeyAndPristineTitleKeepsId() {
        val c = LocationRefresh.diff(known(), item())!!
        assertEquals("id1", c.id); assertEquals("movies/b/", c.relativePath); assertEquals("primary|movies/b/x.mp4", c.newKey); assertEquals("primary|movies/a/x.mp4", c.oldKey)
    }

    @Test fun renamedExternallyUpdatesTitleOnlyWhenNotCustomized() {
        val renamed = item(path = "Movies/A/", name = "y.mp4")
        assertEquals("y", LocationRefresh.diff(known(title = "x"), renamed)!!.title)
        assertNull(LocationRefresh.diff(known(title = "Judul Saya"), renamed)!!.title)
    }

    @Test fun unchangedReturnsNull() = assertNull(LocationRefresh.diff(known(), item(path = "Movies/A/")))

    @Test fun contentChangeOnlyFlagsContent() {
        val c = LocationRefresh.diff(known(), item(path = "Movies/A/", size = 999))!!
        assertTrue(c.contentChanged); assertNull(c.newKey)
    }

    @Test fun moveMatcherPairsOnlyUnique() {
        val pairs = MoveMatcher.match(
            listOf(MoveCandidate("old1", 10, 100), MoveCandidate("old2", 20, 200), MoveCandidate("old3", 20, 200)),
            listOf(MoveCandidate("new1", 10, 100), MoveCandidate("new2", 20, 200))
        )
        assertEquals(listOf("old1" to "new1"), pairs) // 20/200 ambigu di sisi hilang -> tidak digabung
    }

    @Test fun moveMatcherIgnoresMeaninglessAndAmbiguousFresh() {
        assertTrue(MoveMatcher.match(listOf(MoveCandidate("o", 0, 100)), listOf(MoveCandidate("n", 0, 100))).isEmpty())
        assertTrue(MoveMatcher.match(listOf(MoveCandidate("o", 5, 5)), listOf(MoveCandidate("n1", 5, 5), MoveCandidate("n2", 5, 5))).isEmpty())
    }

    @Test fun classifierSeparatesMissingFromDeniedAndTransient() {
        assertEquals(Availability.PRESENT, AvailabilityClassifier.classify(null))
        assertEquals(Availability.MISSING, AvailabilityClassifier.classify(java.io.FileNotFoundException()))
        assertEquals(Availability.DENIED, AvailabilityClassifier.classify(SecurityException()))
        assertEquals(Availability.TRANSIENT, AvailabilityClassifier.classify(java.io.IOException()))
        assertEquals(Availability.TRANSIENT, AvailabilityClassifier.classify(IllegalStateException()))
    }

    @Test fun plannerReportsMatchedRowsEvenWithoutFlagChange() {
        val k = KnownSong("id1", "content://media/external/video/media/1", "primary|movies/a/x.mp4", 1L, SourceFlags.MEDIASTORE, false)
        val plan = MediaStoreMergePlanner.plan(listOf(StoreItem(1L, "content://media/external/video/media/1", "primary|movies/b/x.mp4")), listOf(k), complete = true)
        assertTrue(plan.link.isEmpty()); assertEquals(listOf("id1" to "content://media/external/video/media/1"), plan.matched)
    }
}
