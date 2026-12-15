package com.localify.app.core.design.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import com.localify.app.core.design.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.localify.app.core.design.Sizes
import com.localify.app.core.design.Spacing
import com.localify.app.domain.model.Track

@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier) {
    Text(
        title,
        modifier = modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm),
        style = MaterialTheme.typography.titleLarge
    )
}

/** Satu entri pada menu overflow baris lagu. */
class TrackAction(val label: String, val onClick: () -> Unit)

/**
 * Baris lagu. Ikon favorit tampil bila [onToggleFavorite] diberikan; menu overflow (titik tiga)
 * tampil bila [actions] tidak kosong. [onClick] biasanya memutar lagu dari daftar yang ditampilkan.
 */
@Composable
fun TrackRow(
    track: Track,
    modifier: Modifier = Modifier,
    isFavorite: Boolean = false,
    onToggleFavorite: (() -> Unit)? = null,
    actions: List<TrackAction> = emptyList(),
    onClick: (() -> Unit)? = null
) {
    val subtitle = listOfNotNull(track.artist, track.album).joinToString(" • ")
    ListItem(
        modifier = if (onClick != null) modifier.clickable(onClick = onClick) else modifier,
        headlineContent = { Text(track.title, maxLines = 1) },
        supportingContent = {
            val text = if (track.isMissing) "File tidak tersedia" else subtitle.ifEmpty { "Artis tidak diketahui" }
            Text(text, maxLines = 1)
        },
        leadingContent = { ArtworkImage(track.artworkPath, Modifier.size(Sizes.artworkSmall)) },
        trailingContent = if (onToggleFavorite != null || actions.isNotEmpty()) {
            {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (onToggleFavorite != null) {
                        IconButton(onClick = onToggleFavorite) {
                            Icon(
                                if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                contentDescription = if (isFavorite) "Hapus dari favorit" else "Tambah ke favorit",
                                tint = if (isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (actions.isNotEmpty()) OverflowMenu(actions)
                }
            }
        } else null
    )
}

@Composable
fun OverflowMenu(actions: List<TrackAction>, modifier: Modifier = Modifier) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier) {
        IconButton(onClick = { expanded = true }) {
            Icon(Icons.Default.MoreVert, contentDescription = "Opsi lagu")
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            com.localify.app.core.window.ImmersivePopupEffect() // popup tidak memutus mode immersive
            actions.forEach { action ->
                DropdownMenuItem(
                    text = { Text(action.label) },
                    onClick = {
                        expanded = false
                        action.onClick()
                    }
                )
            }
        }
    }
}
