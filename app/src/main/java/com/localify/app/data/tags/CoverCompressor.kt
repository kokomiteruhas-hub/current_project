package com.localify.app.data.tags

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.media.ExifInterface
import com.localify.app.domain.tags.CoverImage
import com.localify.app.domain.tags.CoverPolicy
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

/**
 * Menyiapkan gambar sampul dari salinan di memori (file sumber pengguna tidak pernah diubah). Aturan di [CoverPolicy]:
 * gambar kecil dan optimal dipakai apa adanya; selain itu diperkecil (rasio aspek tetap) dan dikompres JPEG bertahap hingga <= ~1 MB;
 * PNG bertransparansi tetap PNG. Mengembalikan [Result.failure] bila gambar tidak valid atau tidak dapat dikompres dengan aman.
 */
object CoverCompressor {
    fun prepare(bytes: ByteArray): Result<CoverImage> = runCatching {
        if (bytes.isEmpty() || bytes.size > CoverPolicy.MAX_INPUT_BYTES) error("Gambar kosong atau terlalu besar.")
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val w = bounds.outWidth; val h = bounds.outHeight; val mime = bounds.outMimeType
        if (w <= 0 || h <= 0) error("Bukan gambar yang valid.")
        val orientation = if (mime == "image/jpeg") runCatching {
            ExifInterface(ByteArrayInputStream(bytes)).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL) else ExifInterface.ORIENTATION_NORMAL
        if (orientation == ExifInterface.ORIENTATION_NORMAL && CoverPolicy.isPassThrough(mime, w, h, bytes.size)) return@runCatching CoverImage(bytes, mime, w, h)

        // Dekode hemat memori: sisi terpanjang tidak jauh di atas batas.
        var sample = 1
        while (maxOf(w, h) / (sample * 2) >= CoverPolicy.MAX_EDGE) sample *= 2
        val src = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample }) ?: error("Gambar tidak dapat didekode.")
        val oriented = rotate(src, orientation)
        val alpha = oriented.hasAlpha() && (mime == "image/png" || mime == "image/webp" || mime == "image/gif")
        var edge = minOf(CoverPolicy.MAX_EDGE, maxOf(oriented.width, oriented.height))
        var last: CoverImage? = null
        try {
            while (true) {
                val (sw, sh) = CoverPolicy.scaled(oriented.width, oriented.height, edge)
                val scaled = if (sw == oriented.width && sh == oriented.height) oriented else Bitmap.createScaledBitmap(oriented, sw, sh, true)
                try {
                    if (alpha) {
                        val b = encode(scaled, Bitmap.CompressFormat.PNG, 100)
                        last = CoverImage(b, "image/png", sw, sh)
                        if (b.size <= CoverPolicy.TARGET_BYTES) return@runCatching last
                    } else {
                        val flat = flatten(scaled)
                        try {
                            for (q in CoverPolicy.JPEG_QUALITIES) {
                                val b = encode(flat, Bitmap.CompressFormat.JPEG, q)
                                last = CoverImage(b, "image/jpeg", sw, sh)
                                if (b.size <= CoverPolicy.TARGET_BYTES) return@runCatching last
                            }
                        } finally { if (flat !== scaled) flat.recycle() }
                    }
                } finally { if (scaled !== oriented) scaled.recycle() }
                edge = CoverPolicy.smallerEdge(edge) ?: break
            }
            // Target ~1 MB tidak tercapai di sisi minimum: terima hasil terkecil bila masih wajar, selain itu gagal (tidak menulis hasil tidak valid).
            last?.takeIf { it.bytes.size <= 2 * CoverPolicy.TARGET_BYTES } ?: error("Gambar tidak dapat dikompres ke ukuran yang aman.")
        } finally {
            if (oriented !== src) oriented.recycle()
            src.recycle()
        }
    }

    private fun encode(b: Bitmap, f: Bitmap.CompressFormat, q: Int): ByteArray = ByteArrayOutputStream().also { if (!b.compress(f, q, it)) error("Kompresi gagal.") }.toByteArray()

    /** JPEG tanpa alpha: piksel transparan diletakkan di atas putih. */
    private fun flatten(b: Bitmap): Bitmap {
        if (!b.hasAlpha()) return b
        val out = Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888)
        Canvas(out).apply { drawColor(android.graphics.Color.WHITE); drawBitmap(b, 0f, 0f, null) }
        return out
    }

    private fun rotate(b: Bitmap, orientation: Int): Bitmap {
        val m = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { m.postRotate(90f); m.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_TRANSVERSE -> { m.postRotate(270f); m.postScale(-1f, 1f) }
            else -> return b
        }
        return Bitmap.createBitmap(b, 0, 0, b.width, b.height, m, true)
    }
}
