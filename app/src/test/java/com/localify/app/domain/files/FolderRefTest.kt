package com.localify.app.domain.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FolderRefTest {
    @Test fun encodeDecodeRoundTrip() {
        val r = FolderRef("primary", "Movies/Anime")
        assertEquals(r, FolderRef.decode(r.encode()))
        assertNull(FolderRef.decode(null)); assertNull(FolderRef.decode("")); assertNull(FolderRef.decode("tanpa-pemisah"))
    }

    @Test fun mediaStoreVolumeAndRelativePath() {
        assertEquals(FolderRef("primary", "Movies/Sub"), FolderRef.fromMediaStore("external_primary", "Movies/Sub/"))
        assertEquals(FolderRef("1a2b-3c4d", "Music"), FolderRef.fromMediaStore("1A2B-3C4D", "Music/"))
        assertEquals(FolderRef("primary", ""), FolderRef.fromMediaStore(null, ""))
        assertNull(FolderRef.fromMediaStore("external_primary", null))
    }

    @Test fun parentOfDocumentId() {
        assertEquals(FolderRef("primary", "Music/a"), FolderRef.parentOfDocumentId("primary:Music/a/b.mp3"))
        assertEquals(FolderRef("primary", ""), FolderRef.parentOfDocumentId("primary:b.mp3"))
        assertEquals(FolderRef("1a2b-3c4d", "x"), FolderRef.parentOfDocumentId("1A2B-3C4D:x/y.mkv"))
        assertNull(FolderRef.parentOfDocumentId("tanpa-titik-dua")); assertNull(FolderRef.parentOfDocumentId(null))
    }

    @Test fun parentOfFilePath_picksLongestVolumeRoot() {
        val vols = mapOf("primary" to "/storage/emulated/0", "1a2b-3c4d" to "/storage/1A2B-3C4D")
        assertEquals(FolderRef("primary", "Download/lagu"), FolderRef.parentOfFilePath("/storage/emulated/0/Download/lagu/a.mp3", vols))
        assertEquals(FolderRef("1a2b-3c4d", ""), FolderRef.parentOfFilePath("/storage/1A2B-3C4D/a.mp3", vols))
        assertNull(FolderRef.parentOfFilePath("/data/x/a.mp3", vols))
    }

    @Test fun crumbsWithinRoot() {
        val r = FolderRef("primary", "Music/a/b")
        assertEquals(listOf("a" to "Music/a", "b" to "Music/a/b"), r.crumbsWithin("Music"))
        assertEquals(listOf("Music" to "Music", "a" to "Music/a", "b" to "Music/a/b"), r.crumbsWithin(""))
        assertEquals(emptyList<Pair<String, String>>(), r.crumbsWithin("Music/a/b"))
        assertNull(r.crumbsWithin("Movies"))
        assertNull(FolderRef("primary", "Musicfoo").crumbsWithin("Music"))
    }
}
