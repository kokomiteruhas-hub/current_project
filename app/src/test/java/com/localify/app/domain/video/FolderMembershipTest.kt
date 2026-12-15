package com.localify.app.domain.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FolderMembershipTest {
    private val ext = "content://com.android.externalstorage.documents/tree/"
    private fun root(id: Long, tree: String) = FolderMembership.rootOf(id, ext + tree)!!

    @Test fun rootParsedFromTreeUri() {
        val r = root(1, "primary%3AMusic")
        assertEquals("primary", r.volume)
        assertEquals("music/", r.path)
    }

    @Test fun nestedTreePath_andSdCard() {
        assertEquals("movies/trip/", root(2, "primary%3AMovies%2FTrip").path)
        val sd = root(3, "1A2B-3C4D%3AFilm")
        assertEquals("1a2b-3c4d", sd.volume)
    }

    @Test fun volumeRootTree_hasEmptyPath() {
        assertEquals("", root(4, "primary%3A").path)
    }

    @Test fun treeUriWithDocumentSuffix_isStillParsed() {
        val r = FolderMembership.rootOf(5, ext + "primary%3AMusic/document/primary%3AMusic")!!
        assertEquals("music/", r.path)
    }

    @Test fun otherProvidersAndGarbage_haveNoRoot() {
        assertNull(FolderMembership.rootOf(1, "content://com.android.providers.downloads.documents/tree/downloads"))
        assertNull(FolderMembership.rootOf(1, "content://com.android.externalstorage.documents/tree/home%3ADocs"))
        assertNull(FolderMembership.rootOf(1, "bukan uri"))
    }

    @Test fun videoInsideRoot_resolvesToRoot() {
        val roots = listOf(root(1, "primary%3AMusic"), root(2, "primary%3ATest"))
        assertEquals(1L, FolderMembership.resolve("external_primary", "Music/Klip/", roots))
        assertEquals(1L, FolderMembership.resolve("primary", "music/", roots))
        assertNull(FolderMembership.resolve("primary", "movies/", roots))
    }

    @Test fun differentVolume_doesNotMatch() {
        assertNull(FolderMembership.resolve("1a2b-3c4d", "music/", listOf(root(1, "primary%3AMusic"))))
    }

    @Test fun sameNamePrefixDifferentFolder_doesNotMatch() {
        assertNull(FolderMembership.resolve("primary", "music2/", listOf(root(1, "primary%3AMusic"))))
    }

    @Test fun nestedRoots_deepestWins() {
        val roots = listOf(root(1, "primary%3AMusic"), root(2, "primary%3AMusic%2FRock"))
        assertEquals(2L, FolderMembership.resolve("primary", "music/rock/live/", roots))
        assertEquals(1L, FolderMembership.resolve("primary", "music/pop/", roots))
    }

    @Test fun volumeRootCoversEverythingOnThatVolume() {
        assertEquals(9L, FolderMembership.resolve("primary", "apa/saja/", listOf(root(9, "primary%3A"))))
    }

    @Test fun missingLocation_isNull() {
        assertNull(FolderMembership.resolve(null, "music/", listOf(root(1, "primary%3AMusic"))))
        assertNull(FolderMembership.resolve("primary", null, listOf(root(1, "primary%3AMusic"))))
    }
}
