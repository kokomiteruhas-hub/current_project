package com.localify.app.playback

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import com.localify.app.widget.calculateSampleSize
import com.localify.app.widget.decodeSampledBitmap
import java.util.concurrent.Executors

/**
 * Pemuat artwork untuk notifikasi dan lock screen: membaca file artwork lokal dengan subsampling
 * (maks ~512 px) agar cover besar tidak memboroskan memori, dan dijalankan di thread terpisah.
 */
@OptIn(UnstableApi::class)
class ArtworkBitmapLoader : BitmapLoader {
    private val executor = MoreExecutors.listeningDecorator(Executors.newSingleThreadExecutor())

    override fun supportsMimeType(mimeType: String): Boolean = mimeType.startsWith("image/")

    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> = executor.submit<Bitmap> {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(data, 0, data.size, bounds)
        val options = BitmapFactory.Options().apply {
            inSampleSize = calculateSampleSize(bounds.outWidth, bounds.outHeight, MAX_PX)
        }
        BitmapFactory.decodeByteArray(data, 0, data.size, options)
            ?: throw IllegalStateException("Gagal decode artwork")
    }

    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> = executor.submit<Bitmap> {
        val path = uri.path ?: throw IllegalArgumentException("URI artwork tidak valid")
        decodeSampledBitmap(path, MAX_PX) ?: throw IllegalStateException("Gagal decode artwork")
    }

    fun release() {
        executor.shutdown()
    }

    private companion object {
        const val MAX_PX = 512
    }
}
