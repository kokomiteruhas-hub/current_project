package com.localify.app.domain.home

import com.localify.app.domain.home.FeaturedPrice.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FeaturedPriceLabelTest {
    private val keys = listOf("", "s:1", "v:zzz", "s:\u00e9\u3042") + (1..500).map { "k$it" }

    @Test fun sameKeyGivesSameLabel() = assertEquals(FeaturedPriceLabel.of("v:abc"), FeaturedPriceLabel.of("v:abc"))

    @Test fun finalPriceNeverEmpty() = keys.forEach { assertTrue(FeaturedPriceLabel.of(it).now.isNotEmpty()) }

    @Test fun allKindsAppearAndFreeIsNotEverything() {
        val kinds = keys.map { FeaturedPriceLabel.of(it).kind }
        Kind.entries.forEach { assertTrue("kind $it", it in kinds) }
        assertTrue(kinds.count { it == Kind.FREE } < keys.size / 2)
    }

    @Test fun freeKeepsFullDiscountAndNormalHasNoDiscount() {
        keys.map { FeaturedPriceLabel.of(it) }.forEach {
            when (it.kind) {
                Kind.FREE -> { assertEquals("-100%", it.badge); assertNotNull(it.old) }
                Kind.DISCOUNT -> { assertNotNull(it.badge); assertNotNull(it.old) }
                Kind.NORMAL -> { assertEquals(null, it.badge); assertEquals(null, it.old) }
                Kind.ABSURD -> Unit
            }
        }
    }
}
