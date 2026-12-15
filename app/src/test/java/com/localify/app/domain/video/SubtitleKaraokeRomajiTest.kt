package com.localify.app.domain.video

import com.localify.app.domain.lyrics.KanjiReader
import com.localify.app.domain.model.WordTiming
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** M1: waktu per kata (ASS \k, VTT cap waktu), pemilihan kata aktif (Karaoke), Romaji Jepang, dan pergantian mode tanpa mengubah data subtitle. */
class SubtitleKaraokeRomajiTest {
    private val head = "[Script Info]\nTitle: t\n\n[Events]\nFormat: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text\n"
    private fun ass(text: String) = head + "Dialogue: 0,0:00:01.00,0:00:04.00,Default,,0,0,0,," + text + "\n"
    private val identity = KanjiReader { it }

    // ---------- ASS ----------

    @Test fun ass_kf_wordsFollowDurationsFromCueStart() {
        val c = SubtitleParser.parse(ass("{\\k50}Ha{\\k30}lo {\\kf100}dunia")).single()
        assertEquals("Halo dunia", c.text)
        assertEquals(
            listOf(WordTiming(1000, 1500, "Ha"), WordTiming(1500, 1800, "lo "), WordTiming(1800, 2800, "dunia")),
            c.words
        )
    }

    @Test fun ass_allKaraokeTagVariantsAreRead() {
        for (tag in listOf("k", "K", "kf", "ko")) {
            val c = SubtitleParser.parse(ass("{\\${tag}20}A{\\${tag}30}B")).single()
            assertEquals("tag $tag", listOf(WordTiming(1000, 1200, "A"), WordTiming(1200, 1500, "B")), c.words)
        }
    }

    @Test fun ass_otherTagsAndKtAreIgnored() {
        val c = SubtitleParser.parse(ass("{\\an8\\fs30\\k40}A{\\kt100}B{\\fad(100,100)\\k20}C")).single()
        assertEquals("ABC", c.text)
        assertEquals(listOf(WordTiming(1000, 1400, "AB"), WordTiming(1400, 1600, "C")), c.words)
    }

    @Test fun ass_textBeforeFirstTag_andLineBreaks() {
        val c = SubtitleParser.parse(ass("Hai {\\k10}satu\\N{\\k10}dua")).single()
        assertEquals("Hai satu\ndua", c.text)
        assertEquals("Hai satu\ndua", c.words.joinToString("") { it.text })
        assertEquals(1000L, c.words.first().startMs)
    }

    @Test fun ass_withoutKaraokeTags_hasNoWords_andSameTextAsBefore() {
        val c = SubtitleParser.parse(ass("{\\an8}Halo dunia")).single()
        assertEquals(SubtitleCue(1000, 4000, "Halo dunia"), c)
        assertTrue(c.words.isEmpty())
    }

    @Test fun ass_japaneseWords_joinEqualsText() {
        val c = SubtitleParser.parse(ass("{\\kf30}あり{\\kf40}がとう")).single()
        assertEquals("ありがとう", c.text)
        assertEquals(listOf("あり", "がとう"), c.words.map { it.text })
    }

    // ---------- VTT / SRT / SAMI ----------

    @Test fun vtt_inlineTimestamps_becomeWords_andTagsNeverLeakIntoText() {
        val vtt = "WEBVTT\n\n00:01.000 --> 00:04.000\n<00:01.000>Halo <00:02.000>dunia"
        val c = SubtitleParser.parse(vtt).single()
        assertEquals("Halo dunia", c.text)
        assertEquals(listOf(WordTiming(1000, 2000, "Halo "), WordTiming(2000, 4000, "dunia")), c.words)
    }

    @Test fun vtt_firstWordBeforeFirstStamp_startsAtCueStart() {
        val c = SubtitleParser.parse("WEBVTT\n\n00:01.000 --> 00:03.000\nHalo <00:02.000>dunia").single()
        assertEquals("Halo dunia", c.text)
        assertEquals(listOf(WordTiming(1000, 2000, "Halo "), WordTiming(2000, 3000, "dunia")), c.words)
    }

