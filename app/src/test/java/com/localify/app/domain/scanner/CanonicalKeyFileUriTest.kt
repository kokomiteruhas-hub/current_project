package com.localify.app.domain.scanner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Folder/berkas berbasis jalur file (izin "Akses semua berkas"): URI file:// dipetakan ke lokasi kanonik yang sama dengan MediaStore/SAF. */
class CanonicalKeyFileUriTest {
    @Test fun sdCardFileInHiddenFolder() {
        val loc = CanonicalKey.locationFromSafUri("file:///storage/01CA-D220/.jb/Video%20A.mp4")!!
        assertEquals("01ca-d220", loc.volume)
        assertEquals(".jb/", loc.relativePath)
        assertEquals("Video A.mp4", loc.displayName)
        assertEquals("01ca-d220|.jb/video a.mp4", loc.key)
    }

    @Test fun internalStorageMapsToPrimary() {
        val loc = CanonicalKey.locationFromSafUri("file:///storage/emulated/0/Movies/a.mp4")!!
        assertEquals("primary", loc.volume); assertEquals("movies/", loc.relativePath)
        assertEquals("primary|movies/a.mp4", CanonicalKey.locationFromSafUri("file:///sdcard/Movies/A.mp4")!!.key)
    }

    @Test fun sameLocationAsSafAndMediaStoreGivesSameKey() {
        val file = CanonicalKey.locationFromSafUri("file:///storage/01CA-D220/Movies/a.mp4")!!.key
        val saf = CanonicalKey.locationFromSafUri("content://com.android.externalstorage.documents/tree/01CA-D220%3AMovies/document/01CA-D220%3AMovies%2Fa.mp4")!!.key
        assertEquals(saf, file)
    }

    @Test fun plusAndPercentAreDecodedLiterally() {
        assertEquals("a+b c.mp4", CanonicalKey.locationFromSafUri("file:///storage/emulated/0/Music/a+b%20c.mp4")!!.displayName)
    }

    @Test fun folderRoots() {
        assertEquals("01ca-d220" to "", CanonicalKey.locationFromSafTreeUri("file:///storage/01CA-D220"))
        assertEquals("01ca-d220" to "", CanonicalKey.locationFromSafTreeUri("file:///storage/01CA-D220/"))
        assertEquals("primary" to "", CanonicalKey.locationFromSafTreeUri("file:///storage/emulated/0"))
        assertEquals("primary" to "movies/.jb/", CanonicalKey.locationFromSafTreeUri("file:///storage/emulated/0/Movies/.jb"))
        assertEquals("01ca-d220" to ".newj/", CanonicalKey.locationFromSafTreeUri("file:///storage/01CA-D220/.NewJ"))
    }

    @Test fun invalidInputs() {
        assertNull(CanonicalKey.locationFromSafUri("file:///data/user/0/x/a.mp4"))
        assertNull(CanonicalKey.locationFromSafUri("file:///storage/emulated/10/a.mp4"))
        assertNull(CanonicalKey.locationFromSafTreeUri("file:///data/local"))
        assertNull(CanonicalKey.locationFromSafTreeUri("file:///storage/emulated"))
        assertNull(CanonicalKey.locationFromSafUri("file:///storage/01CA-D220/../x/a.mp4"))
    }

    @Test fun membershipResolvesFileRoots() {
        val root = com.localify.app.domain.video.FolderMembership.rootOf(7, "file:///storage/01CA-D220")!!
        assertEquals(7L, com.localify.app.domain.video.FolderMembership.resolve("01CA-D220", ".jb/", listOf(root)))
    }
}
