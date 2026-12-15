package com.localify.app.domain.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoFolderGrouperTest {
    private fun v(id: String, title: String, path: String?, volume: String? = "primary", missing: Boolean = false) =
        GroupableVideo(id, title, if (path == null) null else volume, path, missing)

    @Test fun groupsByDirectory() {
        val g = VideoFolderGrouper.group(listOf(v("1", "a", "movies/trip/"), v("2", "b", "movies/trip/"), v("3", "c", "movies/other/")))
        assertEquals(2, g.size)
        assertEquals(listOf("1", "2"), g.first { it.label == "Trip" }.videoIds)
        assertEquals("Movies/Trip · Penyimpanan internal", g.first { it.label == "Trip" }.subtitle)
    }

    @Test fun sameFolderNameOnDifferentVolumes_areSeparateGroups() {
        val g = VideoFolderGrouper.group(listOf(v("1", "a", "movies/", "primary"), v("2", "b", "movies/", "1a2b-3c4d")))
        assertEquals(2, g.size)
        assertTrue(g.any { it.subtitle.contains("Kartu SD (1a2b-3c4d)") })
    }

    @Test fun missingVideosAreNotCounted_emptyGroupHidden() {
        val g = VideoFolderGrouper.group(listOf(v("1", "a", "movies/x/", missing = true), v("2", "b", "movies/y/")))
        assertEquals(listOf("y"), g.map { it.label.lowercase() })
    }

    @Test fun videosWithoutLocation_goToLainnya_andSortLast() {
        val g = VideoFolderGrouper.group(listOf(v("1", "a", null), v("2", "b", "zzz/")))
        assertEquals(listOf("Zzz", "Lainnya"), g.map { it.label })
    }

    @Test fun rootFileWithEmptyPath_goesToLainnya() {
        val g = VideoFolderGrouper.group(listOf(v("1", "a", "")))
        assertEquals("Lainnya", g.single().label)
    }

    @Test fun filterByFolderName_showsWholeGroup() {
        val g = VideoFolderGrouper.group(listOf(v("1", "x", "movies/trip/"), v("2", "y", "movies/trip/")), "trip")
        assertEquals(2, g.single().count)
    }

    @Test fun filterByTitle_showsOnlyMatchingVideos_hidesEmptyGroups() {
        val vids = listOf(v("1", "liburan pantai", "movies/trip/"), v("2", "rapat", "movies/trip/"), v("3", "konser", "movies/live/"))
        val g = VideoFolderGrouper.group(vids, "pantai")
        assertEquals(1, g.size)
        assertEquals(listOf("1"), g.single().videoIds)
    }

    @Test fun sortIsCaseInsensitiveByLabel() {
        val g = VideoFolderGrouper.group(listOf(v("1", "a", "b/"), v("2", "b", "a/"), v("3", "c", "C/".lowercase())))
        assertEquals(listOf("A", "B", "C"), g.map { it.label })
    }

    @Test fun prettyPath() {
        assertEquals("Movies/My trip", VideoFolderGrouper.prettyPath("movies/my trip/"))
        assertEquals("", VideoFolderGrouper.prettyPath(""))
    }
}
