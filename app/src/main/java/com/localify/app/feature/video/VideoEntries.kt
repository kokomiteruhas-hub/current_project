package com.localify.app.feature.video

import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material3.Icon
import com.localify.app.core.design.ListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localify.app.core.design.Sizes
import com.localify.app.core.design.Spacing
import com.localify.app.core.design.components.MediaCard
import com.localify.app.core.design.components.SectionHeader
import com.localify.app.domain.repository.VideoItem
import com.localify.app.domain.video.VideoMusicFolders

/** Video yang tersedia dan berada di folder musik (tampil juga di daftar lagu, hanya nama file). */
fun List<VideoItem>.inMusicFolders(): List<VideoItem> = filter { !it.isMissing && VideoMusicFolders.isMusicFolder(it.relativePath) }

/** Dialog rincian video dengan pemeriksaan format; dipakai di luar tab Video (Home, daftar lagu). */
@Composable
fun VideoDetailHost(video: VideoItem?, onDismiss: () -> Unit, viewModel: VideoLibraryViewModel = hiltViewModel()) {
    if (video == null) return
    VideoInfoDialog(video.id, video.title, onDismiss = onDismiss, viewModel = viewModel)
}

/** Baris video di daftar lagu: thumbnail (seperti sampul lagu lain) dan nama file; tetap diputar sebagai video. */
@Composable
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
fun MusicFolderVideoRow(video: VideoItem, viewModel: VideoLibraryViewModel, onLongClick: () -> Unit = {}, onClick: () -> Unit) {
    ListItem(
        modifier = Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick),
        headlineContent = { Text(video.title) },
        supportingContent = { Text("Video") },
        leadingContent = {
            // Ukuran sama dengan sampul lagu (kotak kecil, dipotong rata); ikon film bila thumbnail belum jadi.
            VideoThumbnail(video, viewModel, Modifier.size(48.dp).clip(MaterialTheme.shapes.small))
        }
    )
}

/** Baris "Video terbaru" di Home. Hanya tampil bila ada video; mengetuk membuka rincian (pemutaran menyusul di 9.3). */
fun LazyListScope.recentVideoCarousel(
    title: String,
    videos: List<VideoItem>,
    viewModel: VideoLibraryViewModel,
    onClick: (VideoItem) -> Unit
) {
    if (videos.isEmpty()) return
    item { SectionHeader(title) }
    item {
        LazyRow(contentPadding = PaddingValues(horizontal = Spacing.md), horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            items(videos, key = { it.id }) { v ->
                val thumb by produceState<String?>(null, v.id) { value = viewModel.thumbnail(v.id) }
                MediaCard(
                    title = v.title,
                    subtitle = v.subtitle(),
                    artworkPath = thumb,
                    onClick = { onClick(v) },
                    modifier = Modifier.width(Sizes.cardWidth),
                    placeholder = Icons.Default.Movie
                )
            }
        }
    }
}

/** Kotak tempat video tampil di layar Sedang Diputar: melaporkan batasnya (koordinat akar) ke [VideoUi.inlineBounds]. */
@Composable
fun VideoInlineSlot(modifier: Modifier) {
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { VideoUi.inlineBounds.value = null } }
    androidx.compose.foundation.layout.Box(
        modifier
            .clip(MaterialTheme.shapes.medium)
            .background(androidx.compose.ui.graphics.Color.Black)
            .onGloballyPositioned { VideoUi.inlineBounds.value = npRestBounds(it) }
    )
}

/**
 * Batas diam (tanpa transformasi minimize) sebuah komponen di layar Sedang Diputar, koordinat akar. Lapisan NP diskalakan menuju dasar-tengah layar selama minimize/buka
 * ([VideoUi.minimizeProgress]); `boundsInRoot` ikut terskala, jadi dibalik di sini agar batas yang dilaporkan (kotak video, sampul, Visualizer, kontrol) selalu posisi diamnya.
 */
fun npRestBounds(c: androidx.compose.ui.layout.LayoutCoordinates): androidx.compose.ui.geometry.Rect {
    var r = c.boundsInRoot()
    val q = VideoUi.minimizeProgress.floatValue
    if (q > 0f) {
        var rootC = c; while (true) { rootC = rootC.parentLayoutCoordinates ?: break }
        val root = rootC.size
        val px = root.width / 2f; val py = root.height.toFloat(); val s = (1f - 0.8f * q).coerceAtLeast(0.2f)
        r = androidx.compose.ui.geometry.Rect(px + (r.left - px) / s, py + (r.top - py) / s, px + (r.right - px) / s, py + (r.bottom - py) / s)
    }
    return r.translate(0f, -VideoUi.npShiftY)
}
