package com.localify.app.feature.detail

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localify.app.core.design.Sizes
import com.localify.app.core.design.Spacing
import com.localify.app.core.design.components.ArtworkImage
import com.localify.app.core.design.components.TrackAction
import com.localify.app.domain.model.Track
import com.localify.app.feature.common.TrackActionsViewModel
import com.localify.app.feature.common.TrackListItem
import com.localify.app.navigation.LocalAppNavigator

/**
 * Kerangka halaman detail (album, artis, playlist, genre, folder): header artwork + judul,
 * tombol Putar/Acak, lalu daftar lagu. [tracks] null = masih memuat.
 */
@Composable
fun CollectionScreen(
    title: String,
    subtitle: String?,
    artworkPath: String?,
    tracks: List<Track>?,
    actions: TrackActionsViewModel,
    modifier: Modifier = Modifier,
    circularArtwork: Boolean = false,
    placeholder: ImageVector = Icons.Default.MusicNote,
    topBarActions: @Composable () -> Unit = {},
    extraTrackActions: (Track) -> List<TrackAction> = { emptyList() },
    headerExtra: LazyListScope.() -> Unit = {},
    /** Entri tambahan setelah daftar lagu (mis. video di folder musik). [extraCount] mencegah teks "Belum ada lagu" bila hanya ada entri ini. */
    footerExtra: LazyListScope.() -> Unit = {},
    extraCount: Int = 0,
    /** Bila diisi, mengetuk lagu memanggil ini (mis. antrean campur dengan video folder musik) menggantikan putar biasa. */
    onPlayTrack: ((List<Track>, Int) -> Unit)? = null
) {
    val navigator = LocalAppNavigator.current
    val favoriteIds by actions.favoriteIds.collectAsStateWithLifecycle()
    val canPlay = tracks?.any { !it.isMissing } == true

    Column(modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = navigator::back) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
            }
            Spacer(Modifier.weight(1f))
            topBarActions()
        }
        LazyColumn(Modifier.fillMaxSize()) {
            item {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = Spacing.md),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    ArtworkImage(
                        artworkPath,
                        Modifier.size(Sizes.detailArtwork),
                        placeholder,
                        if (circularArtwork) CircleShape else MaterialTheme.shapes.medium
                    )
                    Spacer(Modifier.height(Spacing.md))
                    Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
            item {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(Spacing.md),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    Button(enabled = canPlay, onClick = { tracks?.let(actions::playAll) }) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null)
                        Text("Putar")
                    }
                    OutlinedButton(enabled = canPlay, onClick = { tracks?.let(actions::playShuffled) }) {
                        Icon(Icons.Default.Shuffle, contentDescription = null)
                        Text("Acak")
                    }
                    OutlinedButton(enabled = canPlay, onClick = { tracks?.let(actions::playSmartShuffle) }) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null)
                        Text("Smart Shuffle")
                    }
                }
            }
            headerExtra()
            when {
                tracks == null -> item { CircularProgressIndicator(Modifier.padding(Spacing.lg)) }
                tracks.isEmpty() && extraCount == 0 -> item {
                    Text(
                        "Belum ada lagu.",
                        Modifier.padding(Spacing.md),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                else -> itemsIndexed(tracks, key = { index, t -> "$index-${t.id}" }) { index, track ->
                    TrackListItem(
                        track = track,
                        favoriteIds = favoriteIds,
                        actions = actions,
                        onPlay = { if (onPlayTrack != null) onPlayTrack(tracks, index) else actions.play(tracks, index) },
                        extraActions = extraTrackActions(track)
                    )
                }
            }
            footerExtra()
        }
    }
}
