package com.localify.app.feature.playlist

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/**
 * Akses ringan untuk menu video di mana pun (tab Video, tab Media, Home): daftar id favorit video dan aksi "Simpan ke playlist". Disediakan SEKALI
 * di akar aplikasi, sehingga menu per baris tidak membuat ViewModel atau koleksi aliran sendiri.
 */
class VideoPlaylistUi(
    val favorites: Set<String>,
    val setFavorite: (String, Boolean) -> Unit,
    val addToPlaylist: (List<String>) -> Unit,
    /** Id video yang sudah ada di setidaknya satu playlist manual (Tonton Nanti atau playlist buatan pengguna); Favorit terpisah ([favorites]). */
    val inPlaylists: Set<String> = emptySet(),
    /** Id video di playlist Favorit Shorts (terpisah dari [favorites] dan tidak dihitung di [inPlaylists]); diubah lewat [setShortsFavorite] dari HUD Shorts. */
    val shortsFavorites: Set<String> = emptySet(),
    val setShortsFavorite: (String, Boolean) -> Unit = { _, _ -> }
)

val LocalVideoPlaylistUi = compositionLocalOf<VideoPlaylistUi?> { null }

@Composable
fun ProvideVideoPlaylistUi(vm: VideoPlaylistViewModel = hiltViewModel(), content: @Composable () -> Unit) {
    val favorites by vm.favorites.collectAsStateWithLifecycle()
    val allItems by vm.allItems.collectAsStateWithLifecycle()
    val playlists by vm.playlists.collectAsStateWithLifecycle()
    val shortsFavId = remember(playlists) { playlists?.firstOrNull { it.kind == com.localify.app.domain.playlist.PlaylistKind.SHORTS_FAVORITES }?.id }
    val inPlaylists = remember(allItems, shortsFavId) { allItems.filterKeys { it != shortsFavId }.values.flatMapTo(HashSet()) { l -> l.map { it.videoId } } }
    val shortsFavorites = remember(allItems, shortsFavId) { allItems[shortsFavId]?.mapTo(HashSet()) { it.videoId } ?: emptySet<String>() }
    var pending by remember { mutableStateOf<List<String>?>(null) }
    val ui = remember(favorites, inPlaylists, shortsFavorites) { VideoPlaylistUi(favorites.keys, { id, on -> vm.setFavorite(id, on) }, { pending = it }, inPlaylists, shortsFavorites, { id, on -> vm.setShortsFavorite(id, on) }) }
    CompositionLocalProvider(LocalVideoPlaylistUi provides ui) {
        content()
        pending?.let { AddToPlaylistDialog(it, vm) { pending = null } }
    }
}
