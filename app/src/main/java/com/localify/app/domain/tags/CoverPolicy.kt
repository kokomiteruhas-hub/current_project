package com.localify.app.domain.tags

/**
 * Aturan kompresi sampul otomatis (murni). Gambar yang sudah kecil dan optimal (JPEG/PNG, sisi <= [MAX_EDGE], ukuran <= [TARGET_BYTES]) dipakai apa adanya
 * tanpa kompres ulang. Selain itu: perkecil (rasio aspek tetap, tidak pernah diperbesar) dan kompres JPEG bertahap sampai <= [TARGET_BYTES];
 * bila kualitas terendah belum cukup, sisi diperkecil lagi. PNG bertransparansi tetap PNG (diperkecil saja).
 */
object CoverPolicy {
    const val MAX_EDGE = 1200
    const val MIN_EDGE = 300
    const val TARGET_BYTES = 1_000_000
    /** Batas masukan mentah yang mau diproses (melindungi memori); lebih besar ditolak. */
    const val MAX_INPUT_BYTES = 40 * 1024 * 1024
    val JPEG_QUALITIES = intArrayOf(90, 82, 75, 68, 60, 50)

    fun isPassThrough(mime: String?, width: Int, height: Int, sizeBytes: Int): Boolean =
        (mime == "image/jpeg" || mime == "image/png") && width in 1..MAX_EDGE && height in 1..MAX_EDGE && sizeBytes <= TARGET_BYTES

    /** Ukuran akhir dengan sisi terpanjang <= [maxEdge], rasio aspek tetap, tanpa memperbesar. */
    fun scaled(width: Int, height: Int, maxEdge: Int): Pair<Int, Int> {
        require(width > 0 && height > 0)
        val longest = maxOf(width, height)
        if (longest <= maxEdge) return width to height
        val f = maxEdge.toDouble() / longest
        return maxOf(1, Math.round(width * f).toInt()) to maxOf(1, Math.round(height * f).toInt())
    }

    /** Sisi maksimum percobaan berikutnya setelah semua kualitas gagal; null bila sudah di batas minimum. */
    fun smallerEdge(edge: Int): Int? = if (edge <= MIN_EDGE) null else maxOf(MIN_EDGE, (edge * 0.8).toInt())
}