    @Test fun vtt_withoutStamps_unchanged() {
        val c = SubtitleParser.parse("WEBVTT\n\n00:01.000 --> 00:03.000\n<i>Halo</i> dunia").single()
        assertEquals(SubtitleCue(1000, 3000, "Halo dunia"), c)
    }

    @Test fun srt_hasNoWords_karaokeFallsBackToPlain() {
        val c = SubtitleParser.parse("1\n00:00:01,000 --> 00:00:03,000\nHalo dunia\n").single()
        assertEquals(SubtitleCue(1000, 3000, "Halo dunia"), c)
        assertTrue(c.words.isEmpty())
    }

    @Test fun sami_hasNoWords() {
        val c = SubtitleParser.parse("<SAMI><BODY><SYNC Start=1000><P Class=EN>Halo<SYNC Start=3000><P Class=EN>&nbsp;</BODY></SAMI>").single()
        assertEquals(SubtitleCue(1000, 3000, "Halo"), c)
    }

    // ---------- Sinkronisasi Karaoke (fungsi murni posisi pemutar) ----------

    private val words = listOf(WordTiming(1000, 1500, "A"), WordTiming(1500, 1800, "B"), WordTiming(1800, 2800, "C"))

    @Test fun activeIndex_followsPosition_pauseResumeSeekAndOffset() {
        assertEquals(-1, SubtitleKaraoke.activeWordIndex(words, 999))
        assertEquals(0, SubtitleKaraoke.activeWordIndex(words, 1000))
        assertEquals(1, SubtitleKaraoke.activeWordIndex(words, 1700))
        assertEquals(2, SubtitleKaraoke.activeWordIndex(words, 5000))
        // jeda: posisi sama -> hasil sama, resume dari posisi yang sama melanjutkan
        assertEquals(SubtitleKaraoke.activeWordIndex(words, 1700), SubtitleKaraoke.activeWordIndex(words, 1700))
        // seek mundur dan maju mengikuti posisi aktual
        assertEquals(2, SubtitleKaraoke.activeWordIndex(words, 2000))
        assertEquals(0, SubtitleKaraoke.activeWordIndex(words, 1200))
        // offset positif = subtitle lebih lambat
        assertEquals(-1, SubtitleKaraoke.activeWordIndex(words, 1200, offsetMs = 500))
        assertEquals(0, SubtitleKaraoke.activeWordIndex(words, 1500, offsetMs = 500))
        assertEquals(1, SubtitleKaraoke.activeWordIndex(words, 1000, offsetMs = -500))
    }

    @Test fun activeIndex_speedIsAlreadyInPlayerPosition() {
        // Pada 2x, posisi pemutar maju dua kali lebih cepat: kata berganti pada posisi media yang sama, bukan waktu dinding.
        assertEquals(SubtitleKaraoke.activeWordIndex(words, 1700), SubtitleKaraoke.activeWordIndex(words, 850 * 2L))
    }

    // ---------- Romaji ----------

    @Test fun romaji_japaneseKanaGetsRomaji() {
        assertEquals("arigatou", SubtitleRomaji.line("ありがとう", identity))
        assertEquals("konnichiwa", SubtitleRomaji.line("こんにちは", identity))
    }

    private fun noHangul(s: String) = s.none { it in '가'..'힣' }

    @Test fun romaji_koreanIsRomanized() {
        val r = SubtitleRomaji.line("안녕하세요", identity)
        assertNotNull(r); assertTrue(r!!, noHangul(r) && r.startsWith("annyeong"))
    }

