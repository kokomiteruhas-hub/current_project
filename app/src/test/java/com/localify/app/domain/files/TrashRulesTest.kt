package com.localify.app.domain.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TrashRulesTest {
    @Test fun supportedFromAndroid11() {
        assertFalse(TrashRules.isSupported(29)); assertTrue(TrashRules.isSupported(30)); assertTrue(TrashRules.isSupported(35))
    }

    @Test fun plan_splitsByMediaStoreId_andDedupes() {
        val p = TrashRules.plan(listOf(TrashCandidate("a", 1), TrashCandidate("a", 1), TrashCandidate("b", null), TrashCandidate("c", 3), TrashCandidate("d", 3)))
        assertEquals(listOf("a", "c"), p.ids)
        assertEquals(listOf(1L, 3L), p.mediaStoreIds)
        assertEquals(1, p.unsupportedCount)
    }

    @Test fun plan_emptyInput() {
        val p = TrashRules.plan(emptyList())
        assertTrue(p.ids.isEmpty()); assertEquals(0, p.unsupportedCount)
    }

    @Test fun texts() {
        assertTrue(TrashRules.confirmText(1, "Lagu").contains("\"Lagu\""))
        assertTrue(TrashRules.confirmText(3, null).contains("3 berkas"))
        assertTrue(TrashRules.resultText(0, 2).startsWith("Tidak bisa"))
        assertTrue(TrashRules.resultText(2, 1).contains("dilewati"))
        assertEquals("1 berkas dipindahkan ke Sampah.", TrashRules.resultText(1, 0))
        assertEquals("4 berkas dipindahkan ke Sampah.", TrashRules.resultText(4, 0))
    }

    @Test fun goneText_singularAndPlural() {
        assertTrue(TrashRules.goneText(1).startsWith("Berkas sudah tidak ada"))
        assertTrue(TrashRules.goneText(3).startsWith("3 berkas sudah tidak ada"))
    }
}
