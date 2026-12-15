package com.localify.app.domain.lyrics

import com.localify.app.domain.model.WordTiming
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RomajiWordsTest {
    private fun w(vararg parts: Pair<Long, String>) = parts.map { WordTiming(it.first, null, it.second) }
    private val rom: (String) -> String = { Romanizer.romanize(it, KanjiReadings) }

    @Test fun kana_eachCharacterGetsItsRomaji_andJoinsToTheFullRomaji() {
        val words = w(0L to "き", 300L to "み", 600L to "と")
        val out = RomajiWords.map(words, rom)!!
        assertEquals(listOf("ki", "mi", "to"), out.map { it.text })
        assertEquals(listOf(0L, 300L, 600L), out.map { it.startMs })
        assertEquals("kimito", out.joinToString("") { it.text })
    }

    @Test fun smallKana_stayWithTheirBase() {
        val words = w(0L to "きょ", 200L to "う")
        val out = RomajiWords.map(words, rom)!!
        assertEquals(listOf("kyo", "u"), out.map { it.text })
    }

    @Test fun kanji_boundariesFollowTheReading() {
        // 傷つく -> kizutsuku: 傷 = kizu, つ = tsu, く = ku.
        val words = w(0L to "傷", 200L to "つ", 400L to "く")
        val out = RomajiWords.map(words, rom)!!
        assertEquals(listOf("kizu", "tsu", "ku"), out.map { it.text })
    }

    @Test fun latinWords_keepTheirLeadingSpace() {
        val words = w(0L to "So", 300L to " I", 500L to " guess")
        val out = RomajiWords.map(words, rom)!!
        assertEquals(listOf("So", " I", " guess"), out.map { it.text })
    }

    @Test fun hangul_syllablesGetTheirRomaji() {
        val words = w(0L to "사", 200L to "랑", 400L to "해")
        val out = RomajiWords.map(words, rom)!!
        assertEquals("saranghae", out.joinToString("") { it.text })
        assertEquals(3, out.size)
    }

    @Test fun particleWaAtTheEnd_isStillCoveredWhenThePrefixChanges() {
        // "みらいは" -> "mirai wa"; awalan "みらい" = "mirai" sehingga は mendapat " wa".
        val words = w(0L to "みらい", 500L to "は")
        val out = RomajiWords.map(words, rom)!!
        assertEquals("mirai wa", out.joinToString("") { it.text })
        assertEquals(listOf(0L, 500L), out.map { it.startMs })
    }

    @Test fun concatenation_alwaysEqualsTheWholeRomaji() {
        val words = w(0L to "譲", 100L to "れ", 200L to "な", 300L to "い", 400L to "理", 500L to "想", 600L to "を")
        val whole = words.joinToString("") { it.text }
        val out = RomajiWords.map(words, rom)!!
        assertEquals(rom(whole).trimStart(), out.joinToString("") { it.text })
    }

    @Test fun startTimesNeverGoBackwards() {
        val words = w(0L to "あ", 100L to "い", 200L to "う", 300L to "え")
        val starts = RomajiWords.map(words, rom)!!.map { it.startMs }
        assertEquals(starts.sorted(), starts)
    }

    @Test fun emptyOrBlank_returnsNull() {
        assertNull(RomajiWords.map(emptyList(), rom))
        assertNull(RomajiWords.map(w(0L to "  "), rom))
    }

    @Test fun wordsWithEmptyRomaji_areDropped() {
        // Tanda baca yang melebur (di sini fungsi romaji mengosongkan "~") tidak membuat kata kosong.
        val custom: (String) -> String = { it.replace("~", "") }
        val out = RomajiWords.map(w(0L to "ab", 100L to "~", 200L to "cd"), custom)!!
        assertEquals(listOf("ab", "cd"), out.map { it.text })
    }
}
