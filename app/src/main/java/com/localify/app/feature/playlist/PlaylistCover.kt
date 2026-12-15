package com.localify.app.feature.playlist

import android.graphics.BitmapFactory
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.localify.app.core.design.ThumbnailMemoryCache
import com.localify.app.domain.playlist.CoverStyle
import com.localify.app.domain.playlist.PlaylistCardUi
import com.localify.app.feature.video.VideoLibraryViewModel
import com.localify.app.feature.video.VideoThumbnail
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Cover playlist: thumbnail video pertama, kolase 2x2 otomatis, atau gambar pilihan. Memakai thumbnail cache yang ada ([VideoThumbnail] +
 * [ThumbnailMemoryCache]) sehingga tidak ada decode ulang; gambar pilihan didecode sekali lalu di-cache memori. Berganti cover = crossfade.
 */
@Composable
fun PlaylistCover(card: PlaylistCardUi, videoVm: VideoLibraryViewModel, modifier: Modifier = Modifier) {
    val spec = CoverSpec(card.coverStyle, card.customPath, card.coverVideos.map { it.id to it.lastModified })
    Surface(modifier, color = MaterialTheme.colorScheme.surfaceVariant, shape = MaterialTheme.shapes.medium) {
        Crossfade(targetState = spec, animationSpec = tween(260), label = "playlistCover") { s ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                val videos = card.coverVideos
                when {
                    s.style == CoverStyle.CUSTOM && s.customPath != null -> CustomImage(s.customPath, Modifier.fillMaxSize())
                    videos.isEmpty() -> Icon(Icons.Default.PlaylistPlay, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    s.style == CoverStyle.COLLAGE && videos.size >= 2 -> {
                        val cells = (0 until 4).map { videos[it % videos.size] }
                        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            for (r in 0..1) Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                                for (c in 0..1) VideoThumbnail(cells[r * 2 + c], videoVm, Modifier.weight(1f).fillMaxSize())
                            }
                        }
                    }
                    else -> VideoThumbnail(videos.first(), videoVm, Modifier.fillMaxSize())
                }
            }
        }
    }
}

private data class CoverSpec(val style: CoverStyle, val customPath: String?, val videos: List<Pair<String, Long>>)

@Composable
private fun CustomImage(path: String, modifier: Modifier) {
    val key = "plc:$path"
    val bmp by produceState<ImageBitmap?>(ThumbnailMemoryCache.get(key), key) {
        if (value != null) return@produceState
        value = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(path)?.asImageBitmap()?.also { ThumbnailMemoryCache.put(key, it) } }
    }
    bmp?.let { Image(it, null, modifier, contentScale = ContentScale.Crop) }
}