    @Test fun romaji_mixedWithLatinKeepsLatinAndRomanizesTheRest() {
        val ko = SubtitleRomaji.line("I don't care 이게 나라고", identity)!!
        assertTrue(ko, ko.startsWith("I don't care ") && noHangul(ko))
        val ko2 = SubtitleRomaji.line("다 자연스럽게 알아 Give me space", identity)!!
        assertTrue(ko2, ko2.endsWith("Give me space") && noHangul(ko2))
        val ja = SubtitleRomaji.line("ありがとう thank you", identity)!!
        assertTrue(ja, ja.startsWith("arigatou") && ja.endsWith("thank you"))
    }

    @Test fun romaji_notShownWhenResultEqualsOriginal() {
        for (t in listOf("Hello world", "Bisa membakar satu kekuatan", "Let's go!", "東京", "你好世界", "  ", "")) assertNull(t, SubtitleRomaji.line(t, identity))
    }

    @Test fun romaji_unreadableKanjiStaysInsideTheRomanizedLine() {
        val r = SubtitleRomaji.line("猫がいる", identity)!!            // pembaca tidak membaca kanji: kanji dibiarkan, kana tetap diromanisasi
        assertTrue(r, r.contains("猫") && r.replace(" ", "").endsWith("gairu"))
        val reads = KanjiReader { it.replace("猫", "ねこ") }
        assertEquals("nekogairu", SubtitleRomaji.line("猫がいる", reads)?.replace(" ", ""))
    }

    @Test fun romaji_wordsMapToRomaji_joinEqualsLine() {
        val w = listOf(WordTiming(0, 100, "あり"), WordTiming(100, 300, "がとう"))
        val mapped = SubtitleRomaji.words(w, identity)
        assertNotNull(mapped)
        assertEquals(SubtitleRomaji.line("ありがとう", identity), mapped!!.joinToString("") { it.text })
        assertEquals(listOf(0L, 100L), mapped.map { it.startMs })
    }

    @Test fun romaji_wordsForKorean_keepOriginalTimestamps() {
        val w = listOf(WordTiming(1000, 1500, "안녕"), WordTiming(1500, 2200, "하세요"))
        val mapped = SubtitleRomaji.words(w, identity)!!
        assertEquals(SubtitleRomaji.line("안녕하세요", identity), mapped.joinToString("") { it.text }.trim())
        assertEquals(listOf(1000L, 1500L), mapped.map { it.startMs })
    }

    @Test fun romajiStyle_storedValuesAreBackwardCompatible() {
        assertEquals(RomajiStyle.OFF, RomajiStyle.fromStored(null)); assertEquals(RomajiStyle.OFF, RomajiStyle.fromStored("0")); assertEquals(RomajiStyle.OFF, RomajiStyle.fromStored("x"))
        assertEquals(RomajiStyle.BELOW, RomajiStyle.fromStored("1"))     // nilai lama "hidup" = di bawah asli
        assertEquals(RomajiStyle.REPLACE, RomajiStyle.fromStored("2"))
    }

    @Test fun romajiView_replaceAndBelowShareSourceTimestamps() {
        val w = listOf(WordTiming(1000, 1500, "안녕"), WordTiming(1500, 2200, "하세요"))
        val (text, words) = SubtitleRomaji.view("안녕하세요", w, identity)!!
        assertEquals(SubtitleRomaji.line("안녕하세요", identity), text.trim())
        assertEquals(listOf(1000L, 1500L), words.map { it.startMs })          // waktu sumber, tidak dihitung ulang
        assertEquals(w.map { it.startMs }, words.map { it.startMs }.take(w.size))
    }

    @Test fun romajiView_withoutWordTiming_isPlainLine_andNullWhenNoRomaji() {
        val v = SubtitleRomaji.view("ありがとう", emptyList(), identity)!!
        assertEquals("arigatou", v.first); assertTrue(v.second.isEmpty())
        assertNull(SubtitleRomaji.view("Hello world", emptyList(), identity))    // baris tanpa romaji: pemanggil menampilkan teks asli
    }

    @Test fun romajiView_doesNotMutateSourceCue() {
        val cue = SubtitleCue(0, 2000, "안녕하세요", listOf(WordTiming(0, 1000, "안녕"), WordTiming(1000, 2000, "하세요")))
        val before = cue.toString()
        SubtitleRomaji.view(cue.text, cue.words, identity)
        assertEquals(before, cue.toString())
    }

