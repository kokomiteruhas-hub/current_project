package com.localify.app.data.scanner

import com.localify.app.data.local.entity.TagOverrideEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class TagOverridesTest {
    private val md = ExtractedMetadata(title = "Asli", artist = "A", album = "B", albumArtist = "C", durationMs = 1234, trackNumber = 2, year = 2000, genre = "Pop", artwork = byteArrayOf(1), readable = true)

    @Test fun noOverride_returnsSameObject() { assertSame(md, TagOverrides.apply(md, null)) }

    @Test fun onlyOverriddenFieldsChange_rest_andDurationAndArtworkKept() {
        val r = TagOverrides.apply(md, TagOverrideEntity("k", title = "Baru", year = 2024, updatedAt = 1))
        assertEquals("Baru", r.title); assertEquals(2024, r.year)
        assertEquals("A", r.artist); assertEquals("B", r.album); assertEquals("Pop", r.genre); assertEquals(2, r.trackNumber)
        assertEquals(1234L, r.durationMs); assertEquals(1, r.artwork!!.size); assertEquals(true, r.readable)
    }

    @Test fun emptyTextOrZeroNumber_clearsTheField() {
        val r = TagOverrides.apply(md, TagOverrideEntity("k", genre = "", album = "", year = 0, trackNumber = 0, updatedAt = 1))
        assertNull(r.genre); assertNull(r.album); assertNull(r.year); assertNull(r.trackNumber)
        assertEquals("Asli", r.title)
    }
}
