package com.localify.app.domain.playback

import kotlin.math.max
import kotlin.math.min

/** Warna dominan sampul (RGB 0..255) untuk latar dan batang visualizer. */
data class CoverTint(val r: Int, val g: Int, val b: Int)

/**
 * Mencari warna dominan dari piksel ARGB sampul (sudah dikecilkan): rata-rata berbobot kejenuhan x kecerahan sehingga warna mencolok
 * menang atas abu-abu, hitam, dan putih. Murni Kotlin. null = sampul nyaris tanpa warna (abu-abu/hitam/putih): pakai warna tema.
 */
object CoverColors {
    fun dominant(pixels: IntArray): CoverTint? {
        var wr = 0.0; var wg = 0.0; var wb = 0.0; var wSum = 0.0
        for (p in pixels) {
            if ((p ushr 24) < 128) continue
            val r = (p shr 16) and 0xFF; val g = (p shr 8) and 0xFF; val b = p and 0xFF
            val mx = max(r, max(g, b)); val mn = min(r, min(g, b))
            if (mx < 40) continue // terlalu gelap
            val sat = (mx - mn).toDouble() / mx
            val w = sat * sat * (mx / 255.0)
            wr += r * w; wg += g * w; wb += b * w; wSum += w
        }
        if (wSum / pixels.size.coerceAtLeast(1) < 0.01) return null
        return CoverTint((wr / wSum).toInt(), (wg / wSum).toInt(), (wb / wSum).toInt())
    }

    /** Warna batang: dicerahkan seperlunya agar terlihat di atas latar gelap. */
    fun bright(t: CoverTint): CoverTint {
        val mx = max(t.r, max(t.g, t.b)).coerceAtLeast(1)
        val k = if (mx < 200) 200f / mx else 1f
        fun c(v: Int) = (v * k).toInt().coerceIn(0, 255)
        return CoverTint(c(t.r), c(t.g), c(t.b))
    }

    /** Warna latar: gelap dan pekat dari warna sampul. */
    fun backdrop(t: CoverTint): CoverTint = CoverTint((t.r * 0.28f).toInt(), (t.g * 0.28f).toInt(), (t.b * 0.28f).toInt())
}
