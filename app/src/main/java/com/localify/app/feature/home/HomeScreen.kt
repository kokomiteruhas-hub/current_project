package com.localify.app.feature.home

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.localify.app.domain.repository.VideoItem
import com.localify.app.feature.video.VideoDetailHost
import com.localify.app.feature.video.VideoLibraryViewModel
import com.localify.app.feature.video.recentVideoCarousel
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localify.app.core.design.Sizes
import com.localify.app.core.design.Spacing
import com.localify.app.core.design.components.EmptyState
import com.localify.app.core.design.components.ErrorState
import com.localify.app.core.design.components.LoadingState
import com.localify.app.core.design.components.MediaCard
import com.localify.app.core.design.components.SectionHeader
import com.localify.app.domain.model.SmartPlaylist
import com.localify.app.domain.model.Track
import com.localify.app.feature.common.TrackActionsViewModel
import com.localify.app.navigation.LocalAppNavigator

@Composable
fun HomeScreen(
    viewModel: HomeViewModel = hiltViewModel(),
    actions: TrackActionsViewModel = hiltViewModel()
) {
    com.localify.app.core.window.ImmersivePageEffect(com.localify.app.domain.ui.ImmersivePage.HOME)
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val recommendations by viewModel.recommendations.collectAsStateWithLifecycle()
    val navigator = LocalAppNavigator.current
    // Video (Phase 9): tiga baris video. Pengurutan seluruh daftar dilakukan di luar thread UI; null = masih dihitung.
    val videoVm: VideoLibraryViewModel = hiltViewModel()
    val allVideos by videoVm.videos.collectAsStateWithLifecycle()
    val rails by produceState<VideoRails?>(null, allVideos) {
        val list = allVideos.orEmpty()
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            VideoRails(
                recent = list.filter { !it.isMissing }.sortedByDescending { it.dateAdded }.take(15),
                mostPlayed = list.filter { !it.isMissing && it.playCount > 0 }.sortedByDescending { it.playCount }.take(15),
                recentlyPlayed = list.filter { !it.isMissing && it.lastPlayedAt > 0 }.sortedByDescending { it.lastPlayedAt }.take(15)
            )
        }
    }
    val recentVideos = rails?.recent.orEmpty()
    val mostPlayedVideos = rails?.mostPlayed.orEmpty()
    val recentlyPlayedVideos = rails?.recentlyPlayed.orEmpty()
    val playerVm: com.localify.app.feature.video.VideoPlayerViewModel = hiltViewModel()
    var selectedVideo by remember { mutableStateOf<VideoItem?>(null) }
    // Ketuk memutar (antrean = baris yang diketuk); format tidak didukung: rincian.
    fun playOrInfo(list: List<VideoItem>, v: VideoItem) {
        if (!v.playable) selectedVideo = v else playerVm.play(list.map { it.id }, v.id, com.localify.app.domain.video.VideoPlaySource.Home)
    }
    // Header rekomendasi: lagu wajib bersampul, video disaring (thumbnail tidak hitam). Semua kerja berat (penyaringan, penyusunan kolam,
    // pemilihan) berjalan di luar thread UI; layar menampilkan kerangka sampai hasilnya siap.
    val artTracks by viewModel.artworkTracks.collectAsStateWithLifecycle()
    val headerSettings by viewModel.headerSettings.collectAsStateWithLifecycle()
    // Ambang segar-ulang dari pengaturan (dibaca saat aplikasi kembali dari latar).
    LaunchedEffect(headerSettings.refreshAfterMs) { com.localify.app.domain.home.FeaturedRefresh.refreshAfterMs = headerSettings.refreshAfterMs }
    // Kunci stabil daftar video (dihitung di luar thread UI): pembaruan kecil (hitungan putar, posisi terakhir) tidak memicu penyaringan ulang.
    val videoKey by produceState<Int?>(null, allVideos) {
        value = allVideos?.let { v -> kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { v.size * 31 + v.sumOf { it.id.hashCode() } } }
    }
    val vetted by produceState<List<VideoItem>?>(null, videoKey, headerSettings.slotCount) {
        value = allVideos?.let { FeaturedVideoVetter.vet(it, videoVm, FeaturedVideoVetter.wantFor(headerSettings.slotCount)) }
    }
    val history by viewModel.featuredHistory.collectAsStateWithLifecycle()
    val blockedFolders by viewModel.blockedFolders.collectAsStateWithLifecycle()
    val epoch by com.localify.app.domain.home.FeaturedRefresh.epoch.collectAsStateWithLifecycle()
    // null = masih dihitung; nilai lama bertahan selama penghitungan ulang (tidak berkedip).
    val featured by produceState<List<FeaturedSlide>?>(null, artTracks, vetted, headerSettings.enabled, headerSettings.slotCount, headerSettings.minVideos, headerSettings.minSongs, history == null, epoch, blockedFolders) {
        val hist = history
        val vettedVideos = vetted
        if (!headerSettings.enabled) { value = emptyList(); return@produceState }
        val tracks = artTracks
        if (hist == null || vettedVideos == null || tracks == null) return@produceState
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            // Folder yang tidak diizinkan (Your Library) beserta subfoldernya tidak ikut kolam rekomendasi.
            val okSongs = tracks.filter { com.localify.app.domain.home.FeaturedFolderRules.isSongAllowed(blockedFolders, it.folderId) }
            val okVideos = vettedVideos.filter { com.localify.app.domain.home.FeaturedFolderRules.isVideoAllowed(blockedFolders, it.volumeName, it.relativePath) }
            val videosById = okVideos.associateBy { it.id }
            val pool = okSongs.map { com.localify.app.domain.home.FeaturedCandidate.Song(it.id, it.artworkPath, false) } +
                okVideos.map { com.localify.app.domain.home.FeaturedCandidate.Video(it.id, it.isMissing, it.playable, it.durationMs) }
            val chosen = com.localify.app.domain.home.FeaturedSession.resolve(
                pool, history = hist, count = headerSettings.slotCount, minVideos = headerSettings.minVideos, minSongs = headerSettings.minSongs
            )
            // Data lengkap hanya untuk lagu yang terpilih (kolam hanya membawa id, sampul, dan folder).
            val songsById = viewModel.tracksOf(chosen.filterIsInstance<com.localify.app.domain.home.FeaturedCandidate.Song>().map { it.id }).associateBy { it.id }
            chosen.mapNotNull { c ->
                when (c) {
                    is com.localify.app.domain.home.FeaturedCandidate.Song -> songsById[c.id]?.let { FeaturedSlide.SongSlide(it) }
                    is com.localify.app.domain.home.FeaturedCandidate.Video -> videosById[c.id]?.let { FeaturedSlide.VideoSlide(it) }
                }
            }
        }
    }
    when {
        state.isLoading || rails == null -> LoadingState()
        state.error != null -> ErrorState(state.error!!)
        state.isEmpty && recentVideos.isEmpty() -> EmptyState(
            icon = Icons.Default.LibraryMusic,
            title = "Belum ada musik",
            message = "Buka Settings lalu pilih folder musik. Konten Home terisi dari database lokal setelah pemindaian."
        )
        else -> FeaturedScaffold(featured.orEmpty(), videoVm, onPlay = { s ->
            when (s) {
                is FeaturedSlide.SongSlide -> actions.play(listOf(s.track), 0)
                is FeaturedSlide.VideoSlide -> playOrInfo(listOf(s.video), s.video)
            }
        }, headerSettings, onSeen = { key -> viewModel.onFeaturedSeen(key, headerSettings) }, loading = headerSettings.enabled && featured == null) { listModifier, listState -> LazyColumn(listModifier, listState) {
            trackCarousel("Recently Played", state.recentlyPlayed) { list, i -> actions.play(list, i) }
            trackCarousel("Rekomendasi untuk kamu", recommendations) { list, i -> actions.play(list, i) }
            trackCarousel("Recently Added", state.recentlyAdded) { list, i -> actions.play(list, i) }
            recentVideoCarousel("Video Terbaru", recentVideos, videoVm) { playOrInfo(recentVideos, it) }
            recentVideoCarousel("Video Paling Sering Diputar", mostPlayedVideos, videoVm) { playOrInfo(mostPlayedVideos, it) }
            recentVideoCarousel("Video Baru Diputar", recentlyPlayedVideos, videoVm) { playOrInfo(recentlyPlayedVideos, it) }
            trackCarousel("Most Played", state.mostPlayed) { list, i -> actions.play(list, i) }

            item { SectionHeader("Smart Playlists") }
            item {
                LazyRow(contentPadding = rowPadding, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    items(SmartPlaylist.entries, key = { it.name }) { smart ->
                        MediaCard(
                            title = smart.title,
                            subtitle = smart.description,
                            artworkPath = null,
                            onClick = { navigator.openSmartPlaylist(smart) },
                            modifier = Modifier.width(Sizes.cardWidth),
                            placeholder = Icons.Default.AutoAwesome
                        )
                    }
                }
            }

            if (state.favoriteAlbums.isNotEmpty()) {
                item { SectionHeader("Favorite Albums") }
                item {
                    LazyRow(contentPadding = rowPadding, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                        items(state.favoriteAlbums, key = { it.id }) { album ->
                            MediaCard(
                                title = album.title,
                                subtitle = album.artist.orEmpty(),
                                artworkPath = album.artworkPath,
                                onClick = { navigator.openAlbum(album.id) },
                                modifier = Modifier.width(Sizes.cardWidth),
                                placeholder = Icons.Default.Album
                            )
                        }
                    }
                }
            }
            if (state.favoriteArtists.isNotEmpty()) {
                item { SectionHeader("Favorite Artists") }
                item {
                    LazyRow(contentPadding = rowPadding, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                        items(state.favoriteArtists, key = { it.id }) { artist ->
                            MediaCard(
                                title = artist.name,
                                subtitle = "${artist.trackCount} lagu",
                                artworkPath = artist.artworkPath,
                                onClick = { navigator.openArtist(artist.id) },
                                modifier = Modifier.width(Sizes.cardWidth),
                                circular = true,
                                placeholder = Icons.Default.Person
                            )
                        }
                    }
                }
            }
            if (state.playlists.isNotEmpty()) {
                item { SectionHeader("Your Playlists") }
                item {
                    LazyRow(contentPadding = rowPadding, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                        items(state.playlists, key = { it.id }) { playlist ->
                            MediaCard(
                                title = playlist.name,
                                subtitle = "${playlist.trackCount} lagu",
                                artworkPath = playlist.artworkPath,
                                onClick = { navigator.openPlaylist(playlist.id) },
                                modifier = Modifier.width(Sizes.cardWidth),
                                placeholder = Icons.Default.PlaylistPlay
                            )
                        }
                    }
                }
            }
            if (state.genres.isNotEmpty()) {
                item { SectionHeader("Genre") }
                item {
                    LazyRow(contentPadding = rowPadding, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        items(state.genres, key = { it.name }) { genre ->
                            AssistChip(
                                onClick = { navigator.openGenre(genre.name) },
                                label = { Text("${genre.name} · ${genre.trackCount}") }
                            )
                        }
                    }
                }
            }
            // Playlist Video: section paling bawah, tepat sesudah Genre.
            item(key = "video-playlists") { com.localify.app.feature.playlist.VideoPlaylistHomeSection(allVideos.orEmpty(), videoVm, onOpen = navigator::openVideoPlaylist) }
        }
        }
    }
    VideoDetailHost(selectedVideo, { selectedVideo = null }, videoVm)
}

private val rowPadding = PaddingValues(horizontal = Spacing.md)

private fun androidx.compose.foundation.lazy.LazyListScope.trackCarousel(
    title: String,
    tracks: List<Track>,
    onPlay: (List<Track>, Int) -> Unit
) {
    if (tracks.isEmpty()) return
    item { SectionHeader(title) }
    item {
        LazyRow(contentPadding = rowPadding, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            itemsIndexed(tracks, key = { _, t -> t.id }) { index, track ->
                MediaCard(
                    title = track.title,
                    subtitle = track.artist.orEmpty(),
                    artworkPath = track.artworkPath,
                    onClick = { onPlay(tracks, index) },
                    modifier = Modifier.width(Sizes.cardWidth)
                )
            }
        }
    }
}

/** Tiga daftar video Home yang sudah diurutkan (dihitung di luar thread UI). */
private class VideoRails(val recent: List<VideoItem>, val mostPlayed: List<VideoItem>, val recentlyPlayed: List<VideoItem>)
