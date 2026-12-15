package com.localify.app.feature.video

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localify.app.domain.model.PlaybackState
import com.localify.app.domain.repository.BookmarkRepository
import com.localify.app.domain.repository.PlaybackController
import com.localify.app.domain.repository.VideoBookmark
import com.localify.app.domain.video.VideoMediaIds
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Bookmark untuk video yang sedang diputar: daftar, tambah di posisi sekarang, lompat, ganti nama, hapus. */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class BookmarkViewModel @Inject constructor(
    private val playback: PlaybackController,
    private val repository: BookmarkRepository,
    private val videos: com.localify.app.domain.repository.VideoRepository
) : ViewModel() {
    val state: StateFlow<PlaybackState> = playback.state

    private val videoId: StateFlow<String?> = playback.state
        .map { s -> s.current?.id?.takeIf { s.isVideo && VideoMediaIds.isVideo(it) }?.let { VideoMediaIds.videoIdOf(it) } }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val mediaKey: StateFlow<String?> = videoId.mapLatest { id -> id?.let { repository.mediaKeyOf(it) } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Bab dari berkas video (kosong bila tidak ada); dibaca sekali per video. */
    val chapters: StateFlow<List<com.localify.app.domain.video.Chapter>> = videoId
        .mapLatest { id -> id?.let { runCatching { videos.chapters(it) }.getOrDefault(emptyList()) }.orEmpty() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val bookmarks: StateFlow<List<VideoBookmark>> = mediaKey.flatMapLatest { k -> k?.let { repository.observe(it) } ?: flowOf(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val message = MutableStateFlow<String?>(null)

    fun addHere() {
        val k = mediaKey.value ?: return
        val pos = playback.state.value.positionMs
        viewModelScope.launch {
            message.value = if (repository.add(k, pos)) null else "Sudah ada bookmark di posisi ini."
        }
    }

    fun jumpTo(b: VideoBookmark) = playback.seekTo(b.positionMs)
    fun jumpTo(ms: Long) = playback.seekTo(ms)
    fun rename(id: Long, name: String) { viewModelScope.launch { repository.rename(id, name) } }
    fun delete(id: Long) { viewModelScope.launch { repository.delete(id) } }
}
