package com.localify.app.feature.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import com.localify.app.core.design.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.localify.app.core.design.Sizes
import com.localify.app.core.design.Spacing
import com.localify.app.domain.model.PlaybackState
import com.localify.app.domain.model.RepeatMode
import java.io.File

/**
 * Mini player: hanya tampil jika ada antrean. Ketuk badan mini player untuk membuka Now Playing.
 */
@Composable
fun MiniPlayer(onExpand: () -> Unit, viewModel: PlayerViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var showQueue by remember { mutableStateOf(false) }
    val track = state.current
    LaunchedEffect(track == null) { if (track == null) showQueue = false }
    if (track == null) return

    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.let { if (com.localify.app.core.design.LocalWallpaperActive.current) it.copy(alpha = 0.78f) else it }, // di atas wallpaper: semi-transparan
        modifier = Modifier.fillMaxWidth().clickable(onClick = onExpand)
    ) {
        Column {
            Row(
                Modifier.fillMaxWidth().padding(start = Spacing.md, top = Spacing.sm, bottom = Spacing.sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Artwork(track.artworkPath, state.isVideo, track.id)
                Column(Modifier.weight(1f).padding(horizontal = Spacing.md)) {
                    Text(track.title, maxLines = 1, style = MaterialTheme.typography.titleMedium)
                    Text(
                        state.error ?: (track.artist ?: if (state.isVideo) "Video" else "Artis tidak diketahui"),
                        maxLines = 1,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (state.error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = { showQueue = true }) {
                    Icon(Icons.Default.QueueMusic, contentDescription = "Antrean")
                }
                IconButton(onClick = viewModel::togglePlayPause) {
                    Icon(
                        if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (state.isPlaying) "Jeda" else "Putar"
                    )
                }
                IconButton(onClick = viewModel::next, enabled = state.hasNext) {
                    Icon(Icons.Default.SkipNext, contentDescription = "Berikutnya")
                }
            }
            LinearProgressIndicator(
                progress = { if (state.durationMs > 0) (state.positionMs.toFloat() / state.durationMs).coerceIn(0f, 1f) else 0f },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
    if (showQueue) QueueSheet(state, viewModel) { showQueue = false }
}

@Composable
private fun Artwork(path: String?, isVideo: Boolean = false, mediaId: String? = null) {
    // Video tanpa sampul: thumbnail video yang diputar (jalur thumbnail library video yang sama, berikut cache-nya); ikon klaper hanya bila thumbnail/itemnya tidak ada.
    if (path == null && isVideo && com.localify.app.domain.video.VideoMediaIds.isVideo(mediaId)) {
        val libVm: com.localify.app.feature.video.VideoLibraryViewModel = hiltViewModel()
        val videos by libVm.videos.collectAsStateWithLifecycle()
        val item = remember(videos, mediaId) { videos?.firstOrNull { it.id == com.localify.app.domain.video.VideoMediaIds.videoIdOf(mediaId!!) } }
        if (item != null) {
            com.localify.app.feature.video.VideoThumbnail(item, libVm, Modifier.size(Sizes.artworkSmall).clip(MaterialTheme.shapes.small))
            return
        }
    }
    if (path != null) {
        AsyncImage(
            model = File(path),
            contentDescription = null,
            modifier = Modifier.size(Sizes.artworkSmall).clip(MaterialTheme.shapes.small),
            contentScale = ContentScale.Crop
        )
    } else {
        Icon(if (isVideo) Icons.Default.Movie else Icons.Default.MusicNote, contentDescription = null, modifier = Modifier.size(Sizes.artworkSmall))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun QueueSheet(state: PlaybackState, viewModel: PlayerViewModel, onDismiss: () -> Unit) {
    val primary = MaterialTheme.colorScheme.primary
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(),
        scrimColor = com.localify.app.core.window.windowScrim(),
        containerColor = com.localify.app.core.window.windowContainer(MaterialTheme.colorScheme.surfaceContainerLow, com.localify.app.domain.ui.WindowRole.SHEET),
        contentColor = com.localify.app.core.window.windowContent(MaterialTheme.colorScheme.onSurface)
    ) {
        com.localify.app.core.window.ImmersiveWindowEffect()
        Row(
            Modifier.fillMaxWidth().padding(horizontal = Spacing.md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Antrean", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            IconButton(onClick = viewModel::toggleShuffle) {
                Icon(Icons.Default.Shuffle, contentDescription = "Acak", tint = if (state.shuffleEnabled) primary else muted)
            }
            IconButton(onClick = viewModel::cycleRepeat) {
                Icon(
                    if (state.repeatMode == RepeatMode.ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                    contentDescription = "Ulangi",
                    tint = if (state.repeatMode != RepeatMode.OFF) primary else muted
                )
            }
        }
        LazyColumn {
            itemsIndexed(state.queue, key = { index, t -> "$index-${t.id}" }) { index, t ->
                val isCurrent = index == state.currentIndex
                ListItem(
                    modifier = Modifier.clickable { viewModel.skipTo(index) },
                    headlineContent = { Text(t.title, maxLines = 1, color = if (isCurrent) primary else Color.Unspecified) },
                    supportingContent = { Text(t.artist ?: "Artis tidak diketahui", maxLines = 1) },
                    leadingContent = {
                        if (isCurrent) Icon(Icons.Default.GraphicEq, contentDescription = "Sedang diputar", tint = primary)
                        else Text("${index + 1}")
                    },
                    trailingContent = {
                        IconButton(onClick = { viewModel.removeFromQueue(index) }) {
                            Icon(Icons.Default.Close, contentDescription = "Hapus dari antrean")
                        }
                    }
                )
            }
        }
    }
}
