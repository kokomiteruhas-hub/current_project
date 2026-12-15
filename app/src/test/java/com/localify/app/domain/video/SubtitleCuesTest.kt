package com.localify.app.domain.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitleCuesTest {
    private val srt = "﻿1\r\n00:00:01,000 --> 00:00:03,500\r\nHalo <i>dunia</i>\r\n\r\n2\r\n00:00:04,000 --> 00:00:06,000\r\n{\\an8}Baris satu\r\nBaris dua\r\n\r\n"

    @Test fun parsesBlocks_stripsTagsAndBom() {
        val cues = SubtitleParser.parse(srt)
        assertEquals(2, cues.size)
        assertEquals(SubtitleCue(1000, 3500, "Halo dunia"), cues[0])
        assertEquals("Baris satu\nBaris dua", cues[1].text)
        assertEquals(4000L, cues[1].startMs)
    }

    @Test fun acceptsDotAndShortMilliseconds_andMissingIndex() {
        assertEquals(SubtitleCue(1500, 2250, "A"), SubtitleParser.parse("00:00:01.5 --> 00:00:02.25\nA").single())
    }

    @Test fun skipsBrokenBlocks_andSorts() {
        val cues = SubtitleParser.parse("rusak tanpa waktu\n\n2\n00:00:05,000 --> 00:00:06,000\nB\n\n1\n00:00:01,000 --> 00:00:02,000\nA\n\n3\n00:00:09,000 --> 00:00:08,000\nTerbalik")
        assertEquals(listOf("A", "B"), cues.map { it.text })
    }

    @Test fun emptyOrGarbage_isEmpty() {
        assertTrue(SubtitleParser.parse("").isEmpty())
        assertTrue(SubtitleParser.parse("bukan subtitle").isEmpty())
    }

    @Test fun hoursAreParsed() {
        assertEquals(3_723_004L, SubtitleParser.parse("01:02:03,004 --> 01:02:04,000\nX").single().startMs)
    }

    @Test fun vtt_headerNotesAndOptionalHours() {
        val vtt = "WEBVTT - judul\n\nNOTE komentar\n\nSTYLE\n::cue { color: red }\n\n" +
            "intro\n00:01.000 --> 00:03.000 align:start position:10%\n<v Budi>Halo <c.warna>dunia</c>\n\n" +
            "01:00:00.500 --> 01:00:01.000\nJam\n"
        assertEquals(SubtitleFormat.VTT, SubtitleParser.detect(vtt))
        val cues = SubtitleParser.parse(vtt)
        assertEquals(2, cues.size)
        assertEquals(SubtitleCue(1000, 3000, "Halo dunia"), cues[0])
        assertEquals(3_600_500L, cues[1].startMs)
    }

    @Test fun detectDefaultsToSrt() {
        assertEquals(SubtitleFormat.SRT, SubtitleParser.detect(srt))
    }

    @Test fun active_atPosition_withOffset() {
        val cues = SubtitleParser.parse(srt)
        assertTrue(SubtitleTimeline.active(cues, 500).isEmpty())
        assertEquals("Halo dunia", SubtitleTimeline.active(cues, 2000).single().text)
        assertTrue(SubtitleTimeline.active(cues, 3600).isEmpty())
        assertTrue(SubtitleTimeline.active(cues, 1500, 1000).isEmpty())
        assertEquals("Halo dunia", SubtitleTimeline.active(cues, 4400, 1000).single().text)
        assertEquals("Halo dunia", SubtitleTimeline.active(cues, 500, -1000).single().text)
    }

    @Test fun active_overlappingCues_bothReturned() {
        val cues = listOf(SubtitleCue(0, 5000, "A"), SubtitleCue(1000, 2000, "B"))
        assertEquals(listOf("A", "B"), SubtitleTimeline.active(cues, 1500).map { it.text })
        assertEquals(listOf("A"), SubtitleTimeline.active(cues, 3000).map { it.text })
    }

    @Test fun active_boundaryEndIsExclusive() {
        val cues = listOf(SubtitleCue(1000, 2000, "A"))
        assertEquals(1, SubtitleTimeline.active(cues, 1000).size)
        assertTrue(SubtitleTimeline.active(cues, 2000).isEmpty())
    }

    @Test fun styleFromStoredFallsBackAndClamps() {
        assertEquals(SubtitleStyle(), SubtitleStyle.fromStored(null, null, null, null))
        val s = SubtitleStyle.fromStored("22", "yellow", "solid", "99")
        assertEquals(22, s.sizeSp); assertEquals(SubtitleColor.YELLOW, s.color); assertEquals(SubtitleBackground.SOLID, s.background); assertEquals(30, s.bottomPercent)
        assertEquals(18, SubtitleStyle.fromStored("1", null, null, null).sizeSp)
    }
}
