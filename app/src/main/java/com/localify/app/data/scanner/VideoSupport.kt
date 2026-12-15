package com.localify.app.data.scanner

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.Size
import com.localify.app.data.local.dao.VideoDao
import com.localify.app.data.local.entity.Video
import com.localify.app.domain.scanner.CanonicalKey
import com.localify.app.domain.video.PlayabilityResult
import com.localify.app.domain.video.ThumbFile
import com.localify.app.domain.video.ThumbnailPrunePlanner
import com.localify.app.domain.video.VideoPlayability
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject
import javax.inject.Singleton

class VideoMeta(val durationMs: Long = 0L, val width: Int = 0, val height: Int = 0, val readable: Boolean = true)

/** Metadata dasar video (durasi, lebar, tinggi) untuk file SAF; video MediaStore sudah membawanya dari daftar. */
class VideoMetadataExtractor @Inject constructor(@ApplicationContext private val context: Context) {
    fun extract(uri: Uri): VideoMeta {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(context, uri)
            fun num(key: Int): Int = r.extractMetadata(key)?.toIntOrNull() ?: 0
            var w = num(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
            var h = num(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
            val rotation = num(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
            if (rotation == 90 || rotation == 270) { val t = w; w = h; h = t }
            // Video anamorfik (PAR != 1): ukuran tampil dari trek (PAR dan rotasi); cadangan: hitungan retriever di atas.
            VideoTrackReader.read(context, uri)?.let { w = it.width; h = it.height }
            VideoMeta(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L, w, h)
        } catch (e: Exception) {
            VideoMeta(readable = false)
        } finally {
            try { r.release() } catch (_: Exception) { }
        }
    }
}

/** Memeriksa codec trek sebenarnya (bukan hanya ekstensi) lewat MediaExtractor dan daftar dekoder perangkat. */
class VideoFormatChecker @Inject constructor(@ApplicationContext private val context: Context) {
    suspend fun check(uri: String): PlayabilityResult = withContext(Dispatchers.IO) {
        val ex = MediaExtractor()
        try {
            ex.setDataSource(context, Uri.parse(uri), null)
            val video = ArrayList<String>()
            val audio = ArrayList<String>()
            for (i in 0 until ex.trackCount) {
                val mime = ex.getTrackFormat(i).getString(android.media.MediaFormat.KEY_MIME) ?: continue
                when {
                    mime.startsWith("video/") -> video += mime
                    mime.startsWith("audio/") -> audio += mime
                }
            }
            val decoders = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.filter { !it.isEncoder }
            fun has(mime: String) = decoders.any { info -> info.supportedTypes.any { it.equals(mime, ignoreCase = true) } }
            VideoPlayability.evaluate(video, audio, ::has, ::has)
        } catch (e: Exception) {
            PlayabilityResult(false, "Berkas tidak dapat dibaca (rusak atau format tidak dikenal).")
        } finally {
            try { ex.release() } catch (_: Exception) { }
        }
    }
}

/**
 * Thumbnail video di folder cache (bukan filesDir): Android boleh menghapusnya, dan dibuat ulang malas bila hilang.
 * Ukuran kecil (320 px), batas total 100 MB (yang paling lama tidak dipakai dihapus lebih dulu).
 */
@Singleton
class VideoThumbnailStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val videoDao: VideoDao
) {
    private val dir get() = File(context.cacheDir, "video_thumbs").apply { mkdirs() }
    private val gate = Semaphore(2)

    suspend fun get(video: Video): File? = withContext(Dispatchers.IO) {
        val file = File(dir, "${video.id}.jpg")
        if (file.exists() && file.length() > 0) { file.setLastModified(System.currentTimeMillis()); return@withContext file }
        gate.withPermit {
            val bmp = render(video.uri) ?: return@withPermit null
            try {
                FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.JPEG, 80, it) }
                videoDao.updateThumbnailPath(video.id, file.absolutePath)
                file
            } catch (e: Exception) {
                file.delete()
                null
            } finally {
                bmp.recycle()
            }
        }
    }

    private fun render(uri: String): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                return context.contentResolver.loadThumbnail(Uri.parse(uri), Size(WIDTH, WIDTH * 9 / 16), null)
            } catch (_: Exception) { /* jatuh ke pengambilan frame */ }
        }
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(context, Uri.parse(uri))
            val frame = r.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) ?: r.getFrameAtTime(0L) ?: return null
            val h = (frame.height * WIDTH.toFloat() / frame.width).toInt().coerceAtLeast(1)
            if (frame.width <= WIDTH) frame else Bitmap.createScaledBitmap(frame, WIDTH, h, true).also { frame.recycle() }
        } catch (e: Exception) {
            null
        } finally {
            try { r.release() } catch (_: Exception) { }
        }
    }

    fun sizeBytes(): Long = dir.listFiles()?.sumOf { it.length() } ?: 0L

    /** Hapus semua thumbnail (aman: dibuat ulang saat dibutuhkan). Mengembalikan jumlah berkas. */
    fun clear(): Int {
        val files = dir.listFiles() ?: return 0
        return files.count { it.delete() }
    }

    /** Hapus thumbnail milik video yang sudah tidak terlihat, lalu pangkas sampai di bawah batas ukuran. */
    suspend fun prune(): Int = withContext(Dispatchers.IO) {
        val files = dir.listFiles()?.filter { it.extension == "jpg" } ?: return@withContext 0
        val valid = videoDao.getVisibleIds().toSet()
        val plan = ThumbnailPrunePlanner.plan(files.map { ThumbFile(it.nameWithoutExtension, it.length(), it.lastModified()) }, valid)
        plan.count { File(dir, "$it.jpg").delete() }
    }

    private companion object { const val WIDTH = 320 }
}
