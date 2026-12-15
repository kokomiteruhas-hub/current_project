package com.localify.app.domain.scanner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExclusionPlannerTest {
    private fun rule(path: String, scope: Int = RuleScope.ALL) = requireNotNull(FolderRuleMatcher.createRule(null, path, scope))
    private fun song(id: String, path: String?, excluded: Boolean = false, volume: String? = "primary") =
        LocatedSong(id, if (path == null) null else volume, path, excluded)

    @Test fun matchingSong_isExcluded() {
        val plan = ExclusionPlanner.plan(listOf(song("a", "download/x/"), song("b", "music/")), listOf(rule("download")))
        assertEquals(listOf("a"), plan.toExclude)
        assertTrue(plan.toRestore.isEmpty())
    }

    @Test fun ruleRemoved_songIsRestored() {
        val plan = ExclusionPlanner.plan(listOf(song("a", "download/", excluded = true)), emptyList())
        assertEquals(listOf("a"), plan.toRestore)
    }

    @Test fun ruleNarrowed_onlyNoLongerMatchingAreRestored() {
        val songs = listOf(song("a", "download/telegram/", excluded = true), song("b", "download/other/", excluded = true))
        val plan = ExclusionPlanner.plan(songs, listOf(rule("download/telegram")))
        assertEquals(listOf("b"), plan.toRestore)
        assertTrue(plan.toExclude.isEmpty())
    }

    @Test fun alreadyCorrectStates_produceNoChanges() {
        val songs = listOf(song("a", "download/", excluded = true), song("b", "music/"))
        val plan = ExclusionPlanner.plan(songs, listOf(rule("download")))
        assertTrue(plan.toExclude.isEmpty() && plan.toRestore.isEmpty())
    }

    @Test fun songWithoutLocation_isNeverExcluded() {
        val plan = ExclusionPlanner.plan(listOf(song("a", null)), listOf(rule("download")))
        assertTrue(plan.toExclude.isEmpty())
    }

    @Test fun videoOnlyRule_doesNotExcludeAudio() {
        val plan = ExclusionPlanner.plan(listOf(song("a", "movies/private/")), listOf(rule("movies/private", RuleScope.VIDEO)))
        assertTrue(plan.toExclude.isEmpty())
    }

    @Test fun countAffected_ignoresAlreadyExcluded() {
        val songs = listOf(song("a", "download/"), song("b", "download/x/"), song("c", "download/", excluded = true), song("d", "music/"))
        assertEquals(2, ExclusionPlanner.countAffected(songs, rule("download")))
    }
}
