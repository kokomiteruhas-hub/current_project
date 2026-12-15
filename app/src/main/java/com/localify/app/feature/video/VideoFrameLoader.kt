package com.localify.app.feature.video

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Mengambil gambar kecil sebuah video pada posisi tertentu (pratinjau saat menggeser bilah waktu). Hanya membaca berkas;
 * satu retriever dipakai bergantian (Mutex) dan hasil disimpan sebentar per detik agar menggeser bolak-balik cepat.
 */
class VideoFrameLoader(private val context: Context, private val uri: String) {
    private val mutex = Mutex()
    private var retriever: MediaMetadataRetriever? = null
    private var failed = false
    private var outW = 0
    private var outH = 0
    private var durationMs = 0L
    private val cache = LruCache<Long, Bitmap>(24)
    /** Ditutup ([close]) saat layar ditinggalkan; retriever baru dilepas setelah pengambilan yang sedang berjalan selesai. */
    @Volatile private var closed = false

    suspend fun frame(positionMs: Long): Bitmap? = withContext(Dispatchers.IO) {
        mutex.withLock {
            val bmp = if (closed) null else load(positionMs)
            // Ditutup selagi pengambilan berjalan: lepas di sini, di dalam kunci, bukan bersamaan dengan pengambilan.
            if (closed) releaseRetriever()
            bmp
        }
    }

    private fun load(positionMs: Long): Bitmap? {
        val r = open() ?: return null
        // Dekoder perangkat menolak bingkai di batas akhir berkas: pratinjau dibatasi sedikit sebelum akhir.
        val key = if (durationMs > END_MARGIN_MS) minOf(positionMs, durationMs - END_MARGIN_MS) / 1000L else positionMs / 1000L
        cache.get(key)?.let { return it }
        // OPTION_CLOSEST = bingkai tepat di detik itu (tidak menempel ke keyframe yang bisa berjarak 5-10 dtk); lebih lambat karena dekode dari keyframe.
        var bmp = grab(r, key * 1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST)
        if (bmp == null) {
            // Dekoder dapat gagal tanpa exception (hasil null): coba sekali lagi sedikit lebih awal dengan keyframe sebelumnya.
            bmp = grab(r, (key - RETRY_BACK_S).coerceAtLeast(0L) * 1_000_000L, MediaMetadataRetriever.OPTION_PREVIOUS_SYNC)
            android.util.Log.w("VideoFrameLoader", "frame null pada $positionMs ms, ulang -> ${if (bmp != null) "berhasil" else "gagal"}")
        }
        if (bmp != null) cache.put(key, bmp)
        return bmp
    }

    private fun grab(r: MediaMetadataRetriever, us: Long, option: Int): Bitmap? = runCatching {
        if (Build.VERSION.SDK_INT >= 27 && outW > 0 && outH > 0) {
            r.getScaledFrameAtTime(us, option, outW, outH)
        } else {
            r.getFrameAtTime(us, option)?.let { scaleDown(it) }
        }
    }.onFailure { android.util.Log.w("VideoFrameLoader", "frame gagal pada ${us / 1000} ms", it) }.getOrNull()

    private fun open(): MediaMetadataRetriever? {
        if (failed) return null
        retriever?.let { return it }
        return try {
            val r = MediaMetadataRetriever()
            r.setDataSource(context, Uri.parse(uri))
            val w = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val h = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val rot = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            durationMs = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val (dw, dh) = if (rot % 180 == 90) h to w else w to h
            if (dw > 0 && dh > 0) {
                val scale = MAX_W.toFloat() / dw
                outW = MAX_W
                outH = (dh * scale).toInt().coerceAtLeast(1)
            }
            retriever = r
            r
        } catch (e: Exception) {
            android.util.Log.w("VideoFrameLoader", "tidak bisa membuka $uri", e)
            failed = true
            null
        }
    }

    private fun scaleDown(src: Bitmap): Bitmap {
        if (src.width <= MAX_W) return src
        val h = (src.height * (MAX_W.toFloat() / src.width)).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(src, MAX_W, h, true).also { if (it !== src) src.recycle() }
    }

    /** Aman dipanggil kapan pun: bila pengambilan sedang berjalan, retriever dilepas oleh [frame] setelah pengambilan itu selesai. */
    fun close() {
        closed = true
        if (mutex.tryLock()) {
            try { releaseRetriever() } finally { mutex.unlock() }
        }
    }

    private fun releaseRetriever() {
        runCatching { retriever?.release() }
        retriever = null
        cache.evictAll()
    }

    private companion object {
        const val MAX_W = 320
        const val END_MARGIN_MS = 1500L
        const val RETRY_BACK_S = 2L
    }
}
