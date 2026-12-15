package com.localify.app.domain.scanner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FolderPermissionTest {
    private val AV = RuleScope.ALL
    private fun deny(vol: String, path: String, scope: Int = AV) = FolderRuleMatcher.createRule(vol, path, scope, allowRoot = true)!!
    private fun allow(vol: String, path: String, scope: Int = AV) = FolderRuleMatcher.createRule(vol, path, scope, allowRoot = true, allow = true)!!
    private fun excluded(rules: List<FolderRule>, path: String, kind: MediaKind = MediaKind.AUDIO) = FolderRuleMatcher.isExcluded(rules, "external_primary", path, kind)

    @Test fun noRules_everythingAllowed_andNoRulesIsOldBehavior() {
        assertFalse(excluded(emptyList(), "Music/a/"))
        assertTrue(FolderPermission.isAllowed(emptyList(), "primary", "music", AV))
    }

    @Test fun denyRoot_childInheritsDeny_butChildCanOverrideAllow() {
        val rules = listOf(deny("primary", ""), allow("primary", "Music/Keep"))
        assertTrue(excluded(rules, "Download/"))
        assertTrue(excluded(rules, "Music/"))
        assertFalse(excluded(rules, "Music/Keep/"))
        assertFalse(excluded(rules, "Music/Keep/Sub/")) // turunan override mewarisi izinkan
    }

    @Test fun denyParent_allowChild_grandchildDenyAgain() {
        val rules = listOf(deny("primary", "Music"), allow("primary", "Music/A"), deny("primary", "Music/A/B"))
        assertTrue(excluded(rules, "Music/x/"))
        assertFalse(excluded(rules, "Music/A/"))
        assertTrue(excluded(rules, "Music/A/B/c/"))
    }

    @Test fun legacyDenyOnly_behavesAsBefore() {
        val rules = listOf(deny("primary", "Download"))
        assertTrue(excluded(rules, "Download/sub/"))
        assertFalse(excluded(rules, "Downloads/"))
    }

    @Test fun scopeSeparation_photoRuleDoesNotAffectAv_andViceVersa() {
        val rules = listOf(deny("primary", "DCIM", RuleScope.IMAGE))
        assertFalse(excluded(rules, "DCIM/Camera/")) // audio
        assertTrue(FolderRuleMatcher.isExcludedForScope(rules, "external_primary", "DCIM/Camera/", RuleScope.IMAGE))
        assertFalse(FolderRuleMatcher.isExcludedForScope(listOf(deny("primary", "DCIM")), "external_primary", "DCIM/Camera/", RuleScope.IMAGE))
    }

    @Test fun triState_checkedUncheckedIndeterminate() {
        val rules = listOf(deny("primary", "Music/Old"))
        assertEquals(TriState.CHECKED, FolderPermission.triState(rules, "primary", "Pictures", AV))
        assertEquals(TriState.INDETERMINATE, FolderPermission.triState(rules, "primary", "Music", AV))
        assertEquals(TriState.INDETERMINATE, FolderPermission.triState(rules, "primary", "", AV))
        assertEquals(TriState.UNCHECKED, FolderPermission.triState(rules, "primary", "Music/Old", AV))
    }

    @Test fun setFolder_childOverrideNotLockedByParent() {
        var rules = listOf(deny("primary", ""))
        val ch = FolderPermission.setFolder(rules, "primary", "Music/Keep", AV, true)
        rules = FolderPermission.apply(rules, AV, ch)
        assertFalse(excluded(rules, "Music/Keep/"))
        assertTrue(excluded(rules, "Music/Other/"))
    }

    @Test fun setFolder_sameAsInherited_removesExplicitRule() {
        var rules = listOf(deny("primary", "Music"), allow("primary", "Music/Keep"))
        rules = FolderPermission.apply(rules, AV, FolderPermission.setFolder(rules, "primary", "Music/Keep", AV, false))
        assertEquals(listOf("music/"), rules.map { it.path }) // override dihapus, mewarisi deny induk
    }

    @Test fun parentChange_keepsUnrelatedChildOverrides() {
        var rules = listOf(allow("primary", "Music/Keep"), deny("primary", "Video/Old"))
        rules = FolderPermission.apply(rules, AV, FolderPermission.setFolder(rules, "primary", "Music", AV, false))
        assertTrue(excluded(rules, "Music/x/"))
        assertFalse(excluded(rules, "Music/Keep/")) // override anak bertahan
        assertTrue(excluded(rules, "Video/Old/")) // aturan tak terkait bertahan
    }

    @Test fun selectAll_overridesDescendants_butNotUnrelated() {
        var rules = listOf(allow("primary", "Music/Keep"), deny("primary", "Music/B"), deny("primary", "Video/Old"))
        rules = FolderPermission.apply(rules, AV, FolderPermission.setSubtree(rules, "primary", "Music", AV, true))
        assertFalse(excluded(rules, "Music/B/"))
        assertFalse(excluded(rules, "Music/Keep/"))
        assertTrue(excluded(rules, "Video/Old/"))
        assertEquals(1, rules.size)
    }

    @Test fun otherScopeRules_neverTouched() {
        val photo = deny("primary", "DCIM", RuleScope.IMAGE)
        var rules = listOf(photo, deny("primary", "Music"))
        rules = FolderPermission.apply(rules, AV, FolderPermission.setSubtree(rules, "primary", "", AV, true))
        assertTrue(photo in rules)
    }

    @Test fun volumesIndependent_internalVsSdCard() {
        val rules = listOf(deny("primary", ""))
        assertTrue(FolderRuleMatcher.isExcluded(rules, "external_primary", "Music/", MediaKind.AUDIO))
        assertFalse(FolderRuleMatcher.isExcluded(rules, "1234-abcd", "Music/", MediaKind.AUDIO))
    }

    @Test fun pruning_notWhenAllowedChildInside_butWhenFullyDenied() {
        val denied = listOf(deny("primary", "Music"))
        assertTrue(FolderRuleMatcher.shouldPruneDirectory(denied, "primary", "Music/a"))
        val withAllow = denied + allow("primary", "Music/Keep")
        assertFalse(FolderRuleMatcher.shouldPruneDirectory(withAllow, "primary", "Music"))
        assertTrue(FolderRuleMatcher.shouldPruneDirectory(withAllow, "primary", "Music/other"))
        assertFalse(FolderRuleMatcher.shouldPruneDirectory(withAllow, "primary", "Music/Keep/x"))
    }

    @Test fun tree_ancestorsAndChildren() {
        val all = FolderPermission.withAncestors(listOf("Music/A/B", "Music/C", "DCIM/Camera"))
        assertEquals(listOf("dcim/", "music/"), FolderPermission.childrenOf(all, ""))
        assertEquals(listOf("music/a/", "music/c/"), FolderPermission.childrenOf(all, "music/"))
    }

    @Test fun fingerprint_changesWhenAllowAdded() {
        assertFalse(FolderRuleMatcher.fingerprint(listOf(deny("primary", "a"))) == FolderRuleMatcher.fingerprint(listOf(allow("primary", "a"))))
    }
}
