package com.localify.app.domain.feed

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class MediaFeedSettingsTest {
    private fun parse(vararg v: String?): MediaFeedSettings {
        fun a(i: Int) = v.getOrNull(i)
        return MediaFeedSettings.fromStored(a(0), a(1), a(2), a(3), a(4), a(5), a(6), a(7), a(8), a(9), a(10))
    }

    @Test fun defaultsWhenNothingStored() = assertEquals(MediaFeedSettings(), parse())

    @Test fun autoRefreshDefaultsOnAndParsesStoredOff() {
        assertEquals(true, parse().autoRefresh)
        assertFalse(MediaFeedSettings.fromStored(null, null, null, null, null, null, null, null, null, null, null, null, "0").autoRefresh)
    }

    @Test fun parsesStoredValues() {
        val s = parse("0", "0", "8", "0", "0", "0", "0", "0", "NEWEST", "0", "FULL_WIDTH")
        assertEquals(MediaFeedSettings(false, false, 8, false, false, false, false, false, FeedOrder.NEWEST, false, MiniPlayerLayout.FULL_WIDTH), s)
    }

    @Test fun invalidValuesFallBackAndSecondsClamp() {
        val s = parse("x", "x", "99", null, null, null, null, null, "zzz", null, "zzz")
        assertEquals(MediaFeedSettings(previewSeconds = FramePreview.MAX_SECONDS), s)
        assertEquals(FramePreview.MIN_SECONDS, parse(null, null, "1").previewSeconds)
    }

    @Test fun configFollowsContentFlags() {
        val c = MediaFeedSettings(community = false, music = false, shorts = false, randomPhotos = false, avoidDuplicates = false, order = FeedOrder.MIXED).config
        assertFalse(c.community); assertFalse(c.music); assertFalse(c.shortsMusic); assertFalse(c.shorts); assertFalse(c.randomPhotos); assertFalse(c.avoidDuplicates)
        assertEquals(FeedOrder.MIXED, c.order)
    }

    @Test fun displayOnlyChangesKeepSameConfig() =
        assertEquals(MediaFeedSettings().config, MediaFeedSettings(previewSeconds = 9, showFileInfo = false, miniLayout = MiniPlayerLayout.FULL_WIDTH, previewEnabled = false).config)
}
