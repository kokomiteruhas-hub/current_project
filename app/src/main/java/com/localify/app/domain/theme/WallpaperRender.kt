package com.localify.app.domain.theme

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Aturan murni rendering wallpaper (10.1d-2A, dites JVM): transformasi zoom/posisi, color matrix saturasi+kecerahan, opacity, luma efektif untuk scrim, dan
 * parameter blur cadangan untuk API 26-30. Semua berasal dari [BackgroundSpec] yang sama (tanpa model baru); nilai default menghasilkan tampilan lama (tanpa transformasi/filter).
 */
object WallpaperRender {
    /** Skala + geser (px, pasca-skala, terhadap pusat). [identity] = tidak perlu `graphicsLayer`. */
    data class Xform(val scale: Float, val tx: Float, val ty: Float) {
        val identity get() = scale == 1f && tx == 0f && ty == 0f
    }

    val IDENTITY = Xform(1f, 0f, 0f)

    /**
     * Zoom [BackgroundSpec.zoom] terhadap pusat + posisi [BackgroundSpec.offsetX]/[BackgroundSpec.offsetY] (-1..1; positif = tampilan bergeser ke sisi kanan/bawah gambar).
     * Ukuran tampil dasar: FIT = gambar utuh yang muat di wadah; FILL = lapisan seukuran wadah (gambar sudah dipotong tengah), lalu dikali zoom. Geser dibatasi `(ukuranTampil - wadah) / 2` per sumbu, jadi tepi
     * gambar TIDAK pernah masuk ke dalam wadah (tanpa tepi kosong) pada FILL maupun FIT; pada FIT yang belum menutup wadah (mis. zoom 1) sumbu itu tetap di tengah.
     * Ukuran gambar 0/tidak diketahui memakai ukuran wadah. Nilai spec dijepit ulang agar aman terhadap data lama/rusak.
     */
    fun transform(spec: BackgroundSpec, containerW: Float, containerH: Float, imageW: Int, imageH: Int): Xform {
        if (containerW <= 0f || containerH <= 0f) return IDENTITY
        val s = spec.clamped()
        val dispW: Float; val dispH: Float
        if (s.fit == WallpaperFit.FIT && imageW > 0 && imageH > 0) {
            // FIT: lapisan gambar adalah gambar utuh yang muat di wadah, jadi rentang dihitung dari ukuran tampil gambar.
            val base = min(containerW / imageW, containerH / imageH)
            dispW = imageW * base; dispH = imageH * base
        } else {
            // FILL (dan ukuran gambar tidak diketahui): gambar yang digambar sudah dipotong tengah seukuran wadah, jadi rentang = wadah * (zoom - 1) / 2; pada zoom 1 tidak ada geser.
            dispW = containerW; dispH = containerH
        }
        val rangeX = max(0f, (dispW * s.zoom - containerW) / 2f)
        val rangeY = max(0f, (dispH * s.zoom - containerH) / 2f)
        return Xform(s.zoom, -s.offsetX * rangeX, -s.offsetY * rangeY)
    }

    /**
     * Gestur langsung (10.1d-2B): [zoomFactor] mengalikan zoom (dijepit 1..4); [panX]/[panY] (px, arah gerak jari) menggeser gambar. Hasilnya dikonversi balik ke
     * offset ternormalisasi memakai rentang yang SAMA dengan [transform] (jadi tidak pernah melewati tepi); sumbu tanpa rentang kembali ke 0.
     */
    fun applyGesture(spec: BackgroundSpec, panX: Float, panY: Float, zoomFactor: Float, cw: Float, ch: Float, iw: Int, ih: Int): BackgroundSpec {
        val s = spec.clamped()
        if (cw <= 0f || ch <= 0f) return s
        val cur = transform(s, cw, ch, iw, ih)
        val z = (s.zoom * zoomFactor).coerceIn(1f, 4f)
        val next = s.copy(zoom = z)
        val probe = transform(next.copy(offsetX = 1f, offsetY = 1f), cw, ch, iw, ih) // tx = -rangeX, ty = -rangeY
        val rx = -probe.tx; val ry = -probe.ty
        val ox = if (rx > 0f) (-(cur.tx + panX) / rx).coerceIn(-1f, 1f) else 0f
        val oy = if (ry > 0f) (-(cur.ty + panY) / ry).coerceIn(-1f, 1f) else 0f
        return next.copy(offsetX = ox, offsetY = oy).clamped()
    }

    fun saturationFactor(spec: BackgroundSpec) = spec.clamped().saturation / 100f

    /** Kecerahan sebagai pengali (0,5..1,5): -50 -> 0,5; 0 -> 1; +50 -> 1,5. Hitam tetap hitam. */
    fun brightnessScale(spec: BackgroundSpec) = 1f + spec.clamped().brightness / 100f

    fun opacityFactor(spec: BackgroundSpec) = spec.clamped().opacity / 100f

    fun hasColorEffect(spec: BackgroundSpec): Boolean { val s = spec.clamped(); return s.saturation != 100 || s.brightness != 0 }

