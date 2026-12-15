package com.localify.app.domain.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PickerFilterTest {
    private val items = listOf(
        PickItem("1", "zeta.srt", false), PickItem("2", "Film.VTT", false), PickItem("3", "lagu.mp3", false),
        PickItem("4", "Subs", true), PickItem("5", "alpha.srt", false), PickItem("6", "catatan", false), PickItem("7", "arsip", true)
    )

    @Test fun matchesIsCaseInsensitiveAndIgnoresLeadingDot() {
        assertTrue(PickerFilter.matches("A.SRT", listOf("srt")))
        assertTrue(PickerFilter.matches("a.srt", listOf(".SRT", "vtt")))
        assertFalse(PickerFilter.matches("a.srt.bak", listOf("srt")))
        assertFalse(PickerFilter.matches("srt", listOf("srt"))) // tanpa titik = tanpa ekstensi
        assertTrue(PickerFilter.matches("apa.saja", emptyList()))
    }

    @Test fun foldersStayAndFilesAreFilteredAndSorted() {
        val out = PickerFilter.filter(items, listOf("srt", "vtt"))
        assertEquals(listOf("arsip", "Subs", "alpha.srt", "Film.VTT", "zeta.srt"), out.map { it.name })
    }

    @Test fun queryNarrowsByNameCaseInsensitive() {
        assertEquals(listOf("alpha.srt"), PickerFilter.filter(items, listOf("srt"), "ALP").map { it.name })
        assertEquals(listOf("Subs"), PickerFilter.filter(items, listOf("srt"), "sub").map { it.name })
    }

    @Test fun hintText() {
        assertEquals("Hanya berkas .srt, .vtt", PickerFilter.hint(listOf("srt", ".VTT")))
        assertEquals("Semua berkas", PickerFilter.hint(emptyList()))
    }
}
