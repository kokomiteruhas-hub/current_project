package com.localify.app.feature.video

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localify.app.data.repository.VideoPlaylistRepository
import com.localify.app.domain.reco.RecommendationPicker
import com.localify.app.domain.repository.PlaybackController
import com.localify.app.domain.repository.VideoItem
import com.localify.app.domain.repository.VideoRepository
import com.localify.app.domain.video.RecoPlaylist
import com.localify.app.domain.video.RecoTab
import com.localify.app.domain.video.RecoVideo
import com.localify.app.domain.video.RecommendationTabs
import com.localify.app.domain.video.VideoMediaIds
import com.localify.app.domain.video.VideoPlaySource
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** Tab dan data baris overlay rekomendasi video. [items] hanya berisi video pada tab (untuk judul dan durasi); thumbnail dimuat lazy per baris. */
data class RecoOverlayUi(val tabs: List<RecoTab> = emptyList(), val items: Map<String, VideoItem> = emptyMap(), val loaded: Boolean = false)

/**
 * Data overlay rekomendasi video. Hanya bekerja selagi overlay dibuka ([setActive]): membaca daftar video dari database yang ada (tanpa pemindaian ulang) dan
 * menyusun tab di thread latar. Pemilihan "Untuk Anda" memakai [RecommendationPicker] (pool khusus video) sekali tiap overlay dibuka, jadi daftar tidak berubah selama dilihat.
 */
@HiltViewModel
class RecommendationOverlayViewModel @Inject constructor(
    private val videos: VideoRepository,
    private val playlists: VideoPlaylistRepository,
    playback: PlaybackController
) : ViewModel() {
    private val active = MutableStateFlow(false)
    @Volatile private var pickPending = false
    private var forYou: List<String> = emptyList()

    private val currentVideoId = playback.state
        .map { s -> s.current?.id?.takeIf { s.isVideo && VideoMediaIds.isVideo(it) }?.let { VideoMediaIds.videoIdOf(it) } }
        .distinctUntilChanged()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val playlistFlow = VideoUi.playSource.flatMapLatest { src ->
        if (src is VideoPlaySource.Playlist) {
            combine(playlists.observePlaylist(src.id), playlists.observeItems(src.id)) { info, items ->
                info?.let { RecoPlaylist(it.name, items.sortedBy { e -> e.position }.map { e -> e.videoId }) }
            }
        } else flowOf(null)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val ui: StateFlow<RecoOverlayUi> = active.flatMapLatest { on ->
        if (!on) flowOf(RecoOverlayUi())
        else combine(videos.observeVideos(), currentVideoId, VideoUi.playSource, playlistFlow) { all, cur, src, pl ->
            val reco = all.map { RecoVideo(it.id, it.volumeName, it.relativePath, it.isMissing, it.playable) }
            if (pickPending) { pickPending = false; forYou = RecommendationTabs.pickForYou(picker, reco, cur) }
            val ok = RecommendationTabs.usable(reco).mapTo(HashSet()) { it.id }
            val tabs = RecommendationTabs.build(reco, cur, src, pl, forYou.filter { it in ok && it != cur })
            val wanted = tabs.flatMapTo(HashSet()) { it.ids }
            RecoOverlayUi(tabs, all.filter { it.id in wanted }.associateBy { it.id }, loaded = true)
        }.flowOn(Dispatchers.Default)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, RecoOverlayUi())

    /** Dipanggil saat overlay mulai terlihat (true) dan saat sepenuhnya tertutup (false). */
    fun setActive(on: Boolean) {
        if (on && !active.value) pickPending = true
        active.value = on
    }

    private companion object {
        /** Satu pool video untuk seluruh proses: tidak mengulang rekomendasi sampai pool habis, lintas pembukaan overlay. Hanya disentuh dari satu aliran (combine di atas). */
        val picker = RecommendationPicker()
    }
}
