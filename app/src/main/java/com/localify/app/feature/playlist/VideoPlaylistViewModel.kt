package com.localify.app.feature.playlist

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localify.app.data.repository.VideoPlaylistRepository
import com.localify.app.domain.playlist.CoverStyle
import com.localify.app.domain.playlist.PlaylistEntry
import com.localify.app.domain.playlist.PlaylistInfo
import com.localify.app.domain.playlist.PlaylistRepeat
import com.localify.app.domain.playlist.PlaylistSettings
import com.localify.app.domain.playlist.PlaylistSort
import com.localify.app.domain.repository.PlaybackController
import com.localify.app.domain.repository.VideoRepository
import com.localify.app.domain.video.VideoMediaIds
import com.localify.app.feature.video.VideoUi
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Mulai pemutaran lewat playlist: pakai pemutar tunggal yang ada ([PlaybackController.playVideos]); tidak ada pemutar baru. Mencatat sesi playlist
 * (snapshot urutan + wajib selesai) SEBELUM antrean dipasang, sehingga pelacak di service langsung terhubung saat antrean cocok.
 */
class VideoPlaylistPlayer @Inject constructor(
    private val videos: VideoRepository,
    private val playback: PlaybackController,
    private val repo: VideoPlaylistRepository
) {
    /** [orderedIds] = urutan yang sedang dilihat. [startId] null = dari awal. Video hilang/tidak dapat diputar dilewati. Mengembalikan false bila tidak ada yang bisa diputar. */
    suspend fun play(playlistId: Long, orderedIds: List<String>, startId: String?, shuffle: Boolean): Boolean {
        playback.connect()
        val usable = videos.videoItems(orderedIds).filter { !it.isMissing && it.playable }.map { it.id }
        if (usable.isEmpty()) return false
        val queue = if (shuffle) usable.shuffled() else usable // acak hanya untuk sesi ini; urutan tersimpan tidak berubah
        val start = startId?.takeIf { it in queue } ?: queue.first()
        val (items, index) = videos.playItems(queue, start) ?: return false
        repo.startSession(playlistId, items.map { it.id }, index)
        VideoUi.playSource.value = com.localify.app.domain.video.VideoPlaySource.Playlist(playlistId)
        playback.playVideos(items, index)
        VideoUi.openNowPlaying.value = true
        return true
    }
}

@HiltViewModel
class VideoPlaylistViewModel @Inject constructor(
    private val repo: VideoPlaylistRepository,
    private val player: VideoPlaylistPlayer,
    playback: PlaybackController
) : ViewModel() {
    val playlists: StateFlow<List<PlaylistInfo>?> = repo.observePlaylists().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val allItems: StateFlow<Map<Long, List<PlaylistEntry>>> = repo.observeAllItems().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())
    val favorites: StateFlow<Map<String, Long>> = repo.observeFavorites().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())
    val cardOrder: StateFlow<List<Long>> = repo.observeCardOrder().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    fun setCardOrder(ids: List<Long>) { viewModelScope.launch { repo.setCardOrder(ids) } }
    val settings: StateFlow<PlaylistSettings> = repo.observeSettings().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PlaylistSettings())

    /** Id video yang sedang diputar (null bila bukan video); hanya berubah saat item berganti, bukan tiap posisi. */
    val nowPlayingVideoId: StateFlow<String?> = playback.state
        .map { s -> s.current?.id?.takeIf { s.isVideo && VideoMediaIds.isVideo(it) }?.let { VideoMediaIds.videoIdOf(it) } }
        .distinctUntilChanged().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init { viewModelScope.launch { runCatching { repo.ensureSystem() } } }

    fun playlist(id: Long): Flow<PlaylistInfo?> = repo.observePlaylist(id)
    fun items(id: Long): Flow<List<PlaylistEntry>> = repo.observeItems(id)

    fun play(playlistId: Long, orderedIds: List<String>, startId: String?, shuffle: Boolean, onNone: () -> Unit = {}) {
        viewModelScope.launch { if (!player.play(playlistId, orderedIds, startId, shuffle)) onNone() }
    }

    fun create(name: String, thenAdd: List<String> = emptyList(), onCreated: (Long) -> Unit = {}) {
        viewModelScope.launch { val id = repo.create(name); if (thenAdd.isNotEmpty()) repo.addVideos(id, thenAdd); onCreated(id) }
    }
    fun rename(id: Long, name: String) { viewModelScope.launch { repo.rename(id, name) } }
    fun delete(id: Long) { viewModelScope.launch { repo.delete(id) } }
    fun setSort(id: Long, sort: PlaylistSort) { viewModelScope.launch { repo.setSort(id, sort) } }
    fun addVideos(id: Long, ids: List<String>, onDone: (Int) -> Unit = {}) { viewModelScope.launch { onDone(repo.addVideos(id, ids)) } }
    fun removeVideos(id: Long, ids: List<String>) { viewModelScope.launch { repo.removeVideos(id, ids) } }
    fun applyOrder(id: Long, old: List<String>, new: List<String>) { viewModelScope.launch { repo.applyOrder(id, old, new) } }
    fun setFavorite(videoId: String, on: Boolean) { viewModelScope.launch { repo.setFavorite(videoId, on) } }
    fun setShortsFavorite(videoId: String, on: Boolean) { viewModelScope.launch { repo.setShortsFavorite(videoId, on) } }
    fun setCoverMode(id: Long, mode: CoverStyle?) { viewModelScope.launch { repo.setCoverMode(id, mode) } }
    fun importCover(id: Long, uri: Uri, onResult: (Boolean) -> Unit = {}) { viewModelScope.launch { onResult(repo.importCover(id, uri)) } }

    fun setCoverStyle(s: CoverStyle) { viewModelScope.launch { repo.setCoverStyle(s) } }
    fun setAutoplayNext(on: Boolean) { viewModelScope.launch { repo.setAutoplayNext(on) } }
    fun setRepeat(r: PlaylistRepeat) { viewModelScope.launch { repo.setRepeat(r) } }
}
