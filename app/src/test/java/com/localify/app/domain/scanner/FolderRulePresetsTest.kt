package com.localify.app.domain.scanner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FolderRulePresetsTest {
    @Test fun allPresetPathsAreValidRules() {
        for (p in FolderRulePresets.ALL) {
            assertEquals(p.key, p.paths.size, p.rules().size)
            assertTrue(p.rules().all { it.path.endsWith("/") && it.path.isNotEmpty() })
        }
    }

    @Test fun keysAreUnique() {
        assertEquals(FolderRulePresets.ALL.size, FolderRulePresets.ALL.map { it.key }.toSet().size)
    }

    @Test fun downloadPresetCoversAudioAndVideo() {
        val r = FolderRulePresets.byKey("download")!!.rules().single()
        assertEquals(RuleScope.ALL, r.scope)
        assertTrue(FolderRuleMatcher.matches(r, "primary", "Download/Telegram/", MediaKind.AUDIO))
    }

    @Test fun recordingsPresetIsAudioOnly() {
        assertTrue(FolderRulePresets.byKey("recordings")!!.rules().all { it.scope == RuleScope.AUDIO })
    }

    @Test fun unknownKeyIsNull() {
        assertEquals(null, FolderRulePresets.byKey("tidak-ada"))
        assertNotNull(FolderRulePresets.byKey("chat"))
    }
}
