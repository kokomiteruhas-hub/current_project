package com.localify.app.feature.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localify.app.data.local.dao.WatchHistoryDao
import com.localify.app.domain.history.HistoryEntry
import com.localify.app.domain.history.HistoryListItem
import com.localify.app.domain.history.HistoryRules
import com.localify.app.domain.repository.LibraryRepository
import com.localify.app.domain.repository.PlaybackController
import com.localify.app.domain.repository.VideoRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Layar History: hanya membaca/menghapus tabel watch_history lewat Flow Room (UI ikut berubah otomatis). Pemuatan bertahap: jumlah baris
 * yang diamati ([limit]) bertambah [PAGE] tiap daftar mendekati ujung. Pencarian lewat query LIKE di database. Memutar ulang memakai pemutar yang ada.
 */
@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
@HiltViewModel
class HistoryViewModel @Inject constructor(
    private val dao: WatchHistoryDao,
    private val library: LibraryRepository,
    private val videos: VideoRepository,
    private val playback: PlaybackController
) : ViewModel() {
    val query = MutableStateFlow("")
    private val limit = MutableStateFlow(PAGE)
    private val loaded = MutableStateFlow(0)

    val items: StateFlow<List<HistoryListItem>?> = combine(query.debounce(250).distinctUntilChanged(), limit) { q, l -> q to l }
        .flatMapLatest { (q, l) -> dao.observe(if (q.isBlank()) "" else HistoryRules.likePattern(q), l) }
        .map { rows ->
            loaded.value = rows.size
            HistoryRules.buildItems(rows, HistoryRules.dayOf(System.currentTimeMillis())) as List<HistoryListItem>?
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Pratinjau Settings: [PREVIEW_MAX] baris terbaru langsung dari DB (hanya aktif selama dilihat). */
    val recent: StateFlow<List<HistoryEntry>> = dao.observe("", PREVIEW_MAX).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Total putaran per hari (seluruh riwayat) untuk header hari. */
    val dayTotals: StateFlow<Map<Long, com.localify.app.domain.history.DayTotal>> = dao.observeDayTotals().map { l -> l.associateBy { it.day } }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val total: StateFlow<Int> = dao.observeCount().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    fun setQuery(q: String) { if (q != query.value) { query.value = q; limit.value = PAGE } }

    /** Dipanggil saat daftar mendekati ujung; hanya menambah bila halaman terakhir terisi penuh (masih ada baris lain). */
    fun loadMore() { if (loaded.value >= limit.value) limit.value += PAGE }

    fun delete(entry: HistoryEntry) { viewModelScope.launch { runCatching { dao.delete(entry.id) } } }
    fun deleteAll() { viewModelScope.launch { runCatching { dao.deleteAll() } } }

    suspend fun thumbnail(videoId: String): String? = videos.thumbnailPath(videoId)

    /** Lagu: putar lewat pemutar yang ada; mengembalikan false bila lagunya sudah tidak ada. Video/Shorts diputar layar lewat VideoPlayerViewModel. */
    fun playMusic(entry: HistoryEntry, onMissing: () -> Unit) {
        viewModelScope.launch {
            val track = runCatching { library.tracksByIds(listOf(entry.mediaId)).firstOrNull() }.getOrNull()?.takeIf { !it.isMissing }
            if (track == null) onMissing() else playback.playTracks(listOf(track), 0)
        }
    }

    private companion object { const val PAGE = 60 }
}
