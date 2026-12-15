package com.localify.app.feature.tags

import com.localify.app.domain.tags.TagField
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TagFormTest {
    @Test fun normalized_trimsStripsControlChars_andDropsBlank() {
        val f = TagForm(title = "  Judul\n\u0000 ", artist = "   ", year = " 0042 ", track = "07")
        val n = f.normalized()
        assertEquals("Judul", n[TagField.TITLE]); assertFalse(n.containsKey(TagField.ARTIST))
        assertEquals("42", n[TagField.YEAR]); assertEquals("7", n[TagField.TRACK])
    }

    @Test fun errors_titleRequired_numbersInRange() {
        assertTrue(TagForm().errors().containsKey(TagField.TITLE))
        assertTrue(TagForm(title = "x", year = "abc").errors().containsKey(TagField.YEAR))
        assertTrue(TagForm(title = "x", year = "10000").errors().containsKey(TagField.YEAR))
        assertTrue(TagForm(title = "x", track = "0").errors().containsKey(TagField.TRACK))
        assertTrue(TagForm(title = "x", year = "2024", track = "12").errors().isEmpty())
        assertTrue(TagForm(title = "x".repeat(600)).errors().containsKey(TagField.TITLE))
    }

    @Test fun roundTrip_ofAndNormalized() {
        val m = mapOf(TagField.TITLE to "T", TagField.ALBUM to "A", TagField.YEAR to "1999")
        assertEquals(m, TagForm.of(m).normalized())
        assertEquals("A", TagForm().with(TagField.ALBUM, "A").raw(TagField.ALBUM))
    }
}

class TagEditorUiTest {
    private fun song(key: String? = "k") = com.localify.app.data.tags.TagSong(
        "id", "content://x", key, mapOf(TagField.TITLE to "T", TagField.ALBUM to "A"), null, null, "Format belum didukung", null, null, 1000, com.localify.app.data.files.RenameRoute.MEDIASTORE
    )
    private val img = com.localify.app.domain.tags.CoverImage(byteArrayOf(1), "image/jpeg", 10, 10)
    private fun ui(form: TagForm, cover: com.localify.app.domain.tags.CoverEdit, s: com.localify.app.data.tags.TagSong = song()) =
        TagEditorUi(loading = false, song = s, form = form, cover = CoverState(cover))
    private val same = TagForm(title = "T", album = "A")

    @Test fun localSave_enabledWhenOnlyCoverReplaced_evenWithoutTextChange() {
        assertTrue(ui(same, com.localify.app.domain.tags.CoverEdit.Replace(img)).canSaveLocal)
        assertFalse(ui(same, com.localify.app.domain.tags.CoverEdit.Keep).canSaveLocal)
    }

    @Test fun localSave_disabledForCoverRemoval_andInvalidForm() {
        assertFalse(ui(TagForm(title = "X", album = "A"), com.localify.app.domain.tags.CoverEdit.Remove).canSaveLocal)
        assertFalse(ui(TagForm(title = "", album = "A"), com.localify.app.domain.tags.CoverEdit.Replace(img)).canSaveLocal)
    }

    @Test fun localSave_textChangeNeedsCanonicalKey_butCoverOnlyDoesNot() {
        assertFalse(ui(TagForm(title = "Baru", album = "A"), com.localify.app.domain.tags.CoverEdit.Keep, song(null)).canSaveLocal)
        assertTrue(ui(same, com.localify.app.domain.tags.CoverEdit.Replace(img), song(null)).canSaveLocal)
        assertTrue(ui(TagForm(title = "Baru", album = "A"), com.localify.app.domain.tags.CoverEdit.Keep).canSaveLocal)
    }

    @Test fun fileSave_stillBlockedForUnsupportedFormat() {
        val u = ui(same, com.localify.app.domain.tags.CoverEdit.Replace(img))
        assertEquals("Format belum didukung", u.fileBlocked); assertFalse(u.canSaveFile)
    }
}
