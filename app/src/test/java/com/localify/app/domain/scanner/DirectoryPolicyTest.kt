package com.localify.app.domain.scanner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DirectoryPolicyTest {
    @Test fun noMediaSkipsFolder() {
        assertEquals(DirectoryDecision.SKIP_NOMEDIA, DirectoryPolicy.decide(false, "Foto", listOf("a.mp3", ".nomedia")))
    }

    @Test fun noMediaIsCaseInsensitive() {
        assertTrue(DirectoryPolicy.hasNoMedia(listOf(".NoMedia")))
        assertFalse(DirectoryPolicy.hasNoMedia(listOf("nomedia", "a.nomedia.txt")))
    }

    @Test fun hiddenFolderIsSkipped() {
        assertEquals(DirectoryDecision.SKIP_HIDDEN, DirectoryPolicy.decide(false, ".thumbnails", listOf("a.mp3")))
    }

    @Test fun hiddenNameIsIgnoredForUserChosenRoot() {
        assertEquals(DirectoryDecision.SCAN, DirectoryPolicy.decide(true, ".musik", listOf("a.mp3")))
    }

    @Test fun noMediaStillAppliesToRoot() {
        assertEquals(DirectoryDecision.SKIP_NOMEDIA, DirectoryPolicy.decide(true, "Musik", listOf(".nomedia")))
    }

    @Test fun noMediaWinsOverHiddenName() {
        assertEquals(DirectoryDecision.SKIP_NOMEDIA, DirectoryPolicy.decide(false, ".x", listOf(".nomedia")))
    }

    @Test fun normalFolderIsScanned() {
        assertEquals(DirectoryDecision.SCAN, DirectoryPolicy.decide(false, "Rock", listOf("a.mp3", "b.lrc")))
    }

    // --- Saklar global "Sertakan Folder Tersembunyi dan .nomedia" ---

    @Test fun includeHiddenScansDotFolders() {
        assertEquals(DirectoryDecision.SCAN, DirectoryPolicy.decide(false, ".JAVB", listOf("a.mp4"), includeHidden = true))
        assertEquals(DirectoryDecision.SCAN, DirectoryPolicy.decide(false, ".NewJ", listOf("a.mp4"), includeHidden = true))
    }

    @Test fun includeHiddenScansNoMediaFoldersAndRoot() {
        assertEquals(DirectoryDecision.SCAN, DirectoryPolicy.decide(false, "Rock", listOf(".nomedia", "a.mp3"), includeHidden = true))
        assertEquals(DirectoryDecision.SCAN, DirectoryPolicy.decide(true, "Musik", listOf(".nomedia", "a.mp3"), includeHidden = true))
        assertEquals(DirectoryDecision.SCAN, DirectoryPolicy.decide(false, ".x", listOf(".NOMEDIA"), includeHidden = true))
    }

    @Test fun includeHiddenOffKeepsTheOldRulesExactly() {
        assertEquals(DirectoryDecision.SKIP_HIDDEN, DirectoryPolicy.decide(false, ".JAVB", listOf("a.mp4"), includeHidden = false))
        assertEquals(DirectoryDecision.SKIP_NOMEDIA, DirectoryPolicy.decide(false, "Rock", listOf(".nomedia"), includeHidden = false))
        // Bawaan (parameter tidak diberikan) = mati.
        assertEquals(DirectoryDecision.SKIP_HIDDEN, DirectoryPolicy.decide(false, ".JAVB", listOf("a.mp4")))
    }

    @Test fun shouldDescendFollowsTheToggle() {
        assertEquals(false, DirectoryPolicy.shouldDescend(".jb", includeHidden = false))
        assertEquals(true, DirectoryPolicy.shouldDescend(".jb", includeHidden = true))
        assertEquals(true, DirectoryPolicy.shouldDescend("Movies", includeHidden = false))
    }
}
