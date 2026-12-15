package com.localify.app.domain.video

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Pratinjau perkiraan Video Enhancement di CPU untuk gambar sampel (thumbnail video) di jendela pengaturan: PORT dari fragment shader
 * ([com.localify.app.playback.enhance.EnhanceShaders]) dengan urutan dan rumus yang sama (denoise bilateral 3x3 -> unsharp luma -> brightness/gamma -> kontras S-curve -> vibrance).
 * Murni (tanpa Android) supaya dapat dites di JVM; hanya dipakai di jendela pengaturan, tidak memengaruhi pemutaran. Hasil di video bisa sedikit berbeda (GPU, ukuran piksel).
 */
object EnhanceSample {
    /** [src] piksel ARGB berukuran [w]x[h]; mengembalikan ARGB baru. [p].mask == 0 mengembalikan salinan apa adanya. */
    fun apply(src: IntArray, w: Int, h: Int, p: EnhanceParams): IntArray {
        if (p.mask == 0 || w <= 0 || h <= 0) return src.copyOf()
        val sharp = p.mask and EnhanceParams.SHARPEN != 0
        val denoise = p.mask and EnhanceParams.DENOISE != 0
        val contrast = p.mask and EnhanceParams.CONTRAST != 0
        val color = p.mask and EnhanceParams.COLOR != 0
        val bg = p.mask and EnhanceParams.BRIGHT_GAMMA != 0
        val spatial = sharp || denoise
        val out = IntArray(w * h)
        val r = FloatArray(9); val g = FloatArray(9); val b = FloatArray(9); val l = FloatArray(9)
        for (y in 0 until h) for (x in 0 until w) {
            var cr: Float; var cg: Float; var cb: Float
            if (spatial) {
                var k = 0
                for (dy in -1..1) for (dx in -1..1) {
                    val px = src[(y + dy).coerceIn(0, h - 1) * w + (x + dx).coerceIn(0, w - 1)]
                    r[k] = ((px shr 16) and 255) / 255f; g[k] = ((px shr 8) and 255) / 255f; b[k] = (px and 255) / 255f
                    l[k] = lum(r[k], g[k], b[k]); k++
                }
                cr = r[4]; cg = g[4]; cb = b[4]
            } else {
                val px = src[y * w + x]
                cr = ((px shr 16) and 255) / 255f; cg = ((px shr 8) and 255) / 255f; cb = (px and 255) / 255f
            }
            if (denoise) {
                val lc = l[4]
                val sg = 0.025f + 0.11f * p.denoise; val inv = 1f / (2f * sg * sg)
                // bobot spasial: tengah 4, sisi 2, sudut 1 (tengah = indeks 4)
                val sw = floatArrayOf(1f, 2f, 1f, 2f, 0f, 2f, 1f, 2f, 1f)
                var wsum = 4f; var ar = cr * 4f; var ag = cg * 4f; var ab = cb * 4f
                for (k in 0 until 9) if (k != 4) {
                    val wk = sw[k] * exp(-(l[k] - lc) * (l[k] - lc) * inv)
                    wsum += wk; ar += r[k] * wk; ag += g[k] * wk; ab += b[k] * wk
                }
                val mixv = min(1f, 0.4f + 0.8f * p.denoise)
                cr += (ar / wsum - cr) * mixv; cg += (ag / wsum - cg) * mixv; cb += (ab / wsum - cb) * mixv
            }
            if (sharp) {
                val lcs = lum(cr, cg, cb)
                val blur = (4f * lcs + 2f * (l[1] + l[3] + l[5] + l[7]) + (l[0] + l[2] + l[6] + l[8])) / 16f
                var d = lcs - blur
                val ad = max(abs(d) - 0.006f, 0f); d = Math.signum(d) * ad
                var ln = lcs + d * (p.sharpen * 1.6f)
                val mn = min(min(min(l[1], l[3]), min(l[5], l[7])), lcs); val mx = max(max(max(l[1], l[3]), max(l[5], l[7])), lcs)
                ln = ln.coerceIn(mn - 0.04f, mx + 0.04f)
                val dl = ln - lcs
                cr += dl; cg += dl; cb += dl
            }
            if (bg || contrast || color) { cr = cr.coerceIn(0f, 1f); cg = cg.coerceIn(0f, 1f); cb = cb.coerceIn(0f, 1f) }
            if (bg) {
                val ig = 1f / p.gamma
                cr = cr.pow(ig); cg = cg.pow(ig); cb = cb.pow(ig)
                cr += p.brightness * 2f * cr * (1f - cr); cg += p.brightness * 2f * cg * (1f - cg); cb += p.brightness * 2f * cb * (1f - cb)
            }
            if (contrast) {
                val lk = lum(cr, cg, cb).coerceIn(0f, 1f)
                val sk = lk * lk * (3f - 2f * lk)
                val pr = smoothstep(0.02f, 0.16f, lk) * (1f - smoothstep(0.86f, 0.99f, lk))
                val dl = (lk + (sk - lk) * (p.contrast * 0.6f * pr)) - lk
                cr += dl; cg += dl; cb += dl
            }
            if (color) {
                val lv = lum(cr, cg, cb)
                val sat = max(cr, max(cg, cb)) - min(cr, min(cg, cb))
                val skin = (if (cg <= cr) 1f else 0f) * (if (cb <= cg) 1f else 0f) * smoothstep(0.06f, 0.18f, cr - cb) * (1f - smoothstep(0.40f, 0.65f, cr - cb))
                val gv = p.color * (0.15f + 0.5f * (1f - sat) * (1f - 0.6f * skin))
                cr = lv + (cr - lv) * (1f + gv); cg = lv + (cg - lv) * (1f + gv); cb = lv + (cb - lv) * (1f + gv)
            }
            val or = (cr.coerceIn(0f, 1f) * 255f + 0.5f).toInt(); val og = (cg.coerceIn(0f, 1f) * 255f + 0.5f).toInt(); val ob = (cb.coerceIn(0f, 1f) * 255f + 0.5f).toInt()
            out[y * w + x] = (0xFF shl 24) or (or shl 16) or (og shl 8) or ob
        }
        return out
    }

    private fun lum(r: Float, g: Float, b: Float) = 0.2126f * r + 0.7152f * g + 0.0722f * b
    private fun smoothstep(e0: Float, e1: Float, x: Float): Float { val t = ((x - e0) / (e1 - e0)).coerceIn(0f, 1f); return t * t * (3f - 2f * t) }
}
