package com.localify.app.domain.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitleFormatsTest {
    private val ass = """
        [Script Info]
        Title: x

        [V4+ Styles]
        Format: Name, Fontname
        Style: Default,Arial

        [Events]
        Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
        Dialogue: 0,0:00:01.50,0:00:03.00,Default,,0,0,0,,{\an8}Halo, dunia\Nbaris dua
        Comment: 0,0:00:05.00,0:00:06.00,Default,,0,0,0,,komentar
        Dialogue: 0,0:01:02.05,0:01:04.00,Default,,0,0,0,,{\i1}Miring{\i0}\hspasi
    """.trimIndent()

    @Test fun ass_isDetected_andParsedTextOnly() {
        assertEquals(SubtitleFormat.ASS, SubtitleParser.detect(ass))
        val cues = SubtitleParser.parse(ass)
        assertEquals(2, cues.size)
        assertEquals(SubtitleCue(1500, 3000, "Halo, dunia\nbaris dua"), cues[0])
        assertEquals(62_050L, cues[1].startMs)
        assertEquals("Miring spasi", cues[1].text)
    }

    @Test fun ass_withoutValidDialogue_isEmpty() {
        assertTrue(SubtitleParser.parse("[Script Info]\nTitle: x\n[Events]\nFormat: Start, End, Text\n").isEmpty())
    }

    private val assMixed = """
        [Script Info]
        Title: y

        [Events]
        Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
        Dialogue: 0,0:00:01.00,0:00:03.00,Default,,0,0,0,,Halo
        Dialogue: 1,0:00:01.00,0:00:03.00,Default,,0,0,0,,Halo
        Dialogue: 0,0:00:01.00,0:00:03.00,OP-romaji,,0,0,0,,nyanyian
        Dialogue: 0,0:00:01.00,0:00:03.00,Default,,0,0,0,,{\p1}m 0 0 l 10 10{\p0}
        Dialogue: 0,0:00:04.00,0:00:06.00,Default,,0,0,0,,Dua
        Dialogue: 0,0:00:07.00,0:00:09.00,Default,,0,0,0,,Tiga
        Dialogue: 0,0:00:10.00,0:00:12.00,Default,,0,0,0,,Empat
        Dialogue: 0,0:00:13.00,0:00:15.00,Default,,0,0,0,,Lima
        Dialogue: 0,0:00:16.00,0:00:18.00,Default,,0,0,0,,Enam
        Dialogue: 0,0:00:19.00,0:00:21.00,Default,,0,0,0,,Tujuh
        Dialogue: 0,0:00:22.00,0:00:24.00,Default,,0,0,0,,Delapan
        Dialogue: 0,0:00:25.00,0:00:27.00,Default,,0,0,0,,{\pos(100,50)}Papan nama
    """.trimIndent()

    @Test fun ass_dropsVectorSongStyleDuplicatesAndPositionedSigns() {
        val texts = SubtitleParser.parse(assMixed).map { it.text }
        assertEquals(listOf("Halo", "Dua", "Tiga", "Empat", "Lima", "Enam", "Tujuh", "Delapan"), texts)
    }

    @Test fun ass_onlySongStyle_isKeptRatherThanEmpty() {
        val songOnly = "[Events]\nFormat: Start, End, Style, Text\nDialogue: 0:00:01.00,0:00:02.00,ED,la la\n"
        assertEquals(listOf("la la"), SubtitleParser.parse(songOnly).map { it.text })
    }

    @Test fun timeline_longCueStaysVisibleAfterManyShortOnes() {
        val cues = listOf(SubtitleCue(0, 60_000, "Panjang")) + (1..30).map { SubtitleCue(it * 1000L, it * 1000L + 500, "k$it") }
        assertEquals(listOf("Panjang"), SubtitleTimeline.active(cues, 40_800).map { it.text })
    }

    @Test fun text_decodesUtf16WithAndWithoutBom_andUtf8AndLatin1() {
        val s = "[Events]\nHalo é"
        assertEquals(s, SubtitleText.decode(byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + s.toByteArray(Charsets.UTF_16LE)))
        assertEquals(s, SubtitleText.decode(byteArrayOf(0xFE.toByte(), 0xFF.toByte()) + s.toByteArray(Charsets.UTF_16BE)))
        assertEquals(s, SubtitleText.decode(s.toByteArray(Charsets.UTF_16LE)))
        assertEquals(s, SubtitleText.decode(s.toByteArray(Charsets.UTF_8)))
        assertEquals("café au lait", SubtitleText.decode("café au lait".toByteArray(charset("windows-1252"))))
    }

    private val sami = """
        <SAMI><BODY>
        <SYNC Start=1000><P Class=ENCC>Hello<br>world
        <SYNC Start=2500><P Class=ENCC>&nbsp;
        <SYNC Start=4000><P Class=KRCC>Halo
        <SYNC Start=5000><P Class=ENCC>Bye &amp; go
        </BODY></SAMI>
    """.trimIndent()

    @Test fun sami_isDetected_picksDominantClass_andClosesOnBlank() {
        assertEquals(SubtitleFormat.SAMI, SubtitleParser.detect(sami))
        val cues = SubtitleParser.parse(sami)
        assertEquals(2, cues.size)
        assertEquals(SubtitleCue(1000, 2500, "Hello\nworld"), cues[0])
        assertEquals(5000L, cues[1].startMs)
        assertEquals("Bye & go", cues[1].text)
        assertEquals(10_000L, cues[1].endMs) // akhir baris terakhir = awal + 5 detik
    }

    @Test fun srtAndVtt_stillWork() {
        assertEquals(SubtitleFormat.SRT, SubtitleParser.detect("1\n00:00:01,000 --> 00:00:02,000\nA"))
        assertEquals(1, SubtitleParser.parse("1\n00:00:01,000 --> 00:00:02,000\nA").size)
        assertEquals(SubtitleFormat.VTT, SubtitleParser.detect("WEBVTT\n\n00:01.000 --> 00:02.000\nA"))
    }

    @Test fun styleFont_storedAndDefault() {
        assertEquals(SubtitleFont.SANS, SubtitleStyle().font)
        assertEquals(SubtitleFont.MONO, SubtitleStyle.fromStored(null, null, null, null, "mono").font)
        assertEquals(SubtitleFont.SANS, SubtitleStyle.fromStored(null, null, null, null, "tidak-ada").font)
        assertEquals(SubtitleStyle(), SubtitleStyle.fromStored(null, null, null, null))
    }
}
