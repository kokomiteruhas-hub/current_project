package com.localify.app.feature.video

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Movie
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.runtime.saveable.rememberSaveable
import com.localify.app.domain.video.GroupableVideo
import com.localify.app.domain.video.VideoFolderGrouper
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localify.app.core.design.Spacing
import com.localify.app.core.design.components.EmptyState
import com.localify.app.core.design.components.LoadingState
import com.localify.app.domain.repository.VideoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext


internal fun formatDuration(ms: Long): String {
    val total = ms / 1000
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

internal fun formatSize(bytes: Long): String = when {
    bytes >= 1_073_741_824L -> "%.1f GB".format(bytes / 1_073_741_824.0)
    bytes >= 1_048_576L -> "%.0f MB".format(bytes / 1_048_576.0)
    else -> "%.0f KB".format(bytes / 1024.0)
}

internal fun VideoItem.subtitle(): String = buildList {
    if (durationMs > 0) add(formatDuration(durationMs))
    if (width > 0 && height > 0) add("${width}x$height")
    if (sizeBytes > 0) add(formatSize(sizeBytes))
}.joinToString(" · ")


@Composable
internal fun VideoThumbnail(video: VideoItem, viewModel: VideoLibraryViewModel, modifier: Modifier) {
    // Cache memori terbatas: item yang muncul kembali (scroll naik, buka-tutup feed) tidak mendekode ulang; kunci memuat lastModified.
    val cacheKey = "${video.id}:${video.lastModified}"
    val bitmap by produceState<androidx.compose.ui.graphics.ImageBitmap?>(com.localify.app.core.design.ThumbnailMemoryCache.get(cacheKey), cacheKey) {
        if (value != null || video.isMissing) return@produceState
        value = withContext(Dispatchers.IO) {
            viewModel.thumbnail(video.id)?.let { BitmapFactory.decodeFile(it)?.asImageBitmap() }?.also { com.localify.app.core.design.ThumbnailMemoryCache.put(cacheKey, it) }
        }
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surfaceVariant) {}
        val b = bitmap
        if (b != null) Image(b, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        else Icon(Icons.Default.Movie, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

