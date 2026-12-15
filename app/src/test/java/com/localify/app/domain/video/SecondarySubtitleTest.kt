package com.localify.app.domain.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SecondarySubtitleTest {
    @Test fun roundTrip() {
        assertEquals(SecondarySubtitle.Choice(subtitleId = 12), SecondarySubtitle.decode(SecondarySubtitle.encodeImported(12)))
        assertEquals(SecondarySubtitle.Choice(lyrics = true), SecondarySubtitle.decode(SecondarySubtitle.LYRICS))
    }

    @Test fun decode_badInputIsNull() {
        assertNull(SecondarySubtitle.decode(null)); assertNull(SecondarySubtitle.decode("")); assertNull(SecondarySubtitle.decode("id:x")); assertNull(SecondarySubtitle.decode("foo"))
    }

    @Test fun effective_hidesDuplicateOfPrimary() {
        assertNull(SecondarySubtitle.effective(SecondarySubtitle.Choice(subtitleId = 3), primarySubtitleId = 3, primaryIsLyrics = false))
        assertNull(SecondarySubtitle.effective(SecondarySubtitle.Choice(lyrics = true), primarySubtitleId = null, primaryIsLyrics = true))
        assertEquals(SecondarySubtitle.Choice(subtitleId = 4), SecondarySubtitle.effective(SecondarySubtitle.Choice(subtitleId = 4), 3, false))
        assertNull(SecondarySubtitle.effective(null, 3, false))
    }

    @Test fun stack_putsSecondaryAbovePrimary() {
        assertEquals(listOf("b" to true, "a" to false), SecondarySubtitle.stack(listOf("a"), listOf("b")))
        assertEquals(listOf("a" to false), SecondarySubtitle.stack(listOf("a"), emptyList()))
    }

    @Test fun settingKey_isPerMedia() = assertEquals("video_sub2:primary|music/a.mp4", SecondarySubtitle.settingKey("primary|music/a.mp4"))
}
