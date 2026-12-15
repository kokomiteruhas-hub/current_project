package com.localify.app.domain.subtitle

import com.localify.app.domain.ai.RawSegment
import com.localify.app.domain.ai.RawToken
import com.localify.app.domain.model.WordTiming
import com.localify.app.domain.video.SubtitleCue
import com.localify.app.domain.video.SubtitleParser
import com.localify.app.domain.video.SubtitleWriters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** M2(a): rencana potongan, penyusunan cue dari segmen Whisper sintetis, penggabungan antarpotongan, dan penulis ASS/SRT (bolak-balik lewat parser yang ada). */
class SubtitleSegmenterWritersTest {
    private fun tok(s: Long, e: Long, t: String) = RawToken(s, e, t.toByteArray(Charsets.UTF_8))
    private fun seg(s: Long, e: Long, text: String, vararg t: RawToken) = RawSegment(s, e, text, t.toList())

    // ---------- plan ----------

    @Test fun plan_coversWholeDurationWithoutGaps() {
        val p = SubtitleSegmenter.plan(500_000, 180_000)
        assertEquals(listOf(0L, 180_000L, 360_000L), p.map { it.ownStartMs })
        assertEquals(500_000L, p.last().ownEndMs)
        for (i in 1 until p.size) assertEquals(p[i - 1].ownEndMs, p[i].ownStartMs)
        assertEquals(185_000L, p[0].audioEndMs)
        assertEquals(500_000L, p.last().audioEndMs) // ekor tidak melewati durasi
    }

    @Test fun plan_edgeCases() {
        assertTrue(SubtitleSegmenter.plan(0, 180_000).isEmpty())
        assertEquals(1, SubtitleSegmenter.plan(10_000, 180_000).size)
        assertEquals(10_000L, SubtitleSegmenter.plan(100_000, 1_000).first().ownEndMs) // minimal 10 dtk
        assertEquals(2, SubtitleSegmenter.plan(180_001, 180_000).size)
    }

    // ---------- toCues ----------

    @Test fun cues_fromSegmentsWithWords_joinEqualsText() {
        val s = seg(1000, 3000, " Hello big world",
            tok(1000, 1400, " Hello"), tok(1500, 1900, " big"), tok(2000, 2800, " world"))
        val c = SubtitleSegmenter.toCues(listOf(s)).single()
        assertEquals("Hello big world", c.text)
        assertEquals(listOf("Hello", " big", " world"), c.words.map { it.text })
        assertEquals("Hello big world", c.words.joinToString("") { it.text })
        assertEquals(1000L, c.words.first().startMs)
        assertTrue(c.words.all { it.endMs != null && it.endMs!! >= it.startMs })
    }

    @Test fun cues_dropHallucinationEmptyAndMarkers() {
        val cues = SubtitleSegmenter.toCues(listOf(
            seg(0, 1000, "  "), seg(1000, 2000, "[Music]"), seg(2000, 3000, "Thanks for watching"), seg(3000, 4000, "Halo")
        ))
        assertEquals(listOf("Halo"), cues.map { it.text })
    }

    @Test fun degenerate_detectsRepeatedHallucinationLoop_notNormalSpeech() {
        val loop = (0 until 8).map { seg(it * 10_000L, it * 10_000L + 8000, "[루즈는 노래가 잘 어울려요]") }
        assertTrue(SubtitleSegmenter.isDegenerate(loop))
        assertTrue(SubtitleSegmenter.isDegenerate(listOf(seg(0, 1, "a"), seg(1, 2, "Thanks!"), seg(2, 3, "thanks"), seg(3, 4, "THANKS."))))
        val normal = listOf("satu", "dua", "tiga", "dua", "empat").mapIndexed { i, t -> seg(i * 1000L, i * 1000L + 900, t) }
        assertTrue(!SubtitleSegmenter.isDegenerate(normal))
        assertTrue(!SubtitleSegmenter.isDegenerate(listOf(seg(0, 1, "x"), seg(1, 2, "x"))))   // terlalu sedikit untuk disimpulkan
    }

    @Test fun cues_dropBracketedNonSpeechMarkers() {
        val cues = SubtitleSegmenter.toCues(listOf(seg(0, 1000, "[끝]"), seg(1000, 2000, "[끝]."), seg(2000, 3000, "(tepuk tangan)"), seg(3000, 4000, "Halo [dunia]")))
        assertEquals(listOf("Halo [dunia]"), cues.map { it.text })
    }

