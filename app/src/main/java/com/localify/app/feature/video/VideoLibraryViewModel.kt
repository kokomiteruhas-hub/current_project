package com.localify.app.feature.video

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localify.app.domain.repository.SettingsRepository
import com.localify.app.domain.repository.VideoItem
import com.localify.app.domain.repository.VideoRepository
import com.localify.app.domain.video.PlayabilityResult
import com.localify.app.domain.video.VideoSortKey
import com.localify.app.domain.video.VideoViewMode
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class VideoLibraryViewModel @Inject constructor(
    private val repository: VideoRepository,
    private val settings: SettingsRepository
) : ViewModel() {
    /** null = masih memuat. */
    val videos: StateFlow<List<VideoItem>?> = repository.observeVideos()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Tampilan dan urutan tab Video: satu pengaturan untuk seluruh tab, diingat setelah aplikasi ditutup. */
    val viewMode: StateFlow<VideoViewMode> = settings.observeVideoViewMode().map { VideoViewMode.fromStored(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), VideoViewMode.LARGE)
    val sortKey: StateFlow<VideoSortKey> = settings.observeVideoSortKey().map { VideoSortKey.fromStored(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), VideoSortKey.NAME)
    val sortDescending: StateFlow<Boolean> = settings.observeVideoSortDescending()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    fun setViewMode(mode: VideoViewMode) { viewModelScope.launch { settings.setVideoViewMode(mode.stored) } }
    fun setSort(key: VideoSortKey, descending: Boolean) { viewModelScope.launch { settings.setVideoSort(key.stored, descending) } }

    private val _check = MutableStateFlow<Pair<String, PlayabilityResult>?>(null)
    val check: StateFlow<Pair<String, PlayabilityResult>?> = _check.asStateFlow()

    suspend fun thumbnail(id: String): String? = repository.thumbnailPath(id)

    fun checkFormat(id: String) {
        viewModelScope.launch { _check.value = id to repository.checkPlayability(id) }
    }

    fun clearCheck() { _check.value = null }

    /** URI berkas video (untuk pratinjau header); null bila video hilang. */
    suspend fun videoUri(id: String): String? = repository.videoPlayItems(listOf(id))[id]?.uri

    private val _info = MutableStateFlow<Pair<String, List<com.localify.app.domain.video.InfoSection>>?>(null)
    val info: StateFlow<Pair<String, List<com.localify.app.domain.video.InfoSection>>?> = _info.asStateFlow()

    fun loadInfo(id: String) {
        _info.value = null
        viewModelScope.launch { _info.value = id to repository.videoInfo(id) }
    }
}
