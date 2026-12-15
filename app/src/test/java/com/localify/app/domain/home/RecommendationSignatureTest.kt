package com.localify.app.domain.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class RecommendationSignatureTest {
    private val added = (1..10).map { "a$it" }
    private val most = (1..10).map { "m$it" }

    @Test fun sameDataGivesSameSignature() = assertEquals(RecommendationSignature.of(added, most), RecommendationSignature.of(added.toList(), most.toList()))

    @Test fun changesEvenWhenRecentlyAddedCountStaysTen() {
        // Dulu kuncinya hanya jumlah (selalu 10): lagu baru menggeser daftar tetapi ukuran sama.
        val shifted = listOf("baru") + added.dropLast(1)
        assertEquals(added.size, shifted.size)
        assertNotEquals(RecommendationSignature.of(added, most), RecommendationSignature.of(shifted, most))
    }

    @Test fun changesWhenMostPlayedReorders() {
        assertNotEquals(RecommendationSignature.of(added, most), RecommendationSignature.of(added, most.reversed()))
    }
}
