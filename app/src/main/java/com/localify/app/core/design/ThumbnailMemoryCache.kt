package com.localify.app.core.design

import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap

/**
 * Cache memori thumbnail video (terbatas): menghindari dekode ulang file thumbnail saat item muncul kembali (Library, Media Feed).
 * Ukuran dibatasi (maks 16 MB atau 1/32 heap) dan otomatis membuang yang paling lama tidak dipakai; kunci memuat lastModified video sehingga
 * thumbnail yang dibuat ulang tidak memakai gambar lama.
 */
object ThumbnailMemoryCache {
    private val cache = object : LruCache<String, ImageBitmap>(maxBytes()) {
        override fun sizeOf(key: String, value: ImageBitmap): Int = value.asAndroidBitmap().allocationByteCount
    }

    private fun maxBytes(): Int = minOf(16 * 1024 * 1024L, Runtime.getRuntime().maxMemory() / 32).toInt()

    fun get(key: String): ImageBitmap? = cache.get(key)
    fun put(key: String, bitmap: ImageBitmap) { cache.put(key, bitmap) }
    fun clear() = cache.evictAll()
}
