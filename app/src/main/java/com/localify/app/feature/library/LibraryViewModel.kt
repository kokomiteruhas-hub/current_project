package com.localify.app.feature.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localify.app.domain.model.Album
import com.localify.app.domain.model.Artist
import com.localify.app.domain.model.MusicFolder
import com.localify.app.domain.model.Track
import com.localify.app.domain.model.UserPlaylist
import com.localify.app.domain.repository.CatalogRepository
import com.localify.app.domain.repository.LibraryRepository
import com.localify.app.domain.usecase.CreatePlaylistUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Daftar bernilai null = masih memuat. */
@HiltViewModel
class LibraryViewModel @Inject constructor(
    library: LibraryRepository,
    catalog: CatalogRepository,
    private val createPlaylistUseCase: CreatePlaylistUseCase
) : ViewModel() {
    val songs: StateFlow<List<Track>?> = library.observeTracks().state()
    val favorites: StateFlow<List<Track>?> = library.observeFavoriteTracks().state()
    val playlists: StateFlow<List<UserPlaylist>?> = library.observePlaylists().state()
    val albums: StateFlow<List<Album>?> = catalog.observeAlbums().state()
    val artists: StateFlow<List<Artist>?> = catalog.observeArtists().state()
    val folders: StateFlow<List<MusicFolder>?> = catalog.observeFolders().state()

    /** Statistik putar per lagu untuk urutan "Terakhir diputar"/"Paling sering diputar" (kosong sampai ada riwayat). */
    val playStats: StateFlow<Map<String, com.localify.app.domain.model.SongPlayStat>> = library.observePlayStats()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    fun createPlaylist(name: String) { viewModelScope.launch { createPlaylistUseCase(name) } }

    private fun <T> kotlinx.coroutines.flow.Flow<List<T>>.state(): StateFlow<List<T>?> =
        stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}
