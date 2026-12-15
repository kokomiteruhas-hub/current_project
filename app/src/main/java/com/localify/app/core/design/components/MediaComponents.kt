package com.localify.app.core.design.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Icon
import com.localify.app.core.design.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import coil.compose.AsyncImage
import com.localify.app.core.design.Sizes
import com.localify.app.core.design.Spacing
import java.io.File

/** Artwork dari file lokal, atau ikon placeholder bila tidak ada. Ukuran ditentukan pemanggil lewat [modifier]. */
@Composable
fun ArtworkImage(
    path: String?,
    modifier: Modifier = Modifier,
    placeholder: ImageVector = Icons.Default.MusicNote,
    shape: Shape = MaterialTheme.shapes.small
) {
    Box(
        modifier.clip(shape).background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        if (path != null) {
            AsyncImage(
                model = File(path),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else {
            Icon(placeholder, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Kartu kotak (grid / carousel). Lebar mengikuti [modifier]. */
@Composable
fun MediaCard(
    title: String,
    subtitle: String,
    artworkPath: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    circular: Boolean = false,
    placeholder: ImageVector = Icons.Default.MusicNote,
    /** Menu ⋮ di pojok gambar (kosong = tanpa menu). */
    actions: List<TrackAction> = emptyList()
) {
    Column(modifier.clip(MaterialTheme.shapes.medium).clickable(onClick = onClick).padding(Spacing.xs)) {
        androidx.compose.foundation.layout.Box {
            ArtworkImage(
                artworkPath,
                Modifier.fillMaxWidth().aspectRatio(1f),
                placeholder,
                if (circular) CircleShape else MaterialTheme.shapes.small
            )
            if (actions.isNotEmpty()) OverflowMenu(
                actions,
                Modifier.align(Alignment.TopEnd).padding(2.dp).clip(CircleShape).background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.45f))
            )
        }
        Spacer(Modifier.height(Spacing.sm))
        Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
        if (subtitle.isNotEmpty()) {
            Text(
                subtitle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun MediaListRow(
    title: String,
    subtitle: String,
    artworkPath: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    circular: Boolean = false,
    placeholder: ImageVector = Icons.Default.MusicNote,
    trailing: (@Composable () -> Unit)? = null
) {
    ListItem(
        modifier = modifier.clickable(onClick = onClick),
        trailingContent = trailing,
        headlineContent = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = if (subtitle.isNotEmpty()) {
            { Text(subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        } else null,
        leadingContent = {
            ArtworkImage(
                artworkPath,
                Modifier.size(Sizes.artworkSmall),
                placeholder,
                if (circular) CircleShape else MaterialTheme.shapes.small
            )
        }
    )
}
