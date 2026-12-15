package com.localify.app.domain.video

/** Persegi sederhana (piksel) untuk aturan penempatan; terpisah dari Compose supaya dites JVM. */
data class PRect(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
}

/**
 * Penempatan adaptif jendela mini video (PiP internal Localify; BUKAN PiP sistem Android) yang MENGIKUTI section Playlist Video: acuannya tepi atas section
 * yang terlihat ([sectionTop], koordinat akar; null = section tidak terlihat -> posisi normal kanan-bawah). Semakin banyak section muncul (tepi atas naik),
 * semakin naik jendela mini: bawahnya selalu di atas tepi section (dikurangi margin). Bila ruang vertikal kurang, jendela mengecil proporsional sampai
 * [minScale]; bila tetap tidak muat, null = disembunyikan sementara (pemutaran tetap jalan). Tepi dikuantisasi [STEP] px agar scroll kecil tidak menimbulkan jitter.
 */
object MiniPlacement {
    const val MIN_SCALE = 0.6f
    private const val STEP = 12f

    fun follow(safe: PRect, defW: Float, defH: Float, margin: Float, sectionTop: Float?): PRect? {
        val defBottom = safe.bottom - margin
        val right = safe.right - margin
        if (sectionTop == null) return PRect(right - defW, defBottom - defH, right, defBottom)
        val limit = kotlin.math.floor((sectionTop - margin) / STEP) * STEP
        val bottom = minOf(defBottom, limit)
        val room = bottom - (safe.top + margin)
        if (room <= 0f) return null
        val scale = if (room >= defH) 1f else room / defH
        if (scale < MIN_SCALE) return null
        val w = defW * scale; val h = defH * scale
        return PRect(right - w, bottom - h, right, bottom)
    }
}
