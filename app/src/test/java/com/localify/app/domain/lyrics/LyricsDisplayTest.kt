package com.localify.app.domain.lyrics

import org.junit.Assert.assertEquals
import org.junit.Test
import com.localify.app.domain.model.LyricLine

class LyricsDisplayTest {
    @Test
    fun align_defaultIsCenter() {
        assertEquals(LyricsAlign.CENTER, LyricsAlign.fromStored(null))
        assertEquals(LyricsAlign.CENTER, LyricsAlign.fromStored("sembarang"))
    }

    @Test
    fun align_roundTrip() {
        for (a in LyricsAlign.values()) assertEquals(a, LyricsAlign.fromStored(a.stored))
    }

    @Test
    fun offset_parseInvalidIsZero() {
        assertEquals(0L, LyricsTiming.parseOffset(null))
        assertEquals(0L, LyricsTiming.parseOffset("abc"))
        assertEquals(500L, LyricsTiming.parseOffset("500"))
        assertEquals(-300L, LyricsTiming.parseOffset("-300"))
    }

    @Test
    fun offset_isClamped() {
        assertEquals(30_000L, LyricsTiming.clampOffset(99_000L))
        assertEquals(-30_000L, LyricsTiming.clampOffset(-99_000L))
    }

    @Test
    fun effectivePosition_positiveOffsetDelaysLyrics() {
        assertEquals(4_500L, LyricsTiming.effectivePosition(5_000L, 500L))
        assertEquals(5_500L, LyricsTiming.effectivePosition(5_000L, -500L))
    }

    @Test
    fun seekTarget_addsOffsetAndNeverNegative() {
        assertEquals(10_500L, LyricsTiming.seekTarget(10_000L, 500L))
        assertEquals(0L, LyricsTiming.seekTarget(200L, -500L))
    }

    @Test
    fun formatOffset_readable() {
        assertEquals("0 dtk", LyricsTiming.formatOffset(0L))
        assertEquals("+0,5 dtk", LyricsTiming.formatOffset(500L))
        assertEquals("+0,1 dtk", LyricsTiming.formatOffset(100L))
        assertEquals("-1,2 dtk", LyricsTiming.formatOffset(-1_200L))
    }

    @Test
    fun activeLine_followsOffset() {
        val lines = listOf(LyricLine(1_000L, "a"), LyricLine(2_000L, "b"))
        assertEquals(1, currentLineIndex(lines, LyricsTiming.effectivePosition(2_100L, 0L)))
        assertEquals(0, currentLineIndex(lines, LyricsTiming.effectivePosition(2_100L, 500L)))
    }
}
class LyricsKaraokeTest {
    private fun w(vararg starts: Long) = starts.mapIndexed { i, s -> com.localify.app.domain.model.WordTiming(s, null, "w$i") }

    @org.junit.Test fun mode_defaultsToNormalAndParsesStored() {
        org.junit.Assert.assertEquals(LyricsMode.NORMAL, LyricsMode.fromStored(null))
        org.junit.Assert.assertEquals(LyricsMode.NORMAL, LyricsMode.fromStored("asing"))
        org.junit.Assert.assertEquals(LyricsMode.KARAOKE, LyricsMode.fromStored("karaoke"))
        org.junit.Assert.assertEquals("karaoke", LyricsMode.KARAOKE.stored)
    }

    @org.junit.Test fun activeWordIndex_followsPosition() {
        val words = w(1000, 1500, 2000)
        org.junit.Assert.assertEquals(-1, LyricsKaraoke.activeWordIndex(words, 500))
        org.junit.Assert.assertEquals(0, LyricsKaraoke.activeWordIndex(words, 1000))
        org.junit.Assert.assertEquals(1, LyricsKaraoke.activeWordIndex(words, 1999))
        org.junit.Assert.assertEquals(2, LyricsKaraoke.activeWordIndex(words, 99_000))
        org.junit.Assert.assertEquals(-1, LyricsKaraoke.activeWordIndex(emptyList(), 1000))
    }

    @org.junit.Test fun activeWordIndex_respectsOffsetViaEffectivePosition() {
        val words = w(1000, 2000)
        // Offset +500: lirik muncul lebih lambat, jadi pada posisi 1400 baru 900 efektif -> belum ada kata aktif.
        org.junit.Assert.assertEquals(-1, LyricsKaraoke.activeWordIndex(words, LyricsTiming.effectivePosition(1400, 500)))
        org.junit.Assert.assertEquals(0, LyricsKaraoke.activeWordIndex(words, LyricsTiming.effectivePosition(1600, 500)))
    }

    @org.junit.Test fun isAvailable_requiresSyncedAndWordTiming() {
        val line = com.localify.app.domain.model.LyricLine(0, "a b", w(0, 100))
        val plain = com.localify.app.domain.model.LyricLine(0, "a b")
        org.junit.Assert.assertTrue(LyricsKaraoke.isAvailable(com.localify.app.domain.model.LyricsDocument(listOf(line), isSynced = true)))
        org.junit.Assert.assertFalse(LyricsKaraoke.isAvailable(com.localify.app.domain.model.LyricsDocument(listOf(plain), isSynced = true)))
        org.junit.Assert.assertFalse(LyricsKaraoke.isAvailable(com.localify.app.domain.model.LyricsDocument(listOf(line), isSynced = false)))
        org.junit.Assert.assertFalse(LyricsKaraoke.isAvailable(null))
    }
}

