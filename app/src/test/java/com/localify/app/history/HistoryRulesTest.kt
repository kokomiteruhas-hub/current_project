package com.localify.app.history

import com.localify.app.domain.history.HistoryEntry
import com.localify.app.domain.history.HistoryListItem
import com.localify.app.domain.history.HistoryRecordGate
import com.localify.app.domain.history.HistoryRules
import com.localify.app.domain.history.HistoryType
import com.localify.app.domain.playback.PlaybackStatsGate
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HistoryRulesTest {
    private fun e(id: Long, day: Long, shorts: Boolean = false, type: String = HistoryType.VIDEO) =
        HistoryEntry(id, type, "m$id", shorts, day, day * 1000 - id, "t$id", null, null, 0, 0, 0, false, 0, 0, 0)

    @Test fun identity_separatesMusicAndVideo() {
        val v = HistoryRules.identityOf("video:abc")
        assertEquals(HistoryType.VIDEO, v.type); assertEquals("abc", v.id)
        val m = HistoryRules.identityOf("abc")
        assertEquals(HistoryType.MUSIC, m.type); assertEquals("abc", m.id)
        assertNotEquals(v, m)
        assertEquals(HistoryRules.identityOf("video:abc"), HistoryRules.identityOf("video:abc")) // sumber apa pun, identitas sama
    }

    @Test fun day_usesLocalDateNotUtc() {
        val zone = ZoneId.of("Asia/Jakarta") // UTC+7
        val late = LocalDate.of(2026, 12, 10).atTime(23, 30).atZone(zone).toInstant().toEpochMilli() // 16:30 UTC
        val early = LocalDate.of(2026, 12, 11).atTime(0, 10).atZone(zone).toInstant().toEpochMilli() // 17:10 UTC hari sebelumnya
        assertEquals(LocalDate.of(2026, 12, 10).toEpochDay(), HistoryRules.dayOf(late, zone))
        assertEquals(LocalDate.of(2026, 12, 11).toEpochDay(), HistoryRules.dayOf(early, zone))
    }

    @Test fun labels() {
        val today = LocalDate.of(2026, 12, 10).toEpochDay() // Kamis
        assertEquals("Hari ini", HistoryRules.dayLabel(today, today))
        assertEquals("Kemarin", HistoryRules.dayLabel(today - 1, today))
        assertEquals("Selasa", HistoryRules.dayLabel(today - 2, today))
        assertEquals("Jumat", HistoryRules.dayLabel(today - 6, today))
        assertEquals("3 Desember", HistoryRules.dayLabel(today - 7, today))
        assertEquals("20 Maret", HistoryRules.dayLabel(LocalDate.of(2026, 3, 20).toEpochDay(), today))
        assertEquals("31 Desember 2025", HistoryRules.dayLabel(LocalDate.of(2025, 12, 31).toEpochDay(), today))
        assertEquals("11 Desember", HistoryRules.dayLabel(today + 1, today)) // jam mundur: tidak crash
    }

    @Test fun grouping_headersPerDay_andShortsRows() {
        val today = 100L
        val items = HistoryRules.buildItems(listOf(e(1, 100, shorts = true), e(2, 100, shorts = true), e(3, 100), e(4, 100, shorts = true), e(5, 99), e(6, 99, shorts = true)), today)
        assertEquals(
            listOf("H:Hari ini", "S:3", "E:3", "H:Kemarin", "S:1", "E:5"),
            items.map { when (it) { is HistoryListItem.Header -> "H:${it.label}"; is HistoryListItem.ShortsRow -> "S:${it.entries.size}"; is HistoryListItem.MusicRow -> "M:${it.entries.size}"; is HistoryListItem.Entry -> "E:${it.entry.id}" } }
        )
    }

    @Test fun grouping_musicRowsAndSeparation() {
        val items = HistoryRules.buildItems(listOf(e(1, 100, type = HistoryType.MUSIC), e(2, 100, type = HistoryType.MUSIC), e(3, 100, shorts = true), e(4, 100, type = HistoryType.MUSIC), e(5, 100)), 100)
        assertEquals(listOf("H", "S:1", "M:3", "E:5"), items.map { when (it) { is HistoryListItem.Header -> "H"; is HistoryListItem.ShortsRow -> "S:${it.entries.size}"; is HistoryListItem.MusicRow -> "M:${it.entries.size}"; is HistoryListItem.Entry -> "E:${it.entry.id}" } })
    }

    @Test fun shortsClassification_followsFeedOrientation_notHowItWasOpened() {
        fun v(recorded: Boolean, w: Int, h: Int) = HistoryEntry(1, HistoryType.VIDEO, "x", recorded, 1, 1, "t", null, null, 0, 0, 0, false, 0, w, h)
        assertTrue(v(false, 720, 1280).isShorts) // portrait di folder/pemutar biasa tetap Shorts
        assertTrue(v(false, 1000, 1100).isShorts) // tepat 1,1:1 = portrait
        assertFalse(v(true, 1920, 1080).isShorts) // landscape bukan Shorts walau tercatat dari sesi Shorts
        assertFalse(v(false, 1000, 1099).isShorts)
        assertTrue(v(true, 0, 0).isShorts) // ukuran tak diketahui: pakai catatan
        assertFalse(HistoryEntry(1, HistoryType.MUSIC, "x", true, 1, 1, "t", null, null, 0, 0, 0, false, 0, 100, 200).isShorts)
    }

    @Test fun totalsLabel_formatsAndOmitsZero() {
        assertEquals("5 x video · 7 x musik diputar", HistoryRules.totalsLabel(5, 7))
        assertEquals("3 x video diputar", HistoryRules.totalsLabel(3, 0))
        assertEquals("2 x musik diputar", HistoryRules.totalsLabel(0, 2))
        assertEquals("", HistoryRules.totalsLabel(0, 0))
    }

    @Test fun grouping_empty() = assertTrue(HistoryRules.buildItems(emptyList(), 1).isEmpty())

    @Test fun progress() {
        assertEquals(0f, HistoryRules.progress(0, 1000), 0f)
        assertEquals(0f, HistoryRules.progress(500, 0), 0f)
        assertEquals(0.5f, HistoryRules.progress(500, 1000), 0.0001f)
        assertEquals(1f, HistoryRules.progress(5000, 1000), 0f)
    }

    @Test fun likePattern_escapesWildcards() {
        val bs = "\\"
        assertEquals("%a" + bs + "%b" + bs + "_c" + bs + bs + "d%", HistoryRules.likePattern(" a%b_c" + bs + "d "))
    }

    @Test fun recordGate_onceUntilReset() {
        val g = HistoryRecordGate()
        assertTrue(g.shouldRecord("a"))
        assertFalse(g.shouldRecord("a")) // lanjut setelah jeda
        assertTrue(g.shouldRecord("b")); assertTrue(g.shouldRecord("a"))
        g.reset()
        assertTrue(g.shouldRecord("a")) // ulang / putar lagi
        g.markSeen("x"); assertFalse(g.shouldRecord("x"))
    }

    @Test fun historySkip_isIndependentAndConsumedOnce() {
        PlaybackStatsGate.skipNext("video:v")
        assertTrue(PlaybackStatsGate.shouldSkip("video:v")) // penghitung statistik mengonsumsi miliknya
        assertTrue(PlaybackStatsGate.shouldSkipHistory("video:v")) // History punya penghitung sendiri
        assertFalse(PlaybackStatsGate.shouldSkipHistory("video:v"))
        PlaybackStatsGate.skipNext(null)
    }
}