    @Test fun cues_sanitizeBreakingCharacters() {
        val c = SubtitleSegmenter.toCues(listOf(seg(0, 2000, "a {\\an8} b\\N c"))).single()
        assertTrue(c.text.none { it == '{' || it == '}' || it == '\\' })
    }

    @Test fun cues_minimumDuration_andNoWordsWhenTokensMissing() {
        val c = SubtitleSegmenter.toCues(listOf(seg(1000, 1100, "Hai"))).single()
        assertEquals(1000L, c.startMs); assertTrue(c.endMs - c.startMs >= SubtitleSegmenter.MIN_CUE_MS)
        assertTrue(c.words.isEmpty())
    }

    @Test fun cues_longSegmentWithWordsIsSplit_noTextLost() {
        val words = (0 until 40).map { "kata$it" }
        val tokens = words.mapIndexed { i, w -> tok(i * 400L, i * 400L + 350, if (i == 0) " $w" else " $w") }
        val text = words.joinToString(" ")
        val cues = SubtitleSegmenter.toCues(listOf(RawSegment(0, 16_000, text, tokens)))
        assertTrue(cues.size > 1)
        assertEquals(text, cues.joinToString(" ") { it.text })
        for (c in cues) {
            assertTrue(c.endMs - c.startMs <= SubtitleSegmenter.MAX_CUE_MS + 400)
            assertEquals(c.text, c.words.joinToString("") { it.text })
        }
        for (i in 1 until cues.size) assertTrue(cues[i].startMs >= cues[i - 1].startMs)
    }

    // ---------- merge antarpotongan ----------

    @Test fun merge_keepsOnlyOwnedCues_noDuplicateFromOverlap() {
        val first = listOf(SubtitleCue(170_000, 183_000, "lintas batas"), SubtitleCue(184_000, 185_000, "milik berikutnya"))
        val acc1 = SubtitleSegmenter.merge(emptyList(), first, 0, 180_000)
        assertEquals(listOf("lintas batas"), acc1.map { it.text })
        val second = listOf(SubtitleCue(180_000, 182_500, "potongan ekor lintas batas"), SubtitleCue(184_000, 185_000, "milik berikutnya"))
        val acc2 = SubtitleSegmenter.merge(acc1, second, 180_000, 360_000)
        assertEquals(listOf("lintas batas", "milik berikutnya"), acc2.map { it.text }) // yang tumpang tindih dengan cue terakhir dibuang
    }

    @Test fun merge_limitsRunawayRepeats() {
        var acc = emptyList<SubtitleCue>()
        val cues = (0 until 8).map { SubtitleCue(it * 2000L, it * 2000L + 1500, "ulang") }
        acc = SubtitleSegmenter.merge(acc, cues, 0, 100_000)
        assertEquals(3, acc.size)
    }

    @Test fun merge_isDeterministic_resumeEqualsStraightRun() {
        val a = listOf(SubtitleCue(1000, 2000, "satu"), SubtitleCue(5000, 6000, "dua"))
        val b = listOf(SubtitleCue(10_000, 11_000, "tiga"))
        val straight = SubtitleSegmenter.merge(SubtitleSegmenter.merge(emptyList(), a, 0, 9_000), b, 9_000, 18_000)
        // "pemulihan": hasil potongan pertama disimpan lalu dipakai lagi sebagai titik awal
        val saved = SubtitleSegmenter.merge(emptyList(), a, 0, 9_000)
        val resumed = SubtitleSegmenter.merge(saved.toList(), b, 9_000, 18_000)
        assertEquals(straight, resumed)
    }

    // ---------- Penulis ASS / SRT ----------

    private val sample = SubtitleCue(
        1000, 4000, "Halo dunia ini",
        listOf(WordTiming(1000, 1500, "Halo"), WordTiming(1500, 2300, " dunia"), WordTiming(2600, 3900, " ini"))
    )