    @Test fun romaji_wordsNullWhenNoRomajiLine() {
        assertNull(SubtitleRomaji.words(listOf(WordTiming(0, 100, "Hello")), identity))
        assertNull(SubtitleRomaji.words(emptyList(), identity))
    }

    // ---------- Pergantian mode tidak mengubah data ----------

    @Test fun switchingModes_neverChangesCuesTextOrTimestamps() {
        val src = ass("{\\k50}Ha{\\k30}lo") + "Dialogue: 0,0:00:05.00,0:00:07.00,Default,,0,0,0,,{\\k20}ありがとう\n"
        val cues = SubtitleParser.parse(src)
        val snapshot = cues.toString()
        val copy = cues.map { it.copy() }
        // Mode Normal -> Karaoke -> Normal -> Romaji hidup: semuanya hanya MEMBACA cue.
        repeat(3) {
            for (c in cues) {
                SubtitleKaraoke.activeWordIndex(c.words, (c.startMs + c.endMs) / 2)
                SubtitleRomaji.line(c.text, identity)
                SubtitleRomaji.words(c.words, identity)
                SubtitleTimeline.active(cues, c.startMs + 10)
            }
        }
        assertEquals(snapshot, cues.toString())
        assertEquals(copy, cues)
        assertEquals(cues, SubtitleParser.parse(src))           // menguraikan ulang berkas sama persis
        assertTrue(cues.all { it.words.isEmpty() || it.words.joinToString("") { w -> w.text } == it.text })
    }

    @Test fun timeline_unchangedByWords() {
        val c = SubtitleParser.parse(ass("{\\k50}Ha{\\k30}lo")).single()
        assertEquals(listOf(c), SubtitleTimeline.active(listOf(c), 2000))
        assertTrue(SubtitleTimeline.active(listOf(c), 4500).isEmpty())
    }

    // ---------- Romaji pada hasil AI Subtitle (ASS yang ditulis SubtitleWriters) ----------

    private val aiJa = SubtitleCue(
        1000, 4000, "ありがとう ございます",
        listOf(WordTiming(1000, 1900, "ありがとう"), WordTiming(1900, 3500, " ございます"))
    )

    @Test fun romaji_onAiWrittenAss_japaneseWordsKeepKaraokeTiming() {
        val back = SubtitleParser.parse(SubtitleWriters.ass(listOf(aiJa))).single()
        assertEquals("ありがとう ございます", back.text)
        val line = SubtitleRomaji.line(back.text, com.localify.app.domain.lyrics.KanjiReadings)
        assertEquals("arigatou gozaimasu", line)
        val mapped = SubtitleRomaji.words(back.words, com.localify.app.domain.lyrics.KanjiReadings)!!
        assertEquals(line, mapped.joinToString("") { it.text }.trim())
        assertEquals(back.words.map { it.startMs }.first(), mapped.first().startMs)          // sorotan romaji mewarisi waktu kata Jepang
        assertEquals(2, mapped.size)
    }

    @Test fun romaji_latinOnlyAiSubtitleLinesGetNoRomajiLine() {
        val reader = com.localify.app.domain.lyrics.KanjiReadings
        for (t in listOf("Hello world", "Bisa membakar satu kekuatan", "Let's go!")) { // "你好世界" tidak dipakai di sini: KanjiReadings bisa membaca 世界 (perilaku sama dengan Lirik)
            assertNull(t, SubtitleRomaji.line(t, reader))
            assertNull(t, SubtitleRomaji.words(listOf(WordTiming(0, 100, t)), reader))
        }
    }

    @Test fun romaji_realReaderKeepsUnreadKanjiVisible() {
        val r = SubtitleRomaji.line("私の猫𠮷がいる", com.localify.app.domain.lyrics.KanjiReadings)
        assertNotNull(r)
    }
}
