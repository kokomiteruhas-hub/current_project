package com.localify.app.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localify.app.domain.model.Album
import com.localify.app.domain.model.Artist
import com.localify.app.domain.model.Genre
import com.localify.app.domain.model.Track
import com.localify.app.domain.model.UserPlaylist
import com.localify.app.domain.repository.CatalogRepository
import com.localify.app.domain.repository.DiscoveryRepository
import com.localify.app.domain.repository.LibraryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class HomeUiState(
    val isLoading: Boolean = true,
    val error: String? = null,
    val recentlyPlayed: List<Track> = emptyList(),
    val recentlyAdded: List<Track> = emptyList(),
    val mostPlayed: List<Track> = emptyList(),
    val playlists: List<UserPlaylist> = emptyList(),
    val favoriteAlbums: List<Album> = emptyList(),
    val favoriteArtists: List<Artist> = emptyList(),
    val genres: List<Genre> = emptyList()
) {
    val isEmpty: Boolean
        get() = recentlyPlayed.isEmpty() && recentlyAdded.isEmpty() && mostPlayed.isEmpty() &&
            playlists.isEmpty() && favoriteAlbums.isEmpty() && favoriteArtists.isEmpty() && genres.isEmpty()
}

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val library: LibraryRepository,
    catalog: CatalogRepository,
    private val discovery: DiscoveryRepository,
    private val settings: com.localify.app.domain.repository.SettingsRepository
) : ViewModel() {
    /** Riwayat tampil rekomendasi header; null = masih dimuat. */
    private val _featuredHistory = MutableStateFlow<com.localify.app.domain.home.FeaturedHistory?>(null)
    val featuredHistory: StateFlow<com.localify.app.domain.home.FeaturedHistory?> = _featuredHistory

    fun saveFeaturedHistory(h: com.localify.app.domain.home.FeaturedHistory) {
        _featuredHistory.value = h
        viewModelScope.launch { runCatching { settings.setFeaturedHistory(h.encode()) } }
    }

    val headerSettings: StateFlow<com.localify.app.domain.home.HomeHeaderSettings> = settings.observeHomeHeader()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), com.localify.app.domain.home.HomeHeaderSettings())

    val uiState: StateFlow<HomeUiState> = combine(
        combine(
            library.observeRecentlyPlayed(SECTION_LIMIT),
            library.observeRecentlyAdded(SECTION_LIMIT),
            library.observeMostPlayed(SECTION_LIMIT)
        ) { played, added, most -> Triple(played, added, most) },
        combine(
            library.observePlaylists(),
            catalog.observeFavoriteAlbums(SECTION_LIMIT),
            catalog.observeFavoriteArtists(SECTION_LIMIT)
        ) { playlists, albums, artists -> Triple(playlists, albums, artists) },
        catalog.observeGenres()
    ) { tracks, collections, genres ->
        HomeUiState(
            isLoading = false,
            recentlyPlayed = tracks.first,
            recentlyAdded = tracks.second,
            mostPlayed = tracks.third,
            playlists = collections.first,
            favoriteAlbums = collections.second,
            favoriteArtists = collections.third,
            genres = genres
        )
    }
        .catch { emit(HomeUiState(isLoading = false, error = it.message ?: "Gagal memuat Home")) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    /** Lagu bersampul dan tersedia untuk kolam header; disaring di luar thread UI (library besar tidak membebani layar). */
    /** Folder yang diblokir dari rekomendasi (Your Library); dipakai menyaring kolam header. */
    val blockedFolders: StateFlow<Set<String>> = settings.observeFeaturedBlockedFolders()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    val artworkTracks: StateFlow<List<com.localify.app.domain.home.FeaturedSong>?> = library.observeFeaturedSongs()
        .flowOn(kotlinx.coroutines.Dispatchers.Default)
        .distinctUntilChanged()
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null) // null = belum dimuat (header menunggu agar pilihan tidak berubah dua kali)

    /**
     * Rekomendasi lokal; dihitung ulang hanya bila data relevan berubah ([com.localify.app.domain.home.RecommendationSignature]: daftar
     * baru ditambahkan dan daftar paling sering diputar), bukan tiap data Home berubah. Aliran ini HANYA aktif selagi Home tampil
     * (WhileSubscribed). Hasil terakhir disimpan, jadi kembali ke Home tidak mengacak ulang.
     */
    private var lastRecommendationKey = 0
    private var lastRecommendationsReady = false
    private var lastRecommendations: List<Track> = emptyList()
    val recommendations: StateFlow<List<Track>> = uiState.filter { !it.isLoading }
        .map { com.localify.app.domain.home.RecommendationSignature.of(it.recentlyAdded.map { t -> t.id }, it.mostPlayed.map { t -> t.id }) }
        .distinctUntilChanged().map { signature ->
        if (!lastRecommendationsReady || signature != lastRecommendationKey) {
            lastRecommendationsReady = true
            lastRecommendationKey = signature
            lastRecommendations = runCatching { discovery.recommendations(SECTION_LIMIT) }.getOrDefault(emptyList())
        }
        lastRecommendations
    }.flowOn(kotlinx.coroutines.Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Data lengkap lagu terpilih untuk slide header (kolam hanya membawa id, sampul, dan folder). */
    suspend fun tracksOf(ids: List<String>): List<Track> = library.tracksByIds(ids)

    /**
     * Slide [key] benar-benar terlihat: catat satu tampil (sekali per item per pilihan) dan simpan riwayat bila berubah.
     * Aman dipanggil berulang; [com.localify.app.domain.home.FeaturedSession.markShown] menjaga agar tidak terhitung dua kali.
     */
    fun onFeaturedSeen(key: String, s: com.localify.app.domain.home.HomeHeaderSettings) {
        val history = _featuredHistory.value ?: return
        if (com.localify.app.domain.home.FeaturedSession.markShown(key, history, restMs = s.restMs, showMin = s.showMin, showMax = s.showMax)) {
            com.localify.app.domain.home.FeaturedSession.takePendingHistory()?.let(::saveFeaturedHistory)
        }
    }

    init {
        viewModelScope.launch {
            _featuredHistory.value = com.localify.app.domain.home.FeaturedHistory.parse(runCatching { settings.getFeaturedHistory() }.getOrNull())
        }
    }

    private companion object {
        const val SECTION_LIMIT = 10
    }
}