    @Test fun ass_roundTrip_keepsTextAndWords() {
        val back = SubtitleParser.parse(SubtitleWriters.ass(listOf(sample))).single()
        assertEquals("Halo dunia ini", back.text)
        assertEquals("Halo dunia ini", back.words.joinToString("") { it.text })
        assertEquals(3, back.words.size)
        // waktu kata dalam toleransi pembulatan 10 ms; jeda 2300-2600 terjaga
        assertEquals(1000L, back.words[0].startMs)
        assertTrue(kotlin.math.abs(back.words[1].startMs - 1500) <= 10)
        assertTrue(kotlin.math.abs(back.words[2].startMs - 2600) <= 10)
        assertTrue(kotlin.math.abs(back.words[2].endMs!! - 3900) <= 10)
        assertEquals(1000L, back.startMs); assertEquals(4000L, back.endMs)
    }

    @Test fun ass_spacesTravelWithPreviousWord() {
        val line = SubtitleWriters.assLine(sample)
        assertTrue(line, line.contains("Halo}") .not() && line.contains("}Halo") && line.contains("dunia"))
        assertTrue(line, line.contains("Halo \\") .not())
        val back = SubtitleParser.parse(SubtitleWriters.ass(listOf(sample))).single()
        assertEquals(listOf("Halo ", "dunia ", "ini"), back.words.map { it.text })
    }

    @Test fun ass_japaneseKoreanEmojiAndLineBreak_roundTrip() {
        val cues = listOf(
            SubtitleCue(0, 2000, "ありがとう ございます", listOf(WordTiming(0, 900, "ありがとう"), WordTiming(900, 1800, " ございます"))),
            SubtitleCue(2000, 4000, "안녕하세요 세계", listOf(WordTiming(2000, 3000, "안녕하세요"), WordTiming(3000, 3900, " 세계"))),
            SubtitleCue(4000, 5000, "Hai 😀 dunia", listOf(WordTiming(4000, 4400, "Hai"), WordTiming(4400, 4700, " 😀"), WordTiming(4700, 5000, " dunia"))),
            SubtitleCue(5000, 7000, "baris satu\nbaris dua")
        )
        val back = SubtitleParser.parse(SubtitleWriters.ass(cues))
        assertEquals(cues.map { it.text }, back.map { it.text })
        for (c in back) assertTrue(c.words.isEmpty() || c.words.joinToString("") { it.text } == c.text)
        assertEquals(2, back[0].words.size); assertEquals(3, back[2].words.size)
    }

    @Test fun ass_cueWithoutWords_hasNoTags() {
        val line = SubtitleWriters.assLine(SubtitleCue(0, 1000, "polos"))
        assertTrue(!line.contains("\\k"))
        assertEquals("polos", SubtitleParser.parse(SubtitleWriters.ass(listOf(SubtitleCue(0, 1000, "polos")))).single().text)
    }

    @Test fun ass_inconsistentWords_fallBackToPlainLine_neverCorruptText() {
        val bad = SubtitleCue(0, 2000, "Halo dunia", listOf(WordTiming(0, 1000, "Halo"), WordTiming(1000, 2000, " dunia lain")))
        val line = SubtitleWriters.assLine(bad)
        assertTrue(!line.contains("\\k"))
        assertEquals("Halo dunia", SubtitleParser.parse(SubtitleWriters.ass(listOf(bad))).single().text)
    }

    @Test fun ass_mutation_swappedDurationsAreDetectedByTest() {
        // Uji mutasi: tukar durasi dua kata di berkas hasil -> waktu terbaca berubah, jadi tes pembanding akan gagal bila penulis salah.
        val good = SubtitleWriters.ass(listOf(sample))
        val mutated = good.replace("{\\kf50}", "{\\kf45}")
        val a = SubtitleParser.parse(good).single().words.map { it.startMs }
        val b = SubtitleParser.parse(mutated).single().words.map { it.startMs }
        assertTrue(a != b)
    }

    @Test fun ass_longRunOfRoundingDoesNotDrift() {
        val words = (0 until 60).map { WordTiming(1000L + it * 333L, 1000L + it * 333L + 333L, if (it == 0) "w$it" else " w$it") }
        val cue = SubtitleCue(1000, 1000L + 60 * 333L, words.joinToString("") { it.text }, words)
        val back = SubtitleParser.parse(SubtitleWriters.ass(listOf(cue))).single()
        assertEquals(60, back.words.size)
        for (i in words.indices) assertTrue("kata $i", kotlin.math.abs(back.words[i].startMs - words[i].startMs) <= 10)
    }

