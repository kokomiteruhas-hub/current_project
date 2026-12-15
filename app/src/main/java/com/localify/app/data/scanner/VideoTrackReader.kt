package com.localify.app.data.scanner

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import com.localify.app.domain.video.VideoDisplayDimensions

/** Ukuran tampil trek video pertama (setelah PAR dan rotasi), dibaca dari MediaExtractor. */
class VideoTrackDims(val width: Int, val height: Int)

object VideoTrackReader {
    // Nilai KEY_PIXEL_ASPECT_RATIO_WIDTH/HEIGHT (API 30); string literal supaya aman di minSdk 26 (bila tidak ada, PAR dianggap 1).
    private const val KEY_SAR_W = "sar-width"
    private const val KEY_SAR_H = "sar-height"

    fun intOf(f: MediaFormat, key: String): Int? = if (f.containsKey(key)) try { f.getInteger(key) } catch (_: Exception) { null } else null

    /** Ukuran tampil dari satu [MediaFormat] trek video; null bila ukuran tersimpan tidak valid. */
    fun displayOf(f: MediaFormat): VideoTrackDims? {
        val w = intOf(f, MediaFormat.KEY_WIDTH) ?: return null
        val h = intOf(f, MediaFormat.KEY_HEIGHT) ?: return null
        val rot = intOf(f, MediaFormat.KEY_ROTATION) ?: 0
        return VideoDisplayDimensions.of(w, h, intOf(f, KEY_SAR_W), intOf(f, KEY_SAR_H), rot)?.let { VideoTrackDims(it.first, it.second) }
    }

    /** Baca dari berkas; null bila tidak terbaca atau tanpa trek video (pemanggil memakai cadangan). */
    fun read(context: Context, uri: Uri): VideoTrackDims? {
        val ex = MediaExtractor()
        return try {
            ex.setDataSource(context, uri, null)
            (0 until ex.trackCount).firstNotNullOfOrNull { i ->
                val f = ex.getTrackFormat(i)
                if (f.getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true) displayOf(f) else null
            }
        } catch (_: Exception) {
            null
        } finally {
            try { ex.release() } catch (_: Exception) { }
        }
    }

    /** PAR (pembilang, penyebut) dari format, untuk tampilan informasi. */
    fun parOf(f: MediaFormat): Pair<Int, Int>? {
        val n = intOf(f, KEY_SAR_W); val d = intOf(f, KEY_SAR_H)
        return if (n != null && d != null && n > 0 && d > 0) n to d else null
    }
}
