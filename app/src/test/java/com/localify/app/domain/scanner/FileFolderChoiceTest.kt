package com.localify.app.domain.scanner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FileFolderChoiceTest {
    private val vol = "01ca-d220"
    private val sdRoot = FileRoot(1, vol, "")
    private fun allow(path: String) = FolderRule(vol, path, RuleScope.ALL, path, allow = true)
    private fun exclude(path: String) = FolderRule(vol, path, RuleScope.ALL, path, allow = false)
    private fun check(rel: String, roots: List<FileRoot> = listOf(sdRoot), rules: List<FolderRule> = emptyList(), hidden: Boolean = true, nomedia: Boolean = false) =
        FileFolderChoice.check(roots, rules, hidden, vol, rel, nomedia)

    @Test fun normalFolderUnderARootIsCheckedByDefault() { assertEquals(FolderCheck.CHECKED, check("movies/")) }

    @Test fun folderOutsideAnyRootIsUnchecked() { assertEquals(FolderCheck.UNCHECKED, check("movies/", roots = emptyList())) }

    @Test fun ancestorOfARootIsPartial() { assertEquals(FolderCheck.PARTIAL, check("movies/", roots = listOf(FileRoot(2, vol, "movies/.javb/")))) }

    @Test fun hiddenFolderIsUncheckedUntilExplicitlyAllowed() {
        assertEquals(FolderCheck.UNCHECKED, check(".jb/"))
        assertEquals(FolderCheck.CHECKED, check(".jb/", rules = listOf(allow(".jb/"))))
        assertEquals(FolderCheck.UNCHECKED, check(".jb/", rules = listOf(allow(".jb/")), hidden = false))
    }

    @Test fun excludedNormalFolderIsUnchecked() { assertEquals(FolderCheck.UNCHECKED, check("download/", rules = listOf(exclude("download/")))) }

    @Test fun nomediaFolderIsOptInToo() {
        assertEquals(FolderCheck.UNCHECKED, check("cache/", nomedia = true))
        assertEquals(FolderCheck.CHECKED, check("cache/", nomedia = true, rules = listOf(allow("cache/"))))
    }

    @Test fun checkingAFolderOutsideRootsRegistersANewRoot() {
        val t = FileFolderChoice.toggle(emptyList(), emptyList(), vol, ".jb/", hasNoMedia = false, makeChecked = true)
        assertTrue(t.newRoot); assertTrue(t.change.insert.isEmpty()); assertFalse(t.needsHidden) // nama akar tidak dinilai
        val nm = FileFolderChoice.toggle(emptyList(), emptyList(), vol, "cache/", hasNoMedia = true, makeChecked = true)
        assertTrue(nm.newRoot); assertEquals(1, nm.change.insert.size); assertTrue(nm.change.insert[0].allow); assertTrue(nm.needsHidden)
    }

    @Test fun checkingAHiddenFolderUnderARootWritesAnExplicitAllowRule() {
        val t = FileFolderChoice.toggle(listOf(sdRoot), emptyList(), vol, ".jb/", false, true)
        assertFalse(t.newRoot); assertTrue(t.needsHidden)
        assertEquals(1, t.change.insert.size); assertEquals(".jb/", t.change.insert[0].path); assertTrue(t.change.insert[0].allow)
    }

    @Test fun uncheckingAnAllowedHiddenFolderExcludesTheSubtree() {
        val rules = listOf(allow(".jb/"), allow(".jb/keep/"))
        val t = FileFolderChoice.toggle(listOf(sdRoot), rules, vol, ".jb/", false, false)
        assertEquals(1, t.change.insert.size); assertFalse(t.change.insert[0].allow)
        assertTrue(t.change.deleteKeys.isNotEmpty()) // aturan di dalamnya dibuang
    }

    @Test fun checkingAnExcludedNormalFolderRemovesTheExclusion() {
        val rules = listOf(exclude("download/"))
        val t = FileFolderChoice.toggle(listOf(sdRoot), rules, vol, "download/", false, true)
        assertTrue(t.change.insert.isEmpty()); assertEquals(1, t.change.deleteKeys.size)
    }

    @Test fun uncheckingOutsideRootsDoesNothing() {
        val t = FileFolderChoice.toggle(emptyList(), emptyList(), vol, "movies/", false, false)
        assertFalse(t.newRoot); assertTrue(t.change.insert.isEmpty()); assertTrue(t.change.deleteKeys.isEmpty())
    }

    @Test fun specialPrefixIgnoresTheRootName() {
        assertNull(FileFolderChoice.specialPrefix(".jb/", ".jb/sub/", false))
        assertEquals(".jb/.x/", FileFolderChoice.specialPrefix(".jb/", ".jb/.x/y/", false))
        assertEquals("movies/.javb/", FileFolderChoice.specialPrefix("", "movies/.javb/part/", false))
    }
}
