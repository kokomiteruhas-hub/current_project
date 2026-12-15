package com.localify.app.feature.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Sell
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.localify.app.feature.video.inMusicFolders
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localify.app.core.design.Sizes
import com.localify.app.core.design.Spacing
import com.localify.app.core.design.components.MediaCard
import com.localify.app.core.design.components.SectionHeader
import com.localify.app.core.design.components.TrackAction
import com.localify.app.feature.common.ConfirmDialog
import com.localify.app.feature.common.TextInputDialog
import com.localify.app.feature.common.TrackActionsViewModel
import com.localify.app.navigation.LocalAppNavigator

@Composable
fun AlbumDetailScreen(
    viewModel: AlbumDetailViewModel = hiltViewModel(),
    actions: TrackActionsViewModel = hiltViewModel()
) {
    val album by viewModel.album.collectAsStateWithLifecycle()
    val tracks by viewModel.tracks.collectAsStateWithLifecycle()
    CollectionScreen(
        title = album?.title ?: "Album",
        subtitle = album?.let { listOfNotNull(it.artist, it.year?.toString()).joinToString(" • ") },
        artworkPath = album?.artworkPath,
        tracks = tracks,
        actions = actions,
        placeholder = Icons.Default.Album
    )
}

@Composable
fun ArtistDetailScreen(
    viewModel: ArtistDetailViewModel = hiltViewModel(),
    actions: TrackActionsViewModel = hiltViewModel()
) {
    val artist by viewModel.artist.collectAsStateWithLifecycle()
    val tracks by viewModel.tracks.collectAsStateWithLifecycle()
    val albums by viewModel.albums.collectAsStateWithLifecycle()
    val navigator = LocalAppNavigator.current
    CollectionScreen(
        title = artist?.name ?: "Artis",
        subtitle = artist?.let { "${it.trackCount} lagu • ${it.albumCount} album" },
        artworkPath = artist?.artworkPath,
        tracks = tracks,
        actions = actions,
        circularArtwork = true,
        placeholder = Icons.Default.Person,
        headerExtra = {
            if (albums.isNotEmpty()) {
                item { SectionHeader("Album") }
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = Spacing.md),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.md)
                    ) {
                        items(albums, key = { it.id }) { album ->
                            MediaCard(
                                title = album.title,
                                subtitle = album.year?.toString().orEmpty(),
                                artworkPath = album.artworkPath,
                                onClick = { navigator.openAlbum(album.id) },
                                modifier = Modifier.width(Sizes.cardWidth),
                                placeholder = Icons.Default.Album
                            )
                        }
                    }
                }
                item { SectionHeader("Lagu") }
            }
        }
    )
}

@Composable
fun PlaylistDetailScreen(
    viewModel: PlaylistDetailViewModel = hiltViewModel(),
    actions: TrackActionsViewModel = hiltViewModel()
) {
    val playlist by viewModel.playlist.collectAsStateWithLifecycle()
    val tracks by viewModel.tracks.collectAsStateWithLifecycle()
    val navigator = LocalAppNavigator.current
    val shortcutCtx = androidx.compose.ui.platform.LocalContext.current
    val widgetItems = com.localify.app.core.shortcut.rememberWidgetItems()
    var menuOpen by remember { mutableStateOf(false) }
    var showRename by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }

    CollectionScreen(
        title = playlist?.name ?: "Playlist",
        subtitle = playlist?.let { "${it.trackCount} lagu" },
        artworkPath = playlist?.artworkPath,
        tracks = tracks,
        actions = actions,
        placeholder = Icons.Default.PlaylistPlay,
        topBarActions = {
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Default.MoreVert, contentDescription = "Opsi playlist")
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) { com.localify.app.core.window.ImmersivePopupEffect()
                    DropdownMenuItem(text = { Text("Ganti nama") }, onClick = { menuOpen = false; showRename = true })
                    DropdownMenuItem(text = { Text(com.localify.app.core.shortcut.widgetMenuLabel(playlist?.let { com.localify.app.domain.shortcut.ShortcutTarget.Playlist(it.id) in widgetItems } == true)) }, onClick = {
                        menuOpen = false
                        playlist?.let { p -> com.localify.app.core.shortcut.HomeShortcuts.toggleInWidget(shortcutCtx, com.localify.app.domain.shortcut.ShortcutTarget.Playlist(p.id)) }
                    })
                    DropdownMenuItem(text = { Text("Hapus playlist") }, onClick = { menuOpen = false; showDelete = true })
                }
            }
        },
        extraTrackActions = { track ->
            listOf(TrackAction("Hapus dari playlist") { viewModel.removeTrack(track.id) })
        }
    )

    if (showRename) {
        TextInputDialog(
            title = "Ganti nama playlist",
            label = "Nama playlist",
            confirmLabel = "Simpan",
            initial = playlist?.name.orEmpty(),
            onConfirm = { viewModel.rename(it); showRename = false },
            onDismiss = { showRename = false }
        )
    }
    if (showDelete) {
        ConfirmDialog(
            title = "Hapus playlist?",
            message = "Playlist dihapus. Lagu dan file musik tidak ikut terhapus.",
            confirmLabel = "Hapus",
            onConfirm = { showDelete = false; viewModel.delete { navigator.back() } },
            onDismiss = { showDelete = false }
        )
    }
}

