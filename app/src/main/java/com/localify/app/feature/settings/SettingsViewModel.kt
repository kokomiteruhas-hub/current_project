package com.localify.app.feature.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localify.app.domain.model.MusicFolder
import com.localify.app.domain.model.ScanState
import com.localify.app.domain.repository.LibraryScanner
import com.localify.app.domain.repository.ScanRepository
import com.localify.app.domain.repository.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    repository: ScanRepository,
    private val scanner: LibraryScanner,
    private val settings: SettingsRepository,
    private val videos: com.localify.app.domain.repository.VideoRepository
) : ViewModel() {
    val folders: StateFlow<List<MusicFolder>> = repository.observeFolders()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val scanState: StateFlow<ScanState> = scanner.state
    val playPauseFadeMs: StateFlow<Int> = settings.observePlayPauseFadeMs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val crossfadeSeconds: StateFlow<Int> = settings.observeCrossfadeSeconds()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val homeHeader: StateFlow<com.localify.app.domain.home.HomeHeaderSettings> = settings.observeHomeHeader()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), com.localify.app.domain.home.HomeHeaderSettings())

    val replayGain: StateFlow<com.localify.app.domain.audio.ReplayGainSettings> = settings.observeReplayGain()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), com.localify.app.domain.audio.ReplayGainSettings())
    fun setReplayGain(s: com.localify.app.domain.audio.ReplayGainSettings) { viewModelScope.launch { settings.setReplayGain(s) } }

    val videoSeek: StateFlow<com.localify.app.domain.video.VideoSeekSettings> = settings.observeVideoSeek()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), com.localify.app.domain.video.VideoSeekSettings())
    fun setVideoSeek(s: com.localify.app.domain.video.VideoSeekSettings) { viewModelScope.launch { settings.setVideoSeek(s) } }

    fun setHomeHeader(s: com.localify.app.domain.home.HomeHeaderSettings) {
        com.localify.app.domain.home.FeaturedRefresh.refreshAfterMs = s.refreshAfterMs
        viewModelScope.launch { settings.setHomeHeader(s) }
    }

    val bluetoothAutoPlay: StateFlow<Boolean> = settings.observeBluetoothAutoPlay()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    fun setBluetoothAutoPlay(enabled: Boolean) { viewModelScope.launch { settings.setBluetoothAutoPlay(enabled) } }

    val mediaStoreEnabled: StateFlow<Boolean> = settings.observeMediaStoreEnabled()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val mediaStoreVideoEnabled: StateFlow<Boolean> = settings.observeMediaStoreVideoEnabled()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    /** Menyalakan pemindaian video perangkat (izin sudah ditangani pemanggil); mematikan hanya menghentikan pindai berikutnya. */
    fun setMediaStoreVideoEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settings.setMediaStoreVideoEnabled(enabled)
            if (enabled) scanner.scanDeviceMedia()
        }
    }

    private val _thumbBytes = kotlinx.coroutines.flow.MutableStateFlow(0L)
    /** Ukuran cache thumbnail video saat ini (byte). */
    val thumbnailCacheBytes: StateFlow<Long> = _thumbBytes

    fun refreshThumbnailCache() { viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) { _thumbBytes.value = videos.thumbnailCacheBytes() } }

    fun clearThumbnailCache() {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            videos.clearThumbnails()
            _thumbBytes.value = videos.thumbnailCacheBytes()
        }
    }

    /** Menyalakan memindai audio perangkat (izin sudah diberikan oleh pemanggil); mematikan hanya menghentikan pindai berikutnya. */
    fun setMediaStoreEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settings.setMediaStoreEnabled(enabled)
            if (enabled) scanner.scanDeviceMedia()
        }
    }

    /** Saklar global "Sertakan Folder Tersembunyi dan .nomedia". Nilai disimpan dulu (persisten), lalu semua folder SAF dipindai ulang; item yang tak terlihat lagi hanya ditandai isMissing (tidak dihapus) dan dipulihkan saat saklar menyala lagi. */
    val scanIncludeHidden: StateFlow<Boolean> = settings.observeScanIncludeHidden()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    fun setScanIncludeHidden(enabled: Boolean) {
        viewModelScope.launch {
            settings.setScanIncludeHidden(enabled)
            scanner.rescanAll()
        }
    }

    fun onFolderPicked(uri: Uri) = scanner.addFolderAndScan(uri.toString())
    fun rescan() = scanner.rescanAll()
    fun setCrossfade(seconds: Int) { viewModelScope.launch { settings.setCrossfadeSeconds(seconds) } }
    fun setPlayPauseFade(ms: Int) { viewModelScope.launch { settings.setPlayPauseFadeMs(ms) } }
}
