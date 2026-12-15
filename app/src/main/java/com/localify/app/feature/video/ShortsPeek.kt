package com.localify.app.feature.video

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import com.localify.app.domain.video.VideoScale
import kotlin.math.roundToInt
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import com.localify.app.domain.model.PlaybackState
import com.localify.app.domain.video.VideoMediaIds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Halaman tetangga saat geser Shorts (seperti YouTube Shorts): selama jari menggeser, thumbnail Shorts BERIKUTNYA (geser ke atas) atau SEBELUMNYA
 * (geser ke bawah) ikut terlihat dan bergerak bersama video aktif, tepat menempel di tepi bawah/atasnya. Hanya gambar diam (satu pemutar, satu
 * TextureView, tidak ada pemutar baru): saat transisi selesai [ShortsSlide] menukar ke video langsung pada frame yang sama. Dibaca di fase gambar
 * (graphicsLayer), tanpa recomposition per frame; id tujuan ditetapkan sekali saat geseran dimulai.
 */
@Composable
internal fun ShortsPeek(state: PlaybackState, widthPx: Float, heightPx: Float, scaleMode: com.localify.app.domain.video.VideoScaleMode, aspect: Float, viewModel: VideoPlayerViewModel) {
    val latest = rememberUpdatedState(state)
    val ctx = androidx.compose.ui.platform.LocalContext.current.applicationContext
    // Siapkan thumbnail tetangga lebih dulu (cache memori) agar muncul seketika saat geseran dimulai.
    LaunchedEffect(state.current?.id, state.currentIndex, state.queue.size) {
        for (d in intArrayOf(1, -1)) peekId(state, d)?.let { id -> loadPeek(id, ctx, viewModel) }
    }
    val sign by remember { derivedStateOf { val s = VideoUi.shortsSlide.floatValue; if (s < 0f) -1 else if (s > 0f) 1 else 0 } }
    if (sign == 0) return
    val targetId = remember(sign) { peekId(latest.value, -sign) } // geser ke atas (sign -1) -> item berikutnya (+1)
    val bmp by produceState<ImageBitmap?>(targetId?.let { ShortsPeekCache.get(it) }, targetId) {
        if (value == null && targetId != null) value = loadPeek(targetId, ctx, viewModel)
    }
    Box(
        Modifier.fillMaxSize()
            .graphicsLayer { translationY = VideoUi.shortsSlide.floatValue + (if (sign < 0) heightPx else -heightPx) }
            .background(Color.Black)
    ) {
        // Bingkai SAMA dengan video asli (mode skala yang sama lewat VideoScale.layout, dari rasio gambar thumbnail), supaya saat video menggantikan thumbnail tidak "loncat".
        bmp?.let { img ->
            val r = VideoScale.layout(widthPx, heightPx, img.width.toFloat(), img.height.toFloat(), scaleMode, aspect)
            val d = LocalDensity.current
            Image(
                img, contentDescription = null, contentScale = ContentScale.FillBounds,
                modifier = Modifier.offset { IntOffset(r.offsetX.roundToInt(), r.offsetY.roundToInt()) }.size(with(d) { r.width.toDp() }, with(d) { r.height.toDp() })
            )
        }
    }
}

/** Id video tetangga ([delta] +1 berikutnya, -1 sebelumnya) di antrean sesi Shorts, atau null bila tidak ada. */
/** Penutup frame pertama di atas permukaan video sampai item baru benar-benar tampil (lihat [ShortsSlide.release]); hanya aktif untuk item yang id-nya sama dengan [VideoUi.shortsCoverId]. */
@Composable
internal fun ShortsCover(state: PlaybackState, widthPx: Float, heightPx: Float, scaleMode: com.localify.app.domain.video.VideoScaleMode, aspect: Float) {
    val coverId by VideoUi.shortsCoverId
    val cur = state.current?.id
    if (coverId == null || coverId != cur) return
    val bmp = remember(coverId) { ShortsPeekCache.get(VideoMediaIds.videoIdOf(coverId!!)) }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        bmp?.let { img ->
            val r = VideoScale.layout(widthPx, heightPx, img.width.toFloat(), img.height.toFloat(), scaleMode, aspect)
            val d = LocalDensity.current
            Image(
                img, contentDescription = null, contentScale = ContentScale.FillBounds,
                modifier = Modifier.offset { IntOffset(r.offsetX.roundToInt(), r.offsetY.roundToInt()) }.size(with(d) { r.width.toDp() }, with(d) { r.height.toDp() })
            )
        }
    }
}

private fun peekId(state: PlaybackState, delta: Int): String? {
    val t = state.queue.getOrNull(state.currentIndex + delta) ?: return null
    return if (VideoMediaIds.isVideo(t.id)) VideoMediaIds.videoIdOf(t.id) else null
}

/** Cache kecil khusus halaman tetangga (maks. 6 gambar) agar tidak menyingkirkan thumbnail Library/Feed dari [ThumbnailMemoryCache]. */
private object ShortsPeekCache {
    private val cache = android.util.LruCache<String, ImageBitmap>(6)
    fun get(id: String): ImageBitmap? = cache.get(id)
    fun put(id: String, b: ImageBitmap) { cache.put(id, b) }
}

/**
 * Gambar halaman tetangga = FRAME PERTAMA video itu sendiri (yang akan tampil pertama saat diputar), bukan poster thumbnail (frame pilihan lain), supaya saat video
 * menggantikannya tidak terlihat "loncat". Diambil di IO lewat MediaMetadataRetriever dan diperkecil; bila gagal memakai thumbnail video sebagai cadangan.
 */
private suspend fun loadPeek(videoId: String, context: android.content.Context, viewModel: VideoPlayerViewModel): ImageBitmap? {
    ShortsPeekCache.get(videoId)?.let { return it }
    val img = withContext(Dispatchers.IO) {
        firstFrame(context, viewModel.playUri(videoId))
            ?: viewModel.thumbnailPath(videoId)?.let { BitmapFactory.decodeFile(it)?.asImageBitmap() }
    }
    if (img != null) ShortsPeekCache.put(videoId, img)
    return img
}

private fun firstFrame(context: android.content.Context, uri: String?): ImageBitmap? {
    if (uri == null) return null
    val r = android.media.MediaMetadataRetriever()
    return try {
        r.setDataSource(context, android.net.Uri.parse(uri))
        val bmp = if (android.os.Build.VERSION.SDK_INT >= 27) r.getScaledFrameAtTime(0L, android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 540, 960)
                  else r.getFrameAtTime(0L, android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
        bmp?.asImageBitmap()
    } catch (_: Exception) { null } finally { runCatching { r.release() } }
}
