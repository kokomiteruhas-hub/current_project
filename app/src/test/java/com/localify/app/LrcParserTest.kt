package com.localify.app

import com.localify.app.domain.lyrics.LrcParser
import com.localify.app.domain.lyrics.currentLineIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LrcParserTest {
    @Test fun parsesBasicTimestamps() {
        val doc = LrcParser.parse("[00:12.50]Halo\n[00:20.00]Dunia")
        assertTrue(doc.isSynced)
        assertEquals(2, doc.lines.size)
        assertEquals(12_500L, doc.lines[0].timeMs)
        assertEquals("Halo", doc.lines[0].text)
        assertEquals(20_000L, doc.lines[1].timeMs)
    }

    @Test fun fractionIsDecimal() {
        val doc = LrcParser.parse("[00:01.5]a\n[00:02.05]b\n[00:03.123]c\n[00:04]d")
        assertEquals(listOf(1_500L, 2_050L, 3_123L, 4_000L), doc.lines.map { it.timeMs })
    }

    @Test fun multipleTimestampsPerLine_areSorted() {
        val doc = LrcParser.parse("[01:30.00][00:10.00]Chorus\n[00:50.00]Verse")
        assertEquals(listOf(10_000L, 50_000L, 90_000L), doc.lines.map { it.timeMs })
        assertEquals(listOf("Chorus", "Verse", "Chorus"), doc.lines.map { it.text })
    }

    @Test fun metadataIsIgnored_andOffsetApplied() {
        val doc = LrcParser.parse("\uFEFF[ti:Judul]\n[ar:Artis]\n[offset:+500]\n[00:10.00]Baris")
        assertEquals(1, doc.lines.size)
        assertEquals(9_500L, doc.lines[0].timeMs)
    }

    @Test fun wordTagsAreStripped() {
        val doc = LrcParser.parse("[00:05.00]<00:05.00>Ha<00:05.50>lo")
        assertEquals("Halo", doc.lines[0].text)
    }

    @Test fun plainTextIsNotSynced() {
        val doc = LrcParser.parse("baris satu\n\nbaris dua")
        assertFalse(doc.isSynced)
        assertEquals(listOf("baris satu", "baris dua"), doc.lines.map { it.text })
    }

    @Test fun emptyInput_givesNoLines() = assertTrue(LrcParser.parse("   \n").lines.isEmpty())

    @Test fun currentLineIndex_findsLastLineNotAfterPosition() {
        val lines = LrcParser.parse("[00:10.00]a\n[00:20.00]b\n[00:30.00]c").lines
        assertEquals(-1, currentLineIndex(lines, 5_000))
        assertEquals(0, currentLineIndex(lines, 10_000))
        assertEquals(1, currentLineIndex(lines, 25_000))
        assertEquals(2, currentLineIndex(lines, 999_000))
        assertEquals(-1, currentLineIndex(emptyList(), 1_000))
    }
}