@Composable
fun GenreDetailScreen(
    viewModel: GenreDetailViewModel = hiltViewModel(),
    actions: TrackActionsViewModel = hiltViewModel()
) {
    val tracks by viewModel.tracks.collectAsStateWithLifecycle()
    CollectionScreen(
        title = viewModel.genreName,
        subtitle = tracks?.let { "${it.size} lagu" },
        artworkPath = tracks?.firstOrNull { it.artworkPath != null }?.artworkPath,
        tracks = tracks,
        actions = actions,
        placeholder = Icons.Default.Sell
    )
}

@Composable
fun FolderDetailScreen(
    viewModel: FolderDetailViewModel = hiltViewModel(),
    actions: TrackActionsViewModel = hiltViewModel(),
    videoViewModel: com.localify.app.feature.video.VideoLibraryViewModel = hiltViewModel(),
    playerViewModel: com.localify.app.feature.video.VideoPlayerViewModel = hiltViewModel()
) {
    val folder by viewModel.folder.collectAsStateWithLifecycle()
    val tracks by viewModel.tracks.collectAsStateWithLifecycle()
    val allVideos by videoViewModel.videos.collectAsStateWithLifecycle()
    // Video di folder musik ini tampil juga sebagai entri (hanya nama file); tetap diputar sebagai video.
    val musicVideos = remember(allVideos, folder?.id) {
        allVideos.orEmpty().inMusicFolders().filter { it.folderId != null && it.folderId == folder?.id }.sortedBy { it.title.lowercase() }
    }
    var selectedVideo by remember { mutableStateOf<com.localify.app.domain.repository.VideoItem?>(null) }
    val shortcutCtx = androidx.compose.ui.platform.LocalContext.current
    val widgetItems = com.localify.app.core.shortcut.rememberWidgetItems()
    CollectionScreen(
        title = folder?.displayName ?: "Folder",
        subtitle = tracks?.let { "${it.size + musicVideos.size} lagu" },
        artworkPath = tracks?.firstOrNull { it.artworkPath != null }?.artworkPath,
        tracks = tracks,
        actions = actions,
        placeholder = Icons.Default.Folder,
        topBarActions = {
            var menuOpen by remember { mutableStateOf(false) }
            Box {
                IconButton(onClick = { menuOpen = true }) { Icon(Icons.Default.MoreVert, contentDescription = "Opsi folder") }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) { com.localify.app.core.window.ImmersivePopupEffect()
                    DropdownMenuItem(text = { Text(com.localify.app.core.shortcut.widgetMenuLabel(folder?.let { com.localify.app.domain.shortcut.ShortcutTarget.Folder(it.id) in widgetItems } == true)) }, onClick = {
                        menuOpen = false
                        folder?.let { f -> com.localify.app.core.shortcut.HomeShortcuts.toggleInWidget(shortcutCtx, com.localify.app.domain.shortcut.ShortcutTarget.Folder(f.id)) }
                    })
                }
            }
        },
        extraCount = musicVideos.size,
        // Antrean campur: lagu folder ini lalu video folder musiknya, berurutan.
        onPlayTrack = if (musicVideos.isEmpty()) null else { list, i ->
            val refs = list.map { com.localify.app.feature.video.MixedRef.Song(it) } + musicVideos.map { com.localify.app.feature.video.MixedRef.VideoRef(it) }
            playerViewModel.playMixed(refs, i)
        },
        footerExtra = {
            items(musicVideos, key = { "v:" + it.id }) { v ->
                com.localify.app.feature.video.MusicFolderVideoRow(v, videoViewModel, onLongClick = { selectedVideo = v }) {
                    if (!v.playable) selectedVideo = v
                    else playerViewModel.playMixed(
                        tracks.orEmpty().map { com.localify.app.feature.video.MixedRef.Song(it) } + musicVideos.map { com.localify.app.feature.video.MixedRef.VideoRef(it) },
                        tracks.orEmpty().size + musicVideos.indexOf(v)
                    )
                }
            }
        }
    )
    com.localify.app.feature.video.VideoDetailHost(selectedVideo, { selectedVideo = null }, videoViewModel)
}

@Composable
fun SmartPlaylistDetailScreen(
    viewModel: SmartPlaylistDetailViewModel = hiltViewModel(),
    actions: TrackActionsViewModel = hiltViewModel()
) {
    val tracks by viewModel.tracks.collectAsStateWithLifecycle()
    CollectionScreen(
        title = viewModel.type.title,
        subtitle = viewModel.type.description,
        artworkPath = tracks?.firstOrNull { it.artworkPath != null }?.artworkPath,
        tracks = tracks,
        actions = actions,
        placeholder = Icons.Default.AutoAwesome
    )
}