    @Test fun srt_roundTrip_sameTextAndTimes() {
        val cues = listOf(SubtitleCue(1000, 3500, "Halo dunia"), SubtitleCue(65_250, 70_000, "baris satu\nbaris dua"))
        val back = SubtitleParser.parse(SubtitleWriters.srt(cues))
        assertEquals(cues, back)
    }

    @Test fun srt_standardStructure_numberingAndTimeFormat() {
        val out = SubtitleWriters.srt(listOf(SubtitleCue(3_723_004, 3_725_000, "satu"), SubtitleCue(1000, 2500, "dua")))
        assertEquals("1\n00:00:01,000 --> 00:00:02,500\ndua\n\n2\n01:02:03,004 --> 01:02:05,000\nsatu\n\n", out)   // urut menurut waktu mulai
    }

    @Test fun srt_unicodeAndMultiline_roundTrip() {
        val cues = listOf(
            SubtitleCue(0, 2000, "ありがとう\nございます"), SubtitleCue(2000, 4000, "안녕하세요\n세계"),
            SubtitleCue(4000, 5000, "Hai 😀 dunia"), SubtitleCue(5000, 6000, "Kata: & \"kutip\"")
        )
        assertEquals(cues, SubtitleParser.parse(SubtitleWriters.srt(cues)))
    }

    @Test fun srt_invalidTimesAreKeptValid_blankLinesAndEmptyCuesHandled() {
        val out = SubtitleWriters.srt(listOf(
            SubtitleCue(-500, -100, "negatif"), SubtitleCue(3000, 2000, "akhir sebelum awal"),
            SubtitleCue(4000, 5000, "   "), SubtitleCue(6000, 7000, "baris satu\n\n\nbaris dua")
        ))
        val back = SubtitleParser.parse(out)
        assertEquals(listOf("negatif", "akhir sebelum awal", "baris satu\nbaris dua"), back.map { it.text })
        assertEquals(listOf(0L, 3000L, 6000L), back.map { it.startMs })
        assertEquals(0L, back[0].endMs); assertEquals(3000L, back[1].endMs)             // tidak negatif, akhir tidak sebelum awal
        assertTrue(out.startsWith("1\n00:00:00,000 --> 00:00:00,000\n"))
        assertEquals(listOf("1", "2", "3"), out.lines().filter { it.matches(Regex("[0-9]+")) })   // nomor berurutan tanpa celah
    }

    @Test fun srt_doesNotMutateInput_andIgnoresKaraokeWords() {
        val cue = SubtitleCue(1000, 3000, "Halo dunia", listOf(WordTiming(1000, 2000, "Halo"), WordTiming(2000, 3000, " dunia")))
        val input = listOf(SubtitleCue(5000, 6000, "b"), cue)
        val snapshot = input.toString()
        val out = SubtitleWriters.srt(input)
        assertEquals(snapshot, input.toString())
        assertTrue(!out.contains("\\k") && !out.contains("{"))
        assertEquals(listOf("Halo dunia", "b"), SubtitleParser.parse(out).map { it.text })
    }

    @Test fun srt_utf8Bytes_decodeBackToSameText_forSubtitleReader() {
        val cues = listOf(SubtitleCue(0, 2000, "ありがとう\n안녕하세요 😀"), SubtitleCue(2000, 3000, "Café ñ ü"))
        val bytes = SubtitleWriters.srt(cues).toByteArray(Charsets.UTF_8)
        assertEquals(cues, SubtitleParser.parse(com.localify.app.domain.video.SubtitleText.decode(bytes)))   // pembaca berkas subtitle yang sama dengan impor
    }

    @Test fun srt_equalsAssText_forSameCues() {
        val cues = listOf(sample, SubtitleCue(5000, 6000, "lain"))
        assertEquals(SubtitleParser.parse(SubtitleWriters.srt(cues)).map { it.text }, SubtitleParser.parse(SubtitleWriters.ass(cues)).map { it.text })
    }

    @Test fun pipeline_segmentsToFileAndBack() {
        val s = seg(1000, 3000, " Hello big world", tok(1000, 1400, " Hello"), tok(1500, 1900, " big"), tok(2000, 2800, " world"))
        val cues = SubtitleSegmenter.toCues(listOf(s))
        val back = SubtitleParser.parse(SubtitleWriters.ass(cues))
        assertEquals(cues.map { it.text }, back.map { it.text })
        assertEquals(cues.single().words.size, back.single().words.size)
    }
}
