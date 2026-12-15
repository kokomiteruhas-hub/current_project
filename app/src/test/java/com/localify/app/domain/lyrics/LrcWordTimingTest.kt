package com.localify.app.domain.lyrics

import com.localify.app.domain.model.LyricLine
import com.localify.app.domain.model.LyricsDocument
import com.localify.app.domain.model.WordTiming
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LrcWordTimingTest {

    @Test fun wordTags_areParsedWithTimesAndEndMarker() {
        val doc = LrcParser.parse("[00:12.30]<00:12.30>Hello <00:12.80>dark <00:13.20>world<00:13.90>")
        val line = doc.lines.single()
        assertEquals("Hello dark world", line.text)
        val words = line.words!!
        assertEquals(listOf("Hello ", "dark ", "world"), words.map { it.text })
        assertEquals(listOf(12300L, 12800L, 13200L), words.map { it.startMs })
        assertNull(words[0].endMs)
        assertEquals(13900L, words.last().endMs)
        assertTrue(doc.hasWordTiming)
    }

    @Test fun lineWithoutWordTags_hasNoWords() {
        val doc = LrcParser.parse("[00:01.00]biasa saja")
        assertNull(doc.lines.single().words)
        assertFalse(doc.hasWordTiming)
    }

    @Test fun headerTags_areKept_evenOnOneLine() {
        val doc = LrcParser.parse("[ti:Judul][ar:Artis]\n[00:01.00]a")
        assertEquals(mapOf("ti" to "Judul", "ar" to "Artis"), doc.header)
        assertEquals(1, doc.lines.size)
    }

    @Test fun offset_isAppliedToLinesAndWords_andRemembered() {
        val doc = LrcParser.parse("[offset:+500]\n[00:02.00]<00:02.00>x")
        assertEquals(500L, doc.offsetMs)
        assertEquals(1500L, doc.lines.single().timeMs)
        assertEquals(1500L, doc.lines.single().words!!.single().startMs)
    }

    @Test fun serialize_exactFormat() {
        val doc = LyricsDocument(listOf(LyricLine(12300L, "Hi")), isSynced = true, header = mapOf("ti" to "T"))
        assertEquals("[ti:T]\n[00:12.300]Hi\n", LrcSerializer.serialize(doc))
    }

    @Test fun serialize_unsyncedDocument_writesPlainLines() {
        val doc = LyricsDocument(listOf(LyricLine(0L, "satu"), LyricLine(0L, "dua")), isSynced = false)
        assertEquals("satu\ndua\n", LrcSerializer.serialize(doc))
        assertEquals(doc, LrcParser.parse(LrcSerializer.serialize(doc)))
    }

    @Test fun roundTrip_parseSerializeParse_isStable() {
        val inputs = listOf(
            "[00:12.30]<00:12.30>Hello <00:12.80>dark <00:13.20>world<00:13.90>\n[00:15.00]baris biasa",
            "[ti:Judul][ar:Artis]\n[offset:-250]\n[00:05.50]<00:05.50>a <00:06.00>b",
            "\uFEFF[ti:Bom]\r\n[00:01.00]<00:01.00>a <00:01.50>b\r\n[00:02.00]c\r\n",
            "[00:10.00][00:30.00]<00:10.00>ulang <00:10.40>reff",
            "[00:01.00]<00:01.00>\u4eca<00:01.30>\u65e5",
            "[00:03.00]\n[00:04.00]setelah jeda instrumental",
            "[00:01.00] <00:01.00> spasi <00:01.20>depan",
            "[ti:Teks][ar:Biasa]\nbaris satu\nbaris dua",
            "[00:01.00]teks sebelum <00:01.20>tag"
        )
        for (x in inputs) {
            val once = LrcParser.parse(x)
            val twice = LrcParser.parse(LrcSerializer.serialize(once))
            assertEquals("round-trip gagal untuk: " + x, once, twice)
        }
    }

    @Test fun aiStyleDocument_survivesSerialization() {
        val doc = LyricsDocument(
            lines = listOf(
                LyricLine(
                    1000L, "Halo dunia",
                    listOf(WordTiming(1000L, null, "Halo "), WordTiming(1500L, 2000L, "dunia"))
                ),
                LyricLine(3000L, "baris tanpa kata")
            ),
            isSynced = true
        )
        assertEquals(doc, LrcParser.parse(LrcSerializer.serialize(doc)))
    }
}
