package com.localify.app.domain.scanner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FileScanPolicyTest {
    private val vol = "01CA-D220"
    private fun allow(path: String) = FolderRule(null, path, RuleScope.ALL, path, allow = true)
    private fun exclude(path: String) = FolderRule(null, path, RuleScope.ALL, path, allow = false)
    private fun d(name: String, rel: String, nomedia: Boolean = false, hidden: Boolean = true, inherited: String? = null, rules: List<FolderRule> = emptyList(), root: Boolean = false) =
        FileScanPolicy.decide(root, name, nomedia, hidden, vol, rel, inherited, rules)

    @Test fun normalFoldersAreScannedLikeBefore() {
        val r = d("Movies", "movies/")
        assertTrue(r.descend); assertTrue(r.indexHere); assertEquals(null, r.specialPrefix)
        val off = FileScanPolicy.decide(false, "Movies", false, false, vol, "movies/", null, emptyList())
        assertTrue(off.descend && off.indexHere)
    }

    @Test fun hiddenFolderIsSkippedWhenToggleOff() {
        val r = FileScanPolicy.decide(false, ".jb", false, false, vol, ".jb/", null, listOf(allow(".jb/")))
        assertFalse(r.descend); assertFalse(r.indexHere)
    }

    @Test fun hiddenFolderIsOptInEvenWhenToggleOn() {
        val r = d(".jb", ".jb/")
        assertFalse(r.descend); assertFalse(r.indexHere); assertEquals(".jb/", r.specialPrefix)
    }

    @Test fun hiddenFolderWithExplicitAllowIsScanned() {
        val r = d(".jb", ".jb/", rules = listOf(allow(".jb/")))
        assertTrue(r.descend); assertTrue(r.indexHere)
    }

    @Test fun subfoldersOfAnAllowedHiddenFolderInheritTheAllowance() {
        val rules = listOf(allow(".jb/"))
        val child = d("sub", ".jb/sub/", inherited = ".jb/", rules = rules)
        assertTrue(child.descend); assertTrue(child.indexHere)
        val hiddenChild = d(".x", ".jb/.x/", inherited = ".jb/", rules = rules)
        assertTrue(hiddenChild.descend); assertTrue(hiddenChild.indexHere)
    }

    @Test fun explicitExcludeBelowAnAllowedHiddenFolderStillBlocksIndexing() {
        val rules = listOf(allow(".jb/"), exclude(".jb/sub/"))
        val child = d("sub", ".jb/sub/", inherited = ".jb/", rules = rules)
        assertTrue(child.descend); assertFalse(child.indexHere)
    }

    @Test fun noMediaFolderIsOptInToo() {
        val skipped = d("Cache", "movies/cache/", nomedia = true)
        assertFalse(skipped.descend)
        val allowed = d("Cache", "movies/cache/", nomedia = true, rules = listOf(allow("movies/cache/")))
        assertTrue(allowed.descend && allowed.indexHere)
        val off = FileScanPolicy.decide(false, "Cache", true, false, vol, "movies/cache/", null, listOf(allow("movies/cache/")))
        assertFalse(off.descend)
    }

    @Test fun anAllowedHiddenDescendantMakesItsHiddenParentTraversableButNotIndexed() {
        // Hanya anak (.jb/keep/) yang diizinkan: .jb dimasuki, tetapi berkas langsung di .jb tidak diindeks.
        val rules = listOf(allow(".jb/keep/"))
        val parent = d(".jb", ".jb/", rules = rules)
        assertTrue(parent.descend); assertFalse(parent.indexHere)
        val keep = d("keep", ".jb/keep/", inherited = ".jb/", rules = rules)
        assertTrue(keep.descend && keep.indexHere)
    }

    @Test fun rootNameIsNotJudgedButRootNoMediaIs() {
        val hiddenRoot = d(".music", ".music/", root = true)
        assertTrue(hiddenRoot.descend && hiddenRoot.indexHere)
        val nomediaRoot = d("Musik", "musik/", nomedia = true, root = true)
        assertFalse(nomediaRoot.descend)
    }

    @Test fun otherVolumeRulesDoNotApply() {
        val rules = listOf(FolderRule("primary", ".jb/", RuleScope.ALL, ".jb/", allow = true))
        assertFalse(d(".jb", ".jb/", rules = rules).descend)
    }
}
