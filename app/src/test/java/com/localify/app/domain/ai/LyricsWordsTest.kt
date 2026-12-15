package com.localify.app.domain.ai

import com.localify.app.domain.lyrics.LrcParser
import com.localify.app.domain.lyrics.LrcSerializer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class LyricsWordsTest {

    private fun tok(start: Long, end: Long, text: String) = RawToken(start, end, text.toByteArray(Charsets.UTF_8))
    private fun tokBytes(start: Long, end: Long, bytes: ByteArray) = RawToken(start, end, bytes)
    private fun seg(start: Long, end: Long, text: String, vararg tokens: RawToken) =
        RawSegment(start, end, text, tokens.toList())

    @Test fun latinWords_startWithSpace() {
        val s = seg(0, 700, " Hello world", tok(0, 300, " Hello"), tok(300, 700, " world"))
        val w = LyricsWords.build(s, "Hello world")!!
        assertEquals(listOf("Hello", " world"), w.map { it.text })
        assertEquals(listOf(0L, 300L), w.map { it.startMs })
        assertEquals(700L, w.last().endMs)
    }

    @Test fun subWordPiecesAndPunctuationAttach() {
        val s = seg(0, 520, " Against.", tok(0, 200, " Aga"), tok(200, 500, "inst"), tok(500, 520, "."))
        val w = LyricsWords.build(s, "Against.")!!
        assertEquals(listOf("Against."), w.map { it.text })
        assertEquals(0L, w[0].startMs)
        assertEquals(520L, w[0].endMs)
    }

    @Test fun japaneseCharacterSplitAcrossTokensIsMerged() {
        val a = "あ".toByteArray(Charsets.UTF_8)   // 3 byte
        val s = seg(
            0, 300, "あい",
            tokBytes(0, 100, a.copyOfRange(0, 2)),
            tokBytes(100, 200, a.copyOfRange(2, 3)),
            tok(200, 300, "い")
        )
        val w = LyricsWords.build(s, "あい")!!
        assertEquals(listOf("あ", "い"), w.map { it.text })
        assertEquals(listOf(0L, 200L), w.map { it.startMs })
    }

    @Test fun zeroLengthTokensAreAccepted() {
        val s = seg(0, 600, " one two", tok(0, 0, " one"), tok(300, 300, " two"), tok(600, 600, ""))
        val w = LyricsWords.build(s, "one two")!!
        assertEquals(listOf("one", " two"), w.map { it.text })
        assertEquals(listOf(0L, 300L), w.map { it.startMs })
    }

    @Test fun musicNotesAreDropped() {
        val s = seg(0, 600, "♪ la", tok(0, 100, " ♪"), tok(100, 600, " la"))
        val w = LyricsWords.build(s, "la")!!
        assertEquals(listOf("la"), w.map { it.text })
    }

    @Test fun rejected_whenStartsGoBackwards() {
        val s = seg(0, 700, " a b", tok(400, 500, " a"), tok(300, 700, " b"))
        assertNull(LyricsWords.build(s, "a b"))
    }

    @Test fun rejected_whenBytesNeverComplete() {
        val a = "あ".toByteArray(Charsets.UTF_8)
        val s = seg(0, 300, "x", tok(0, 100, "x"), tokBytes(100, 200, a.copyOfRange(0, 2)))
        assertNull(LyricsWords.build(s, "x"))
    }

    @Test fun rejected_whenTextDoesNotMatchLine() {
        val s = seg(0, 700, " Hello world", tok(0, 300, " Hello"), tok(300, 700, " world"))
        assertNull(LyricsWords.build(s, "Goodbye"))
    }

    @Test fun rejected_whenFarOutsideSegment() {
        val s = seg(10_000, 12_000, " a b", tok(0, 100, " a"), tok(100, 200, " b"))
        assertNull(LyricsWords.build(s, "a b"))
        val s2 = seg(0, 1_000, " a b", tok(0, 100, " a"), tok(5_000, 6_000, " b"))
        assertNull(LyricsWords.build(s2, "a b"))
    }

    @Test fun rejected_whenAllWordsShareOneStart() {
        val s = seg(0, 700, " a b c", tok(0, 0, " a"), tok(0, 0, " b"), tok(0, 700, " c"))
        assertNull(LyricsWords.build(s, "a b c"))
    }

    @Test fun rejected_whenNoTokens() {
        assertNull(LyricsWords.build(RawSegment(0, 500, "a"), "a"))
    }

    @Test fun postProcessor_attachesWordsOnlyWhenValid() {
        val good = seg(1000, 1700, " Hello world", tok(1000, 1300, " Hello"), tok(1300, 1700, " world"))
        val bad = seg(2000, 2700, " Bye now", tok(2400, 2500, " Bye"), tok(2300, 2700, " now"))
        val plain = RawSegment(3000, 3500, "No tokens")
        val doc = LyricsPostProcessor.toDocument(listOf(good, bad, plain))
        assertEquals(3, doc.lines.size)
        assertNotNull(doc.lines[0].words)
        assertNull(doc.lines[1].words)
        assertNull(doc.lines[2].words)
        assertEquals("Hello world", doc.lines[0].text)
        assertEquals(true, doc.hasWordTiming)
    }

    @Test fun roundTrip_throughLrcSerializerAndParser() {
        val s = seg(1000, 1700, " Hello world", tok(1000, 1300, " Hello"), tok(1300, 1700, " world"))
        val doc = LyricsPostProcessor.toDocument(listOf(s))
        val parsed = LrcParser.parse(LrcSerializer.serialize(doc))
        assertEquals(1, parsed.lines.size)
        assertEquals("Hello world", parsed.lines[0].text)
        assertEquals(listOf("Hello", " world"), parsed.lines[0].words!!.map { it.text })
        assertEquals(listOf(1000L, 1300L), parsed.lines[0].words!!.map { it.startMs })
    }

    @Test fun japanese_roundTripKeepsWordsAndText() {
        val s = seg(
            0, 900, "きみと",
            tok(0, 300, "き"), tok(300, 600, "み"), tok(600, 900, "と")
        )
        val doc = LyricsPostProcessor.toDocument(listOf(s))
        val parsed = LrcParser.parse(LrcSerializer.serialize(doc))
        assertEquals("きみと", parsed.lines[0].text)
        assertEquals(listOf("き", "み", "と"), parsed.lines[0].words!!.map { it.text })
    }
}
