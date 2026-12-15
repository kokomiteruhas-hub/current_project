package com.localify.app.feature.search

import com.localify.app.core.window.imeAvoid
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sell
import androidx.compose.material3.Icon
import com.localify.app.core.design.ListItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localify.app.core.design.Spacing
import com.localify.app.core.design.components.EmptyState
import com.localify.app.core.design.components.MediaListRow
import com.localify.app.core.design.components.SectionHeader
import com.localify.app.feature.common.TrackActionsViewModel
import com.localify.app.feature.common.TrackListItem
import com.localify.app.navigation.LocalAppNavigator

@Composable
fun SearchScreen(
    viewModel: SearchViewModel = hiltViewModel(),
    actions: TrackActionsViewModel = hiltViewModel()
) {
    val query by viewModel.query.collectAsStateWithLifecycle()
    val results by viewModel.results.collectAsStateWithLifecycle()
    val favoriteIds by actions.favoriteIds.collectAsStateWithLifecycle()
    val navigator = LocalAppNavigator.current
    com.localify.app.core.window.TransparentStatusBarEffect()
    com.localify.app.core.window.ImmersivePageEffect(com.localify.app.domain.ui.ImmersivePage.SEARCH)

    Column(Modifier.fillMaxSize().imeAvoid()) {
        OutlinedTextField(
            value = query,
            onValueChange = viewModel::onQueryChange,
            modifier = Modifier.fillMaxWidth().padding(Spacing.md),
            singleLine = true,
            label = { Text("Cari lagu, artis, album, playlist, genre, folder") }
        )
        when {
            query.isBlank() -> EmptyState(Icons.Default.Search, "Cari musik lokal", "Ketik judul lagu, artis, album, playlist, genre, atau folder.")
            results.isEmpty -> EmptyState(Icons.Default.Search, "Tidak ada hasil", "Tidak ada yang cocok dengan \"${query.trim()}\".")
            else -> LazyColumn(Modifier.fillMaxSize()) {
                if (results.songs.isNotEmpty()) {
                    item(key = "h-songs") { SectionHeader("Lagu") }
                    itemsIndexed(results.songs, key = { _, t -> "s-${t.id}" }) { index, track ->
                        TrackListItem(track, favoriteIds, actions, onPlay = { actions.play(results.songs, index) })
                    }
                }
                if (results.artists.isNotEmpty()) {
                    item(key = "h-artists") { SectionHeader("Artis") }
                    items(results.artists, key = { "a-${it.id}" }) { artist ->
                        MediaListRow(
                            title = artist.name,
                            subtitle = "${artist.trackCount} lagu",
                            artworkPath = artist.artworkPath,
                            onClick = { navigator.openArtist(artist.id) },
                            circular = true,
                            placeholder = Icons.Default.Person
                        )
                    }
                }
                if (results.albums.isNotEmpty()) {
                    item(key = "h-albums") { SectionHeader("Album") }
                    items(results.albums, key = { "al-${it.id}" }) { album ->
                        MediaListRow(
                            title = album.title,
                            subtitle = album.artist.orEmpty(),
                            artworkPath = album.artworkPath,
                            onClick = { navigator.openAlbum(album.id) },
                            placeholder = Icons.Default.Album
                        )
                    }
                }
                if (results.playlists.isNotEmpty()) {
                    item(key = "h-playlists") { SectionHeader("Playlist") }
                    items(results.playlists, key = { "p-${it.id}" }) { playlist ->
                        MediaListRow(
                            title = playlist.name,
                            subtitle = "${playlist.trackCount} lagu",
                            artworkPath = playlist.artworkPath,
                            onClick = { navigator.openPlaylist(playlist.id) },
                            placeholder = Icons.Default.PlaylistPlay
                        )
                    }
                }
                if (results.genres.isNotEmpty()) {
                    item(key = "h-genres") { SectionHeader("Genre") }
                    items(results.genres, key = { "g-${it.name}" }) { genre ->
                        ListItem(
                            modifier = Modifier.clickable { navigator.openGenre(genre.name) },
                            headlineContent = { Text(genre.name) },
                            supportingContent = { Text("${genre.trackCount} lagu") },
                            leadingContent = { Icon(Icons.Default.Sell, contentDescription = null) }
                        )
                    }
                }
                if (results.folders.isNotEmpty()) {
                    item(key = "h-folders") { SectionHeader("Folder") }
                    items(results.folders, key = { "f-${it.id}" }) { folder ->
                        ListItem(
                            modifier = Modifier.clickable { navigator.openFolder(folder.id) },
                            headlineContent = { Text(folder.displayName) },
                            supportingContent = { Text("${folder.trackCount} lagu") },
                            leadingContent = { Icon(Icons.Default.Folder, contentDescription = null) }
                        )
                    }
                }
            }
        }
    }
}
