package com.localify.app.feature.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FolderLocTest {
    @Test fun rootAndNullAndGarbage_decodeToRoot() {
        assertEquals(FolderLoc.ROOT, FolderLoc.decode(null))
        assertEquals(FolderLoc.ROOT, FolderLoc.decode(""))
        assertEquals(FolderLoc.ROOT, FolderLoc.decode("tanpa-baris-baru"))
        assertTrue(FolderLoc.ROOT.isRoot)
        assertEquals(FolderLoc.ROOT, FolderLoc.decode(FolderLoc.ROOT.encode()))
    }

    @Test fun roundTrip_keepsVolumeAndPath() {
        val l = FolderLoc("external_primary", "movies/anime/")
        assertEquals(l, FolderLoc.decode(l.encode()))
        assertEquals(FolderLoc("other", ""), FolderLoc.decode(FolderLoc("other", "").encode()))
        assertEquals(FolderLoc("42", ""), FolderLoc.decode(FolderLoc("42", "").encode())) // id folder musik tab Folders
    }

    @Test fun mediaMode_parse() {
        assertEquals(MediaMode.ALL, MediaMode.of(null)); assertEquals(MediaMode.ALL, MediaMode.of("x"))
        assertEquals(MediaMode.FOLDERS, MediaMode.of("folders"))
    }
}
