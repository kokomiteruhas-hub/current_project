package com.localify.app.feature.feed

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.localify.app.domain.feed.FramePreview
import com.localify.app.domain.repository.VideoItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.random.Random

/**
 * Preview rangkaian frame untuk kartu video feed: MAKSIMAL SATU aktif; frame diambil satu per satu (MediaMetadataRetriever, sinkron-terdekat,
 * ukuran kecil) di IO tanpa player/decoder tambahan yang tertahan; retriever dilepas dan bitmap didaur ulang saat selesai atau dibatalkan.
 * Berjalan sekali sepanjang durasi lalu kembali ke thumbnail; dibatalkan oleh scroll, feed ditutup, aplikasi tidak tampil, atau pindah item.
 */
@Stable
class FramePreviewHolder(private val scope: CoroutineScope, private val context: Context, private val uriOf: suspend (String) -> String?) {
    var activeId by mutableStateOf<String?>(null); private set
    var frame by mutableStateOf<ImageBitmap?>(null); private set
    var progress by mutableFloatStateOf(0f); private set
    var frameCount by mutableIntStateOf(0); private set
    private var job: Job? = null
    private val bitmaps = ArrayList<Bitmap>()

    private companion object {
        /** Hasil ekstraksi dipakai ulang: 3 preview terakhir (≈ 9 MB) agar tahan-ulang item yang sama tidak membaca file lagi. */
        val reuse = object : LinkedHashMap<String, List<ImageBitmap>>(4, 0.75f, true) {
            // Maksimal 3 preview DAN total <= 150 frame (preview fps tinggi berisi banyak frame): batas memori tetap kira-kira sama dengan sebelumnya.
            override fun removeEldestEntry(e: MutableMap.MutableEntry<String, List<ImageBitmap>>) = size > 3 || values.sumOf { it.size } > 150
        }
    }

    fun start(video: VideoItem, seconds: Int, fps: Int = FramePreview.DEFAULT_FPS) {
        cancel()
        activeId = video.id
        val totalMs = FramePreview.clampSeconds(seconds) * 1000L
        val count = FramePreview.frameCount(seconds, fps)
        job = scope.launch {
            val cacheKey = video.id + ":" + video.lastModified + ":" + count
            val frames = ArrayList<ImageBitmap>(reuse[cacheKey].orEmpty())
            frameCount = frames.size
            val extract = launch(Dispatchers.IO) {
                if (frames.size >= count) return@launch
                val uri = uriOf(video.id) ?: return@launch
                val r = MediaMetadataRetriever()
                try {
                    r.setDataSource(context, Uri.parse(uri))
                    // Frame banyak (fps tinggi): lebih kecil agar memori dan waktu ekstraksi terkendali.
                    val w = if (count > 48) 240 else if (count > 12) 360 else 480; val h = (w * video.height.toFloat() / video.width.coerceAtLeast(1)).toInt().coerceIn(120, 640)
                    for (t in FramePreview.timestampsMs(video.durationMs, Random.Default, count, 1000L / FramePreview.clampFps(fps))) {
                        ensureActive()
                        // fps tinggi: frame berjarak < 1 dtk, jadi OPTION_CLOSEST_SYNC (menyeret ke keyframe) menghasilkan frame kembar dan gerak patah; pakai OPTION_CLOSEST (frame tepat) pada fps >= 4.
                        val opt = if (FramePreview.clampFps(fps) >= 4) MediaMetadataRetriever.OPTION_CLOSEST else MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                        val bmp = if (Build.VERSION.SDK_INT >= 27) r.getScaledFrameAtTime(t * 1000, opt, w, h)
                        else r.getFrameAtTime(t * 1000, opt)
                        if (bmp != null) withContext(Dispatchers.Main) { if (isActive) { bitmaps += bmp; frames += bmp.asImageBitmap(); frameCount = frames.size } else bmp.recycle() }
                    }
                } finally { runCatching { r.release() } }
            }
            val t0 = SystemClock.elapsedRealtime()
            while (isActive) {
                val el = SystemClock.elapsedRealtime() - t0
                if (FramePreview.isFinished(el, totalMs)) break
                progress = el.toFloat() / totalMs
                if (frames.isNotEmpty()) frame = frames[FramePreview.frameIndex(el, totalMs, count).coerceAtMost(frames.lastIndex)]
                delay(100)
            }
            if (frames.size >= count) reuse[cacheKey] = frames.toList()
            extract.cancel()
            finish()
        }
    }

    fun cancel() { job?.cancel(); job = null; finish() }

    private fun finish() {
        activeId = null; frame = null; progress = 0f; frameCount = 0
        bitmaps.clear() // tanpa recycle() eksplisit: frame yang masih digambar tidak boleh didaur ulang; GC melepasnya (6 frame kecil)
    }
}
