package com.localify.app.domain.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoTreeTest {
    private fun v(id: String, path: String?, vol: String? = "primary") = TreeVideo(id, if (path == null) null else vol, path)

    private val videos = listOf(
        v("1", "movies/trip/"), v("2", "movies/trip/bali/"), v("3", "movies/"), v("4", "music/klip/"),
        v("5", "film/", "1a2b-3c4d"), v("6", null)
    )

    @Test fun rootLevel_listsVolumesWithCounts_otherLast() {
        val l = VideoTree.level(videos, null)
        assertEquals(listOf("Kartu SD (1a2b-3c4d)", "Penyimpanan internal", "Lainnya").sortedBy { it }.size, l.folders.size)
        assertEquals("Lainnya", l.folders.last().name)
        assertEquals(4, l.folders.first { it.volume == "primary" }.count)
        assertTrue(l.videoIds.isEmpty())
    }

    @Test fun volumeLevel_showsTopFoldersAndRootVideos() {
        val l = VideoTree.level(videos + v("7", "", "primary"), "primary", "")
        assertEquals(listOf("Movies", "Music"), l.folders.map { it.name })
        assertEquals(listOf("7"), l.videoIds)
        assertEquals(3, l.folders.first { it.name == "Movies" }.count)
    }

    @Test fun folderLevel_directVideosAndSubfolders() {
        val l = VideoTree.level(videos, "primary", "movies/")
        assertEquals(listOf("3"), l.videoIds)
        assertEquals(listOf("Trip"), l.folders.map { it.name })
        assertEquals("movies/trip/", l.folders.single().path)
        assertEquals(2, l.folders.single().count)
    }

    @Test fun deepestLevel_hasOnlyVideos() {
        val l = VideoTree.level(videos, "primary", "movies/trip/bali/")
        assertTrue(l.folders.isEmpty())
        assertEquals(listOf("2"), l.videoIds)
    }

    @Test fun otherVolume_listsUnknownLocationVideos() {
        val l = VideoTree.level(videos, VideoTree.OTHER, "")
        assertEquals(listOf("6"), l.videoIds)
    }

    @Test fun externalPrimaryIsTreatedAsPrimary() {
        val l = VideoTree.level(listOf(v("1", "movies/", "external_primary")), "primary", "")
        assertEquals(listOf("Movies"), l.folders.map { it.name })
    }

    @Test fun similarPrefixFoldersAreNotMerged() {
        val l = VideoTree.level(listOf(v("1", "music/"), v("2", "music2/")), "primary", "music/")
        assertEquals(listOf("1"), l.videoIds)
        assertTrue(l.folders.isEmpty())
    }

    @Test fun breadcrumb() {
        assertEquals(listOf("Video"), VideoTree.breadcrumb(null).map { it.label })
        val c = VideoTree.breadcrumb("primary", "movies/trip/")
        assertEquals(listOf("Video", "Penyimpanan internal", "Movies", "Trip"), c.map { it.label })
        assertEquals("movies/trip/", c.last().path)
        assertEquals("movies/", c[2].path)
    }

    @Test fun parent() {
        assertEquals("primary" to "movies/", VideoTree.parent("primary", "movies/trip/"))
        assertEquals("primary" to "", VideoTree.parent("primary", "movies/"))
        assertEquals(null to "", VideoTree.parent("primary", ""))
        assertNull(VideoTree.parent(null, ""))
    }
}