class EstimatedWordsTest {
    private fun starts(l: List<com.localify.app.domain.model.WordTiming>?) = l!!.map { it.startMs }
    private fun texts(l: List<com.localify.app.domain.model.WordTiming>?) = l!!.map { it.text }

    @org.junit.Test fun smallKanaMergeWithPreviousKana() {
        org.junit.Assert.assertEquals(listOf("きょ", "う"), texts(EstimatedWords.estimate("きょう", 0, 1000)))
    }

    @org.junit.Test fun punctuationAttachesToPreviousUnit() {
        org.junit.Assert.assertEquals(listOf("あ、", "い"), texts(EstimatedWords.estimate("あ、い", 0, 1000)))
        org.junit.Assert.assertEquals(listOf("Hello,", " world!"), texts(EstimatedWords.estimate("Hello, world!", 0, 3000)))
    }

    @org.junit.Test fun kanjiGetsMoreTimeThanKana() {
        // 強(2) い(1) + unit terakhir +1 => bobot 2 : 2; rentang aktif 900 => awal い = 450
        val w = EstimatedWords.estimate("強い", 0, 1000)!!
        org.junit.Assert.assertEquals(listOf(0L, 450L), starts(w))
    }

    @org.junit.Test fun latinWordsWeighBySyllables() {
        // "Against" 2 suku kata, " go" 1 (+1 terakhir) + jeda spasi 0,5 pada kata pertama => 2,5 : 2
        val w = EstimatedWords.estimate("Against go", 0, 1000)!!
        org.junit.Assert.assertEquals(listOf("Against", " go"), texts(w))
        org.junit.Assert.assertEquals(listOf(0L, 500L), starts(w).map { (it / 100) * 100 })
    }

    @org.junit.Test fun spaceInCjkLineAddsPauseToPreviousUnit() {
        val without = EstimatedWords.estimate("きみと", 0, 1000)!!
        val with = EstimatedWords.estimate("きみ と", 0, 1000)!!
        // Dengan spasi, "み" mendapat jeda sehingga "と" mulai lebih lambat.
        org.junit.Assert.assertTrue(with[2].startMs > without[2].startMs)
    }

    @org.junit.Test fun lastUnitIsHeldLonger() {
        val w = EstimatedWords.estimate("あいう", 0, 1000)!!
        val firstTwo = w[1].startMs - w[0].startMs
        val last = w.last().endMs!! - w.last().startMs
        org.junit.Assert.assertTrue(last > firstTwo)
    }

    @org.junit.Test fun mixedLine_keepsText() {
        val w = EstimatedWords.estimate("So I guess 強くなるから", 0, 4000)!!
        org.junit.Assert.assertEquals("So I guess 強くなるから", w.joinToString("") { it.text })
    }

    @org.junit.Test fun longGap_isCappedSoInstrumentalBreakIsNotHighlighted() {
        val w = EstimatedWords.estimate("ab cd", 0, 60_000)!!
        org.junit.Assert.assertTrue(w.last().endMs!! <= EstimatedWords.MAX_SPAN_MS)
    }

    @org.junit.Test fun lastLine_usesDefaultSpan() {
        val w = EstimatedWords.estimate("ab cd", 1000, null)!!
        org.junit.Assert.assertEquals(1000L + (EstimatedWords.LAST_LINE_SPAN_MS * 0.9).toLong(), w.last().endMs)
    }

    @org.junit.Test fun invalidGapOrEmptyText_returnsNull() {
        org.junit.Assert.assertNull(EstimatedWords.estimate("ab", 1000, 1000))
        org.junit.Assert.assertNull(EstimatedWords.estimate("ab", 2000, 1000))
        org.junit.Assert.assertNull(EstimatedWords.estimate("   ", 0, 1000))
    }

    @org.junit.Test fun startsAreNonDecreasing_andFirstIsLineStart() {
        val w = EstimatedWords.estimate("one two three four five", 500, 5500)!!
        org.junit.Assert.assertEquals(starts(w).sorted(), starts(w))
        org.junit.Assert.assertEquals(500L, w.first().startMs)
    }

    @org.junit.Test fun canUse_forAnySyncedLyrics() {
        val line = com.localify.app.domain.model.LyricLine(0, "a")
        org.junit.Assert.assertTrue(LyricsKaraoke.canUse(com.localify.app.domain.model.LyricsDocument(listOf(line), isSynced = true)))
        org.junit.Assert.assertFalse(LyricsKaraoke.canUse(com.localify.app.domain.model.LyricsDocument(listOf(line), isSynced = false)))
        org.junit.Assert.assertFalse(LyricsKaraoke.canUse(null))
    }
}
