package com.localify.app.domain.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FileNameRulesTest {
    @Test fun split_handlesExtensions() {
        assertEquals("lagu" to ".mp3", FileNameRules.split("lagu.mp3"))
        assertEquals("a.b" to ".mp4", FileNameRules.split("a.b.mp4"))
        assertEquals("tanpa" to "", FileNameRules.split("tanpa"))
        assertEquals(".hidden" to "", FileNameRules.split(".hidden"))
    }

    @Test fun validate_keepsExtension() =
        assertEquals(RenameCheck.Ok("Baru.mp3"), FileNameRules.validate("lama.mp3", "  Baru  "))

    @Test fun validate_rejectsBadNames() {
        listOf("", "   ", ".", "..", "a/b", "a\\b", "a:b", "a*b", "a?b", "a\"b", "a<b", "a>b", "a|b", "a\u0001b").forEach {
            assertTrue("seharusnya ditolak: '$it'", FileNameRules.validate("x.mp3", it) is RenameCheck.Error)
        }
    }

    @Test fun validate_trimsTrailingDots() = assertEquals(RenameCheck.Ok("abc.mp3"), FileNameRules.validate("x.mp3", "abc..."))

    @Test fun validate_unchangedAndCollisions() {
        assertTrue(FileNameRules.validate("lama.mp3", "lama") is RenameCheck.Error)
        assertTrue(FileNameRules.validate("lama.mp3", "Baru", listOf("baru.MP3")) is RenameCheck.Error)
        assertEquals(RenameCheck.Ok("Baru.mp3"), FileNameRules.validate("lama.mp3", "Baru", listOf("lama.mp3", "lain.mp3")))
    }

    @Test fun validate_caseOnlyChangeAllowed() = assertEquals(RenameCheck.Ok("LAMA.mp3"), FileNameRules.validate("lama.mp3", "LAMA", listOf("lama.mp3")))

    @Test fun validate_tooLongInBytes() {
        assertTrue(FileNameRules.validate("x.mp3", "あ".repeat(90)) is RenameCheck.Error)
        assertTrue(FileNameRules.validate("x.mp3", "a".repeat(250)) is RenameCheck.Ok)
    }

    @Test fun renamedDocumentId_replacesOnlyName() {
        assertEquals("primary:Music/Baru.mp3", FileNameRules.renamedDocumentId("primary:Music/Lama.mp3", "Baru.mp3"))
        assertEquals("primary:Baru.mp3", FileNameRules.renamedDocumentId("primary:Lama.mp3", "Baru.mp3"))
    }

    @Test fun newCanonicalKey_replacesOnlyFileName() {
        assertEquals("primary|music/rock/baru.mp3", FileNameRules.newCanonicalKey("primary|music/rock/lama.mp3", "Baru.mp3"))
        assertEquals("primary|baru.mp3", FileNameRules.newCanonicalKey("primary|lama.mp3", "Baru.mp3"))
        assertNull(FileNameRules.newCanonicalKey(null, "x.mp3"))
        assertNull(FileNameRules.newCanonicalKey("tanpa-pemisah", "x.mp3"))
    }
}
