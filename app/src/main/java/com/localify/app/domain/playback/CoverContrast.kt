package com.localify.app.domain.playback

import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Rata-rata luminans dan keramaian (sebaran luminans) di sebuah bagian vertikal sampul. */
data class RegionStats(val mean: Float, val busy: Float)

/** Luminans sampul per pita horizontal (atas ke bawah), dihitung dari bitmap kecil yang sudah ada; tanpa decode tambahan. */
class CoverBands(val mean: FloatArray, val std: FloatArray) {
    /** Statistik untuk bagian vertikal [from]..[to] (0..1 dari tinggi sampul). */
    fun region(from: Float, to: Float): RegionStats {
        val n = mean.size
        val a = (from.coerceIn(0f, 1f) * n).toInt().coerceIn(0, n - 1)
        val b = (kotlin.math.ceil(to.coerceIn(0f, 1f) * n).toInt()).coerceIn(a + 1, n)
        var sum = 0f; var maxStd = 0f
        for (i in a until b) { sum += mean[i]; maxStd = max(maxStd, std[i]) }
        val m = sum / (b - a)
        var v = 0f
        for (i in a until b) v += (mean[i] - m) * (mean[i] - m)
        val between = sqrt(v / (b - a))
        return RegionStats(m, max(maxStd, between))
    }

    companion object { const val N = 8 }
}

/**
 * Keterlihatan visualizer di atas sampul: warna batang disetel agar kontras terhadap area sampul di belakangnya, dan hanya bila sampul ramai
 * muncul scrim lembut. Fungsi murni (tanpa Android) supaya bisa dites di JVM.
 */
object CoverContrast {
    /** Kontras minimum objek grafis (WCAG 1.4.11). */
    const val TARGET = 3.0
    /** Keramaian di bawah ini dianggap rata: tanpa scrim. */
    const val BUSY_FREE = 0.10f
    const val MAX_SCRIM = 0.45f

    /** [px] = piksel ARGB sampul ([w] x [h]). null bila kosong. */
    fun analyze(px: IntArray, w: Int, h: Int): CoverBands? {
        if (w <= 0 || h <= 0 || px.size < w * h) return null
        val n = CoverBands.N
        val mean = FloatArray(n); val std = FloatArray(n)
        for (band in 0 until n) {
            val y0 = band * h / n; val y1 = max(y0 + 1, (band + 1) * h / n).coerceAtMost(h)
            var s = 0.0; var s2 = 0.0; var c = 0
            for (y in y0 until y1) for (x in 0 until w) {
                val p = px[y * w + x]
                if ((p ushr 24) < 128) continue
                val l = AuroraPalette.luminance(CoverTint((p shr 16) and 0xFF, (p shr 8) and 0xFF, p and 0xFF))
                s += l; s2 += l * l; c++
            }
            if (c == 0) { mean[band] = 0f; std[band] = 0f; continue }
            val m = s / c
            mean[band] = m.toFloat(); std[band] = sqrt(max(0.0, s2 / c - m * m)).toFloat()
        }
        return CoverBands(mean, std)
    }

    /** Bagian vertikal sampul yang ditutup visualizer pada slot sampul menurut posisi dan ukuran. */
    fun regionFor(position: VisualizerPosition, size: VisualizerSize): Pair<Float, Float> {
        val f = size.fraction
        return when (position) {
            VisualizerPosition.TOP -> 0f to f
            VisualizerPosition.CENTER -> (0.5f - f / 2f) to (0.5f + f / 2f)
            else -> (1f - f) to 1f
        }
    }

    /** Menyetel nada [c] (menggelapkan atau mencerahkan, hue dipertahankan) sampai kontras terhadap luminans latar [bg] minimal [TARGET]. */
    fun adaptTone(c: CoverTint, bg: Double): CoverTint {
        if (contrast(c, bg) >= TARGET) return c
        val darkFirst = bg > 0.35
        val order = if (darkFirst) listOf(0.0, 255.0) else listOf(255.0, 0.0)
        var best: CoverTint? = null; var bestStep = Int.MAX_VALUE
        for (target in order) {
            for (step in 1..20) {
                val k = step / 20.0
                val t = mix(c, target, k)
                if (contrast(t, bg) >= TARGET) { if (step < bestStep) { best = t; bestStep = step }; break }
            }
        }
        return best ?: c
    }

    /** Menyetel dua warna Kapsul/gaya dan pendar terhadap [region]; kontras di tengah area terjamin >= [TARGET] kecuali sampul tepat di tengah-tengah terang. */
    fun adapt(colors: AuroraColors, region: RegionStats): AuroraColors {
        val bg = region.mean.toDouble()
        return AuroraColors(adaptTone(colors.low, bg), adaptTone(colors.high, bg), adaptTone(colors.glow, bg))
    }

    /** Alfa scrim: 0 untuk sampul rata; naik menurut keramaian; dibatasi [MAX_SCRIM] supaya sampul tetap fokus. */
    fun scrimAlpha(region: RegionStats): Float = ((region.busy - BUSY_FREE) * 1.5f).coerceIn(0f, MAX_SCRIM)

    /** Scrim gelap bila batang lebih terang dari sampul di belakangnya, selain itu terang. */
    fun scrimIsDark(bars: CoverTint, region: RegionStats): Boolean = AuroraPalette.luminance(bars) >= region.mean

    fun contrast(c: CoverTint, bg: Double): Double {
        val a = AuroraPalette.luminance(c) + 0.05; val b = bg + 0.05
        return max(a, b) / min(a, b)
    }

    private fun mix(c: CoverTint, target: Double, k: Double): CoverTint =
        CoverTint((c.r + (target - c.r) * k).toInt().coerceIn(0, 255), (c.g + (target - c.g) * k).toInt().coerceIn(0, 255), (c.b + (target - c.b) * k).toInt().coerceIn(0, 255))
}
