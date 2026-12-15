package com.localify.app.domain.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsPostProcessorTest {

    private fun seg(startMs: Long, text: String) = RawSegment(startMs, startMs + 1000, text)
    private fun texts(segs: List<RawSegment>) = LyricsPostProcessor.toDocument(segs).lines.map { it.text }

    @Test fun cleansWhitespaceAndMusicNotes() {
        val doc = LyricsPostProcessor.toDocument(listOf(seg(1000, "  Hello   world  "), seg(2000, "\u266A la la \u266A")))
        assertEquals(listOf("Hello world", "la la"), doc.lines.map { it.text })
        assertEquals(listOf(1000L, 2000L), doc.lines.map { it.timeMs })
        assertTrue(doc.isSynced)
    }

    @Test fun dropsKnownMarkersAndHallucinations() {
        val result = texts(listOf(
            seg(0, "[Music]"), seg(1000, "(Applause)"), seg(2000, "[BLANK_AUDIO]"),
            seg(3000, "Thanks for watching!"),
            seg(4000, "\u3054\u8996\u8074\u3042\u308a\u304c\u3068\u3046\u3054\u3056\u3044\u307e\u3057\u305f"),
            seg(5000, "Real line")
        ))
        assertEquals(listOf("Real line"), result)
    }

    @Test fun keepsBackingVocalsInParentheses() {
        assertEquals(listOf("(oh oh)"), texts(listOf(seg(0, "(oh oh)"))))
    }

    @Test fun limitsConsecutiveLoops() {
        val loop = (0 until 10).map { seg(it * 1000L, "Na na na") }
        assertEquals(3, texts(loop).size)
    }

    @Test fun allowsNonConsecutiveRepeats() {
        val chorus = (0 until 8).map { seg(it * 1000L, if (it % 2 == 0) "A line" else "B line") }
        assertEquals(8, texts(chorus).size)
    }

    @Test fun sortsAndClampsTimes() {
        val doc = LyricsPostProcessor.toDocument(listOf(seg(2000, "Line c"), seg(-500, "Line a"), seg(1000, "Line b")))
        assertEquals(listOf("Line a", "Line b", "Line c"), doc.lines.map { it.text })
        assertEquals(listOf(0L, 1000L, 2000L), doc.lines.map { it.timeMs })
    }

    @Test fun emptyAndSymbolOnlyInput_giveNoLines() {
        assertEquals(0, LyricsPostProcessor.toDocument(emptyList()).lines.size)
        assertEquals(0, texts(listOf(seg(0, "\u266A"), seg(1000, "..."), seg(2000, "   "))).size)
    }
}
