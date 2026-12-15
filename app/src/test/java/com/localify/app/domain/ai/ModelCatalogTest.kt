package com.localify.app.domain.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelCatalogTest {

    @Test fun catalog_hasBaseModelWithPinnedValues() {
        val m = ModelCatalog.byId("whisper-base-q5_1")!!
        assertEquals(59_707_625L, m.sizeBytes)
        assertEquals("422f1ae452ade6f30a004d7e5c6a43195e4433bc370bf23fac9cc591f01a8898", m.sha256)
    }

    @Test fun catalog_hasSmallModelWithPinnedValues() {
        val m = ModelCatalog.byId("whisper-small-q5_1")!!
        assertEquals("ggml-small-q5_1.bin", m.fileName)
        assertEquals(190_085_487L, m.sizeBytes)
        assertEquals("ae85e4a935d7a567bd102fe55afc16bb595bdb618e11b2fc7591bc08120411bb", m.sha256)
    }

    @Test fun catalog_entriesAreWellFormed() {
        val ids = ModelCatalog.all.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        for (m in ModelCatalog.all) {
            assertTrue(m.sizeBytes > 0)
            assertTrue(Regex("^[0-9a-f]{64}$").matches(m.sha256))
        }
    }

    @Test fun unknownId_returnsNull() {
        assertNull(ModelCatalog.byId("tidak-ada"))
    }
}
