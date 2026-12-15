package com.localify.app.data.scanner

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import com.localify.app.widget.calculateSampleSize
import java.io.ByteArrayOutputStream
import java.io.File
import javax.inject.Inject

class ExtractedMetadata(
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val albumArtist: String? = null,
    val durationMs: Long = 0L,
    val trackNumber: Int? = null,
    val year: Int? = null,
    val genre: String? = null,
    val artwork: ByteArray? = null,
    /** false jika decoder perangkat gagal membaca file (lagu tetap dicatat dengan nama file). */
    val readable: Boolean = true
)

class MetadataExtractor @Inject constructor(@ApplicationContext private val context: Context) {

    fun extract(uri: Uri): ExtractedMetadata {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            fun text(key: Int): String? = retriever.extractMetadata(key)?.trim()?.takeIf { it.isNotEmpty() }
            ExtractedMetadata(
                title = text(MediaMetadataRetriever.METADATA_KEY_TITLE),
                artist = text(MediaMetadataRetriever.METADATA_KEY_ARTIST),
                album = text(MediaMetadataRetriever.METADATA_KEY_ALBUM),
                albumArtist = text(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST),
                durationMs = text(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L,
                trackNumber = parseTrackNumber(text(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER)),
                year = parseYear(text(MediaMetadataRetriever.METADATA_KEY_YEAR) ?: text(MediaMetadataRetriever.METADATA_KEY_DATE)),
                genre = text(MediaMetadataRetriever.METADATA_KEY_GENRE),
                artwork = retriever.embeddedPicture
            )
        } catch (e: Exception) {
            ExtractedMetadata(readable = false)
        } finally {
            try { retriever.release() } catch (_: Exception) { }
        }
    }
}

/** Menyimpan artwork sebagai file di penyimpanan internal app (bukan BLOB di database). */
class ArtworkStore @Inject constructor(@ApplicationContext private val context: Context) {
    fun save(key: String, bytes: ByteArray, overwrite: Boolean = false): String? = try {
        val dir = File(context.filesDir, "artwork").apply { mkdirs() }
        val file = File(dir, "$key.img")
        if (overwrite || !file.exists()) file.writeBytes(downscale(bytes))
        file.absolutePath
    } catch (e: Exception) {
        null
    }

    /** Cover embedded bisa berukuran besar (3000+ px); simpan maks ~1024 px agar hemat disk dan decode. */
    private fun downscale(bytes: ByteArray): ByteArray {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val width = bounds.outWidth
        val height = bounds.outHeight
        if (width <= 0 || height <= 0 || maxOf(width, height) <= MAX_ARTWORK_PX) return bytes
        val options = BitmapFactory.Options().apply { inSampleSize = calculateSampleSize(width, height, MAX_ARTWORK_PX) }
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return bytes
        return try {
            ByteArrayOutputStream().use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
                out.toByteArray()
            }
        } finally {
            bitmap.recycle()
        }
    }

    private companion object {
        const val MAX_ARTWORK_PX = 1024
    }
}
