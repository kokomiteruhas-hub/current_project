package com.localify.app.feature.detail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localify.app.domain.model.Album
import com.localify.app.domain.model.Artist
import com.localify.app.domain.model.MusicFolder
import com.localify.app.domain.model.SmartPlaylist
import com.localify.app.domain.model.Track
import com.localify.app.domain.model.UserPlaylist
import com.localify.app.domain.repository.CatalogRepository
import com.localify.app.domain.repository.DiscoveryRepository
import com.localify.app.domain.repository.LibraryRepository
import com.localify.app.domain.repository.PlaylistRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

private fun <T> Flow<T>.asState(scope: kotlinx.coroutines.CoroutineScope, initial: T): StateFlow<T> =
    stateIn(scope, SharingStarted.WhileSubscribed(5_000), initial)

@HiltViewModel
class AlbumDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    catalog: CatalogRepository
) : ViewModel() {
    private val albumId: Long = checkNotNull(savedStateHandle["albumId"])
    val album: StateFlow<Album?> = catalog.observeAlbum(albumId).asState(viewModelScope, null)
    val tracks: StateFlow<List<Track>?> = catalog.observeAlbumTracks(albumId).asState(viewModelScope, null)
}

@HiltViewModel
class ArtistDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    catalog: CatalogRepository
) : ViewModel() {
    private val artistId: Long = checkNotNull(savedStateHandle["artistId"])
    val artist: StateFlow<Artist?> = catalog.observeArtist(artistId).asState(viewModelScope, null)
    val tracks: StateFlow<List<Track>?> = catalog.observeArtistTracks(artistId).asState(viewModelScope, null)
    val albums: StateFlow<List<Album>> = catalog.observeArtistAlbums(artistId).asState(viewModelScope, emptyList())
}

@HiltViewModel
class PlaylistDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val playlists: PlaylistRepository,
    private val library: LibraryRepository
) : ViewModel() {
    private val playlistId: Long = checkNotNull(savedStateHandle["playlistId"])
    val playlist: StateFlow<UserPlaylist?> = playlists.observePlaylist(playlistId).asState(viewModelScope, null)
    val tracks: StateFlow<List<Track>?> = playlists.observePlaylistTracks(playlistId).asState(viewModelScope, null)

    fun rename(name: String) {
        val trimmed = name.trim()
        if (trimmed.isNotEmpty()) viewModelScope.launch { playlists.rename(playlistId, trimmed) }
    }

    fun removeTrack(songId: String) {
        viewModelScope.launch { playlists.removeTrack(playlistId, songId) }
    }

    /** Menghapus playlist (lagu dan file musik tidak ikut terhapus), lalu memanggil [onDone]. */
    fun delete(onDone: () -> Unit) {
        viewModelScope.launch {
            library.deletePlaylist(playlistId)
            onDone()
        }
    }
}

@HiltViewModel
class GenreDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    catalog: CatalogRepository
) : ViewModel() {
    val genreName: String = checkNotNull(savedStateHandle["genre"])
    val tracks: StateFlow<List<Track>?> = catalog.observeGenreTracks(genreName).asState(viewModelScope, null)
}

@HiltViewModel
class FolderDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    catalog: CatalogRepository
) : ViewModel() {
    private val folderId: Long = checkNotNull(savedStateHandle["folderId"])
    val folder: StateFlow<MusicFolder?> = catalog.observeFolder(folderId).asState(viewModelScope, null)
    val tracks: StateFlow<List<Track>?> = catalog.observeFolderTracks(folderId).asState(viewModelScope, null)
}

@HiltViewModel
class SmartPlaylistDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    discovery: DiscoveryRepository
) : ViewModel() {
    val type: SmartPlaylist = SmartPlaylist.valueOf(checkNotNull(savedStateHandle.get<String>("type")))
    val tracks: StateFlow<List<Track>?> = discovery.observeSmartPlaylist(type).asState(viewModelScope, null)
}
