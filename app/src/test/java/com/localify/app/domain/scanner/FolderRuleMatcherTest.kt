package com.localify.app.domain.scanner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FolderRuleMatcherTest {
    private fun rule(path: String, scope: Int, volume: String? = null) =
        requireNotNull(FolderRuleMatcher.createRule(volume, path, scope))

    @Test fun createRule_normalizesPath() {
        val r = rule("Music/Recordings", RuleScope.AUDIO)
        assertEquals("music/recordings/", r.path)
        assertNull(r.volume)
        assertEquals("Music/Recordings", r.label)
    }

    @Test fun createRule_rejectsRootUnlessConfirmed() {
        assertNull(FolderRuleMatcher.createRule(null, "", RuleScope.ALL))
        assertNull(FolderRuleMatcher.createRule(null, "/", RuleScope.ALL))
        assertNotNull(FolderRuleMatcher.createRule(null, "", RuleScope.ALL, allowRoot = true))
    }

    @Test fun createRule_rejectsParentSegmentsAndBadScope() {
        assertNull(FolderRuleMatcher.createRule(null, "../x", RuleScope.ALL))
        assertNull(FolderRuleMatcher.createRule(null, "download", 0))
        assertNull(FolderRuleMatcher.createRule(null, "download", 8)) // 4 = foto (sah sejak izin folder foto)
    }

    @Test fun createRule_normalizesVolume() {
        assertEquals("primary", rule("download", RuleScope.ALL, "external_primary").volume)
        assertNull(FolderRuleMatcher.createRule("  ", "download", RuleScope.ALL))
    }

    @Test fun subfoldersAreCovered() {
        val r = rule("download", RuleScope.ALL)
        assertTrue(FolderRuleMatcher.matches(r, "primary", "Download/", MediaKind.AUDIO))
        assertTrue(FolderRuleMatcher.matches(r, "primary", "Download/Telegram/Audio", MediaKind.VIDEO))
    }

    @Test fun matchesOnSegmentBoundaryOnly() {
        val r = rule("music/rec", RuleScope.AUDIO)
        assertTrue(FolderRuleMatcher.matches(r, "primary", "music/rec/sub/", MediaKind.AUDIO))
        assertFalse(FolderRuleMatcher.matches(r, "primary", "music/records/", MediaKind.AUDIO))
        assertFalse(FolderRuleMatcher.matches(r, "primary", "music/", MediaKind.AUDIO))
    }

    @Test fun scopeSeparatesAudioAndVideo() {
        val audioOnly = rule("music/recordings", RuleScope.AUDIO)
        val videoOnly = rule("movies/private", RuleScope.VIDEO)
        assertTrue(FolderRuleMatcher.matches(audioOnly, "primary", "music/recordings/", MediaKind.AUDIO))
        assertFalse(FolderRuleMatcher.matches(audioOnly, "primary", "music/recordings/", MediaKind.VIDEO))
        assertTrue(FolderRuleMatcher.matches(videoOnly, "primary", "movies/private/", MediaKind.VIDEO))
        assertFalse(FolderRuleMatcher.matches(videoOnly, "primary", "movies/private/", MediaKind.AUDIO))
    }

    @Test fun volumeRestrictsRule() {
        val r = rule("download", RuleScope.ALL, "primary")
        assertTrue(FolderRuleMatcher.matches(r, "external_primary", "download/", MediaKind.AUDIO))
        assertFalse(FolderRuleMatcher.matches(r, "1a2b-3c4d", "download/", MediaKind.AUDIO))
        assertFalse(FolderRuleMatcher.matches(r, null, "download/", MediaKind.AUDIO))
    }

    @Test fun nullVolumeRuleAppliesToEveryVolume() {
        val r = rule("download", RuleScope.ALL)
        assertTrue(FolderRuleMatcher.matches(r, "1a2b-3c4d", "download/", MediaKind.AUDIO))
    }

    @Test fun caseIsIgnored() {
        val r = rule("DOWNLOAD", RuleScope.ALL)
        assertTrue(FolderRuleMatcher.matches(r, "primary", "dOwNlOaD/x", MediaKind.AUDIO))
    }

    @Test fun invalidFilePathNeverMatches() {
        val r = rule("download", RuleScope.ALL)
        assertFalse(FolderRuleMatcher.matches(r, "primary", "../download/", MediaKind.AUDIO))
        assertFalse(FolderRuleMatcher.matches(r, "primary", null, MediaKind.AUDIO))
    }

    @Test fun rootRuleExcludesEverythingOnItsVolume() {
        val r = requireNotNull(FolderRuleMatcher.createRule("primary", "", RuleScope.ALL, allowRoot = true))
        assertTrue(FolderRuleMatcher.matches(r, "primary", "music/", MediaKind.AUDIO))
        assertTrue(FolderRuleMatcher.matches(r, "primary", "", MediaKind.VIDEO))
        assertFalse(FolderRuleMatcher.matches(r, "1a2b-3c4d", "music/", MediaKind.AUDIO))
    }

    @Test fun userExamples() {
        val rules = listOf(
            rule("Download", RuleScope.ALL),
            rule("Music/Recordings", RuleScope.AUDIO),
            rule("Movies/Private", RuleScope.VIDEO)
        )
        assertTrue(FolderRuleMatcher.isExcluded(rules, "primary", "Download/", MediaKind.AUDIO))
        assertTrue(FolderRuleMatcher.isExcluded(rules, "primary", "Music/Recordings/Memo", MediaKind.AUDIO))
        assertFalse(FolderRuleMatcher.isExcluded(rules, "primary", "Music/Recordings/Memo", MediaKind.VIDEO))
        assertTrue(FolderRuleMatcher.isExcluded(rules, "primary", "Movies/Private/", MediaKind.VIDEO))
        assertFalse(FolderRuleMatcher.isExcluded(rules, "primary", "Movies/Private/", MediaKind.AUDIO))
        assertFalse(FolderRuleMatcher.isExcluded(rules, "primary", "Music/Rock/", MediaKind.AUDIO))
    }

    @Test fun emptyRulesExcludeNothing() {
        assertFalse(FolderRuleMatcher.isExcluded(emptyList(), "primary", "download/", MediaKind.AUDIO))
    }

    @Test fun isExcluded_discoveredMedia() {
        val rules = listOf(rule("download", RuleScope.ALL))
        val m = DiscoveredMedia(
            MediaKind.AUDIO, SourceFlags.SAF, "primary", "Download/", "a.mp3", "audio/mpeg", 1, 1, 1, "content://x"
        )
        assertTrue(FolderRuleMatcher.isExcluded(rules, m))
    }

    @Test fun prune_onlyForAllScopeRules() {
        val rules = listOf(rule("download", RuleScope.ALL), rule("music/recordings", RuleScope.AUDIO))
        assertTrue(FolderRuleMatcher.shouldPruneDirectory(rules, "primary", "download/telegram/"))
        assertFalse(FolderRuleMatcher.shouldPruneDirectory(rules, "primary", "music/recordings/"))
        assertFalse(FolderRuleMatcher.shouldPruneDirectory(rules, "primary", "music/"))
        assertFalse(FolderRuleMatcher.shouldPruneDirectory(rules, "primary", "downloads/"))
    }

    @Test fun prune_doesNotPruneParentOfDeeperRule() {
        val rules = listOf(rule("music/private", RuleScope.ALL))
        assertFalse(FolderRuleMatcher.shouldPruneDirectory(rules, "primary", "music/"))
        assertTrue(FolderRuleMatcher.shouldPruneDirectory(rules, "primary", "music/private/x/"))
    }

    @Test fun fingerprint_ignoresOrderAndLabel() {
        val a = FolderRuleMatcher.createRule(null, "download", RuleScope.ALL, "Unduhan")!!
        val b = FolderRuleMatcher.createRule(null, "music/rec", RuleScope.AUDIO)!!
        val one = FolderRuleMatcher.fingerprint(listOf(a, b))
        val two = FolderRuleMatcher.fingerprint(listOf(b, a.copy(label = "lain")))
        assertEquals(one, two)
    }

    @Test fun fingerprint_changesWhenRuleChanges() {
        val a = rule("download", RuleScope.ALL)
        assertTrue(
            FolderRuleMatcher.fingerprint(listOf(a)) != FolderRuleMatcher.fingerprint(listOf(a.copy(scope = RuleScope.AUDIO)))
        )
        assertTrue(FolderRuleMatcher.fingerprint(emptyList()) != FolderRuleMatcher.fingerprint(listOf(a)))
    }
}
