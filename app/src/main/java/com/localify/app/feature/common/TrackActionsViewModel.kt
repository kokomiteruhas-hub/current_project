package com.localify.app.feature.common

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localify.app.domain.model.Track
import com.localify.app.domain.model.UserPlaylist
import com.localify.app.domain.repository.DiscoveryRepository
import com.localify.app.domain.repository.LibraryRepository
import com.localify.app.domain.repository.PlaybackController
import com.localify.app.domain.repository.PlaylistRepository
import com.localify.app.domain.usecase.CreatePlaylistUseCase
import com.localify.app.domain.usecase.SetFavoriteUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Aksi yang sama di semua daftar lagu: putar, antrean, favorit, tambah ke playlist. */
@HiltViewModel
class TrackActionsViewModel @Inject constructor(
    library: LibraryRepository,
    private val playlists: PlaylistRepository,
    private val setFavoriteUseCase: SetFavoriteUseCase,
    private val createPlaylistUseCase: CreatePlaylistUseCase,
    private val playback: PlaybackController,
    private val discovery: DiscoveryRepository
) : ViewModel() {
    val favoriteIds: StateFlow<Set<String>> = library.observeFavoriteIds()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())
    val userPlaylists: StateFlow<List<UserPlaylist>> = library.observePlaylists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun play(tracks: List<Track>, index: Int) = playback.playTracks(tracks, index)

    fun playAll(tracks: List<Track>) {
        val first = tracks.indexOfFirst { !it.isMissing }
        if (first >= 0) playback.playTracks(tracks, first)
    }

    fun playShuffled(tracks: List<Track>) = playback.playShuffled(tracks)
    fun addToQueue(track: Track) = playback.addToQueue(track)

    /** Mengacak berbobot: favorit & belum pernah diputar lebih sering muncul, yang baru diputar ditahan. */
    fun playSmartShuffle(tracks: List<Track>) {
        viewModelScope.launch { playback.playPrepared(discovery.smartShuffle(tracks)) }
    }

    /** Radio lokal: lagu ini + lagu mirip (artis/album/genre/dekade) dari perpustakaan. */
    fun startRadio(track: Track) {
        viewModelScope.launch {
            val radio = discovery.buildRadio(track.id, RADIO_SIZE)
            if (radio.isNotEmpty()) playback.playPrepared(radio)
        }
    }

    fun setFavorite(songId: String, favorite: Boolean) {
        viewModelScope.launch { setFavoriteUseCase(songId, favorite) }
    }

    fun addToPlaylist(playlistId: Long, songId: String) {
        viewModelScope.launch { playlists.addTrack(playlistId, songId) }
    }

    fun createPlaylistAndAdd(name: String, songId: String) {
        viewModelScope.launch {
            val id = createPlaylistUseCase(name) ?: return@launch
            playlists.addTrack(id, songId)
        }
    }

    private companion object {
        const val RADIO_SIZE = 50
    }
}