    /**
     * ColorMatrix Android 4x5 (baris-utama, 20 elemen) = saturasi lalu kecerahan, atau null bila keduanya default (tidak ada filter, hasil identik dengan versi lama).
     * Saturasi memakai bobot luma Rec.601 seperti `ColorMatrix.setToSaturation`.
     */
    fun colorMatrix(spec: BackgroundSpec): FloatArray? {
        if (!hasColorEffect(spec)) return null
        val sat = saturationFactor(spec); val k = brightnessScale(spec)
        val ir = 0.213f * (1 - sat); val ig = 0.715f * (1 - sat); val ib = 0.072f * (1 - sat)
        // baris R, G, B = (saturasi) * k ; baris A tetap
        return floatArrayOf(
            (ir + sat) * k, ig * k, ib * k, 0f, 0f,
            ir * k, (ig + sat) * k, ib * k, 0f, 0f,
            ir * k, ig * k, (ib + sat) * k, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
    }

    /**
     * Luminans efektif wallpaper sesudah penyesuaian, untuk scrim: kecerahan menggeser luminans (pengali sRGB k -> k^2,2 pada luminans linear). Opacity TIDAK ikut dihitung:
     * opacity dipasang sebagai alpha pada GRUP (gambar + scrim) sehingga kekuatan wallpaper = opacity x (1 - scrim) linear dan monoton; mencampur opacity ke luma sebelumnya
     * membuat scrim menipis lebih cepat daripada opacity (wallpaper tampak lebih jelas di opacity menengah daripada 100%). [bgLuma] dipertahankan demi kompatibilitas pemanggil.
     * Saturasi dan blur diabaikan (hampir tidak mengubah rata-rata luminans); zoom/crop tidak diketahui tanpa decode ulang, sehingga rata-rata gambar utuh dipakai (scrim sudah pesimis).
     */
    @Suppress("UNUSED_PARAMETER")
    fun effectiveLuma(luma: Float, spec: BackgroundSpec, bgLuma: Float): Float {
        val k = brightnessScale(spec).toDouble().pow(2.2)
        return (luma * k).coerceIn(0.0, 1.0).toFloat()
    }

    // ---------- blur ----------
    /** Radius blur (dp) untuk `Modifier.blur` di API 31+; skala 1:1 dengan [BackgroundSpec.blur] (0..25). */
    fun blurDp(spec: BackgroundSpec) = spec.clamped().blur.toFloat()

    /** Sisi terpanjang bitmap kecil untuk blur cadangan API 26-30: detail tidak diperlukan pada gambar kabur, memori kecil (<= ~0,5 MB). */
    const val FALLBACK_SIDE = 360

    /** Radius box-blur (px pada bitmap [FALLBACK_SIDE]) yang setara tingkat [blur] pada layar sekitar 360 dp lebar; minimal 1 bila blur > 0. */
    fun fallbackRadiusPx(blur: Int): Int = if (blur <= 0) 0 else max(1, (blur.coerceIn(0, 25) * FALLBACK_SIDE / 360f).roundToInt())

    /** Kunci cache transformasi blur cadangan. */
    fun fallbackKey(radiusPx: Int) = "wallpaper-boxblur-$radiusPx"
}

/** Box blur murni pada piksel ARGB (3 lintasan per sumbu ~ Gaussian), tepi dijepit (tanpa tepi gelap). Dipakai cadangan blur API 26-30 pada bitmap kecil. */
object BoxBlur {
    fun blur(pixels: IntArray, w: Int, h: Int, radius: Int, passes: Int = 3): IntArray {
        require(pixels.size >= w * h) { "pixel kurang" }
        if (radius <= 0 || w <= 0 || h <= 0) return pixels.copyOf(w * h)
        var src = pixels.copyOf(w * h); var dst = IntArray(w * h)
        repeat(passes) {
            axis(src, dst, w, h, radius, horizontal = true); var t = src; src = dst; dst = t
            axis(src, dst, w, h, radius, horizontal = false); t = src; src = dst; dst = t
        }
        return src
    }

    private fun axis(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int, horizontal: Boolean) {
        val lines = if (horizontal) h else w; val len = if (horizontal) w else h
        val div = 2 * r + 1
        for (l in 0 until lines) {
            fun idx(i: Int) = if (horizontal) l * w + i.coerceIn(0, len - 1) else i.coerceIn(0, len - 1) * w + l
            var a = 0; var rr = 0; var g = 0; var b = 0
            for (i in -r..r) { val p = src[idx(i)]; a += p ushr 24; rr += (p shr 16) and 0xFF; g += (p shr 8) and 0xFF; b += p and 0xFF }
            for (i in 0 until len) {
                val o = if (horizontal) l * w + i else i * w + l
                dst[o] = ((a / div) shl 24) or ((rr / div) shl 16) or ((g / div) shl 8) or (b / div)
                val add = src[idx(i + r + 1)]; val rem = src[idx(i - r)]
                a += (add ushr 24) - (rem ushr 24); rr += ((add shr 16) and 0xFF) - ((rem shr 16) and 0xFF)
                g += ((add shr 8) and 0xFF) - ((rem shr 8) and 0xFF); b += (add and 0xFF) - (rem and 0xFF)
            }
        }
    }
}
