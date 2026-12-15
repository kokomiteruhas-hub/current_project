package com.localify.app.domain.home

/**
 * Label "harga" iseng ala Steam untuk slide header. [old] dan [badge] null = tanpa diskon (harga biasa).
 * Hanya hiasan: tidak ada transaksi apa pun.
 */
data class FeaturedPrice(val old: String?, val now: String, val badge: String?, val kind: Kind) {
    enum class Kind { FREE, DISCOUNT, NORMAL, ABSURD }
}

object FeaturedPriceLabel {
    private val FREE_OLD = listOf("Rp 49.000", "Rp 149.000", "Rp 999.999", "Rp 12.500", "Rp 79.000", "Rp 1.000.000", "Rp 25.000", "Rp 365.000")
    private val FREE_NOW = listOf("Rp 0", "Gratis", "GRATIS!", "Free To Play", "Rp 0 (serius)", "Rp 0 selamanya")

    /** Diskon biasa: (harga asli, harga akhir, lencana). */
    private val DISCOUNT = listOf(
        Triple("Rp 150.000", "Rp 112.500", "-25%"),
        Triple("Rp 89.000", "Rp 44.500", "-50%"),
        Triple("Rp 249.000", "Rp 174.300", "-30%"),
        Triple("Rp 59.999", "Rp 11.999", "-80%"),
        Triple("Rp 379.000", "Rp 189.500", "-50%"),
        Triple("Rp 120.000", "Rp 102.000", "-15%")
    )

    private val NORMAL = listOf("Rp 59.000", "Rp 129.000", "Rp 245.000", "Rp 99.999", "Rp 179.000", "Rp 399.000", "Rp 75.000", "Rp 15.000")

    /** Harga yang sangat tidak wajar: (harga asli opsional, harga akhir, lencana opsional). */
    private val ABSURD = listOf(
        Triple<String?, String, String?>(null, "Rp 779 T", null),
        Triple("Rp 780 T", "Rp 779 T", "-1%"),
        Triple<String?, String, String?>(null, "Rp 12,5 Triliun", null),
        Triple<String?, String, String?>(null, "Rp 999 Kuadriliun", null),
        Triple("Rp 4,2 Miliar", "Rp 4,2 Miliar", "-0%"),
        Triple<String?, String, String?>(null, "1 ginjal + 1 mobil", null),
        Triple("Rp 99 T", "Rp 98,9 T", "-0,1%"),
        Triple<String?, String, String?>(null, "Rp 1.000.000.000.000", null)
    )

    /** Deterministik per kunci slide, jadi label tidak berubah-ubah saat digeser atau digambar ulang. */
    fun of(key: String): FeaturedPrice {
        val h = key.hashCode().let { if (it == Int.MIN_VALUE) 0 else Math.abs(it) }
        val r = h % 10
        val v = h / 10
        return when {
            r < 3 -> FeaturedPrice(FREE_OLD[v % FREE_OLD.size], FREE_NOW[(v / FREE_OLD.size) % FREE_NOW.size], "-100%", FeaturedPrice.Kind.FREE)
            r < 5 -> DISCOUNT[v % DISCOUNT.size].let { FeaturedPrice(it.first, it.second, it.third, FeaturedPrice.Kind.DISCOUNT) }
            r < 8 -> FeaturedPrice(null, NORMAL[v % NORMAL.size], null, FeaturedPrice.Kind.NORMAL)
            else -> ABSURD[v % ABSURD.size].let { FeaturedPrice(it.first, it.second, it.third, FeaturedPrice.Kind.ABSURD) }
        }
    }
}
