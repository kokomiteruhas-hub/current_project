package com.localify.app.domain.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeaturedFolderRulesTest {
    private val vol = "external_primary"
    private val key = "primary" // volume yang sudah dibakukan, seperti di pohon video

    @Test fun noRulesAllowsEverything() {
        assertTrue(FeaturedFolderRules.isVideoAllowed(emptySet(), vol, "DCIM/Camera/"))
        assertTrue(FeaturedFolderRules.isSongAllowed(emptySet(), 3L))
        assertTrue(FeaturedFolderRules.isSongAllowed(setOf("m|9"), null))
    }

    @Test fun blockedFolderBlocksItsFilesAndAllSubfolders() {
        val b = setOf(FeaturedFolderRules.videoKey(key, "dcim/"))
        assertFalse(FeaturedFolderRules.isVideoAllowed(b, vol, "DCIM/"))
        assertFalse(FeaturedFolderRules.isVideoAllowed(b, vol, "DCIM/Camera/"))
        assertFalse(FeaturedFolderRules.isVideoAllowed(b, vol, "dcim/camera/2024/"))
        assertTrue(FeaturedFolderRules.isVideoAllowed(b, vol, "Movies/"))
        assertTrue(FeaturedFolderRules.isVideoAllowed(b, "sd-card", "DCIM/"))
    }

    @Test fun siblingFolderIsUnaffected() {
        val b = setOf(FeaturedFolderRules.videoKey(key, "dcim/camera/"))
        assertTrue(FeaturedFolderRules.isVideoAllowed(b, vol, "DCIM/Screenshots/"))
        assertTrue(FeaturedFolderRules.isVideoAllowed(b, vol, "DCIM/"))
        assertFalse(FeaturedFolderRules.isVideoAllowed(b, vol, "DCIM/Camera/"))
    }

    @Test fun blockingWholeVolume() {
        val b = setOf(FeaturedFolderRules.videoKey(key, ""))
        assertFalse(FeaturedFolderRules.isVideoAllowed(b, vol, "Anything/Deep/"))
        assertTrue(FeaturedFolderRules.isVideoAllowed(b, "sd-card", "Anything/"))
    }

    @Test fun unknownLocationUsesOtherVolume() {
        val k = FeaturedFolderRules.videoKeyOf(null, null)
        assertFalse(FeaturedFolderRules.isVideoAllowed(setOf(k), null, null))
        assertTrue(FeaturedFolderRules.isVideoAllowed(setOf(k), vol, "DCIM/"))
    }

    @Test fun musicFolderRule() {
        val b = setOf(FeaturedFolderRules.musicKey(5))
        assertFalse(FeaturedFolderRules.isSongAllowed(b, 5L))
        assertTrue(FeaturedFolderRules.isSongAllowed(b, 6L))
    }

    @Test fun encodeDecodeAndToggle() {
        var s = emptySet<String>()
        s = FeaturedFolderRules.with(s, "m|1", false)
        s = FeaturedFolderRules.with(s, "v|a|b/", false)
        assertEquals(s, FeaturedFolderRules.decode(FeaturedFolderRules.encode(s)))
        s = FeaturedFolderRules.with(s, "m|1", true)
        assertEquals(setOf("v|a|b/"), s)
        assertEquals(emptySet<String>(), FeaturedFolderRules.decode(null))
    }

    @Test fun blockedByParentOnlyWhenAncestorBlocked() {
        val b = setOf(FeaturedFolderRules.videoKey(key, "dcim/"))
        assertTrue(FeaturedFolderRules.blockedByParent(b, key, "dcim/camera/"))
        assertFalse(FeaturedFolderRules.blockedByParent(b, key, "dcim/"))
        assertFalse(FeaturedFolderRules.blockedByParent(b, key, "movies/"))
    }
}
