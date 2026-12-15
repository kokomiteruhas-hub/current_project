package com.localify.app.domain.video

/** Menilai thumbnail layak tampil atau "kosong" (hampir seluruhnya hitam). Murni; pengambilan piksel ada di lapisan UI. */
object ThumbnailQuality {
    private const val DARK_LUMA = 24
    private const val BLANK_DARK_FRACTION = 0.9

    /** [lumas] = kecerahan 0..255 per piksel sampel. Kosong bila daftar kosong atau >= 90% piksel gelap. */
    fun isBlank(lumas: IntArray): Boolean {
        if (lumas.isEmpty()) return true
        val dark = lumas.count { it < DARK_LUMA }
        return dark.toDouble() / lumas.size >= BLANK_DARK_FRACTION
    }
}
