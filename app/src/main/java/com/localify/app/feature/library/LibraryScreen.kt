package com.localify.app.feature.library

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material.icons.filled.ViewQuilt
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localify.app.core.design.Sizes
import com.localify.app.core.design.Spacing
import com.localify.app.core.design.components.EmptyState
import com.localify.app.core.design.components.LoadingState
import com.localify.app.core.design.components.MediaCard
import com.localify.app.core.design.components.MediaListRow
import com.localify.app.domain.library.FilterSelection
import com.localify.app.domain.library.FolderStats
import com.localify.app.domain.library.LibraryFilters
import com.localify.app.domain.library.LibraryTabId
import com.localify.app.domain.library.MediaEntry
import com.localify.app.domain.library.MediaKind
import com.localify.app.domain.library.SortField
import com.localify.app.domain.library.SortSpec
import com.localify.app.domain.library.sortedBy
import com.localify.app.domain.library.sortedByField
import com.localify.app.domain.video.TreeVideo
import com.localify.app.domain.video.VideoTree
import com.localify.app.feature.common.CreatePlaylistDialog
import com.localify.app.feature.common.TrackActionsViewModel
import com.localify.app.feature.common.TrackListItem
import com.localify.app.feature.video.inMusicFolders
import com.localify.app.navigation.LocalAppNavigator

/** Tab yang mendukung tampilan grid (yang lain hanya daftar). Tab Media mendukung keduanya. */
private fun LibraryTabId.supportsGrid() = this == LibraryTabId.PLAYLISTS || this == LibraryTabId.ALBUMS || this == LibraryTabId.ARTISTS || this == LibraryTabId.MEDIA

/** Satu proses hanya sekali memulihkan folder terakhir tab Folders (kembali dengan Back tidak membuka ulang folder). */
private object LocationRestore { var done = false }

/**
 * Your Library: baris tab yang bisa diurutkan ulang (urutan tersimpan), pencarian, Filter (panel gaya MX), Urutkan (per tab, tersimpan), tampilan grid/daftar,
 * dan tab Media (lagu dan video terpusat, telusur folder). Hierarki: Tab -> Folder -> Berkas; Back naik satu tingkat lalu ke tab. Tab dan folder
 * terakhir diingat dan dipulihkan.
 */
@Composable
fun LibraryScreen(
    viewModel: LibraryViewModel = hiltViewModel(),
    actions: TrackActionsViewModel = hiltViewModel()
) {
    com.localify.app.core.window.ImmersivePageEffect(com.localify.app.domain.ui.ImmersivePage.VIDEO_LIBRARY)
    val context = LocalContext.current
    LibraryPrefs.init(context)
    val order by LibraryPrefs.tabOrder.collectAsState()
    val sorts by LibraryPrefs.sorts.collectAsState()
    val locations by LibraryPrefs.locations.collectAsState()
    // Tab aktif = LibraryPrefs.lastTab (satu sumber kebenaran): shortcut atau navigasi lain yang menyetelnya otomatis tersinkron walau Library dipulihkan dari keadaan tersimpan.
    val lastTab by LibraryPrefs.lastTab.collectAsState()
    val tab = lastTab ?: LibraryTabId.PLAYLISTS
    var grid by rememberSaveable { mutableStateOf(true) }
    var query by rememberSaveable { mutableStateOf("") }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var showCreate by remember { mutableStateOf(false) }
    var showFilter by remember { mutableStateOf(false) }
    var showSort by remember { mutableStateOf(false) }
    var filters by remember { mutableStateOf<Map<LibraryTabId, FilterSelection>>(emptyMap()) }

    val spec = sorts[tab] ?: SortSpec.parse(null, tab)
    val selection = filters[tab].orEmpty()
    fun setSelection(s: FilterSelection) { filters = filters + (tab to s) }
    val toggleFilter = { g: String, o: String -> setSelection(LibraryFilters.toggle(selection, g, o)) }
    val resetFilter = { setSelection(emptyMap()) }

    val songs by viewModel.songs.collectAsStateWithLifecycle()
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val albums by viewModel.albums.collectAsStateWithLifecycle()
    val artists by viewModel.artists.collectAsStateWithLifecycle()
    val folders by viewModel.folders.collectAsStateWithLifecycle()
    val favoriteIds by actions.favoriteIds.collectAsStateWithLifecycle()
    val navigator = LocalAppNavigator.current
    // Video di folder musik ikut dihitung di jumlah entri folder (hanya nama file; tetap diputar sebagai video).
    val videoVm: com.localify.app.feature.video.VideoLibraryViewModel = hiltViewModel()
    val allVideos by videoVm.videos.collectAsStateWithLifecycle()
    val featuredVm: com.localify.app.feature.common.FeaturedFolderViewModel = hiltViewModel()
    val featuredBlocked by featuredVm.blocked.collectAsStateWithLifecycle()
    val musicVideosPerFolderL = remember(allVideos) { lazy { allVideos.orEmpty().inMusicFolders().groupingBy { it.folderId }.eachCount() } }

    // Pemulihan: folder terakhir tab Folders dibuka sekali per proses (bila masih ada); selebihnya posisi tab Folders direset karena pengguna sudah di tingkat tab.
    LaunchedEffect(tab, folders) {
        if (tab != LibraryTabId.FOLDERS) return@LaunchedEffect
        val list = folders ?: return@LaunchedEffect
        val loc = LibraryPrefs.locationOf(LibraryTabId.FOLDERS)
        if (!LocationRestore.done) {
            LocationRestore.done = true
            val id = loc.volume?.toLongOrNull()
            if (id != null && list.any { it.id == id }) navigator.openFolder(id) else LibraryPrefs.setLocation(LibraryTabId.FOLDERS, FolderLoc.ROOT)
        } else LibraryPrefs.setLocation(LibraryTabId.FOLDERS, FolderLoc.ROOT)
    }

    // ---- Data per tab: dihitung HANYA di dalam cabang tab itu (tab yang tampil), dengan kunci remember yang sempit (filter/urutan tab itu saja). ----
    // Sebelumnya semua tab dihitung ulang tiap kunci apa pun berubah; kini tab lain tidak ikut. Peta kunci dibuat malas (sekali, saat dipakai).
    val trackByKeyL = remember(songs) { lazy { songs.orEmpty().associateBy { "s:" + it.id } } }
    val favByKeyL = remember(favorites) { lazy { favorites.orEmpty().associateBy { "s:" + it.id } } }
    val videoList = remember(allVideos) { allVideos.orEmpty().filter { !it.isMissing } }
    val videoByKeyL = remember(videoList) { lazy { videoList.associateBy { "v:" + it.id } } }
    val q = query.trim()
    fun MediaEntry.textMatches() = q.isEmpty() || title.contains(q, true) || (artist?.contains(q, true) == true) || (album?.contains(q, true) == true)
    // Statistik putar hanya dilanggan bila urutan tab aktif memakainya: tanpa itu, tiap lagu yang diputar (satu baris riwayat) tidak memicu penyusunan ulang daftar.
    val statsNeeded = (tab == LibraryTabId.SONGS || tab == LibraryTabId.FAVORITES || tab == LibraryTabId.MEDIA) &&
        (spec.field == SortField.LAST_PLAYED || spec.field == SortField.MOST_PLAYED)
    val statsFlow: kotlinx.coroutines.flow.Flow<Map<String, com.localify.app.domain.model.SongPlayStat>> =
        remember(statsNeeded) { if (statsNeeded) viewModel.playStats else kotlinx.coroutines.flow.flowOf(emptyMap()) }
    val playStats by statsFlow.collectAsStateWithLifecycle(initialValue = emptyMap())
    // Jumlah hasil tab aktif untuk tombol "Tampilkan N hasil" di panel Filter (dilaporkan dari cabang tab yang tampil).
    var resultCount by remember { mutableStateOf<Int?>(null) }

    Column(Modifier.fillMaxSize()) {
        ReorderableTabRow(order = order, selected = tab, onSelect = { LibraryPrefs.setLastTab(it) }, onReorder = { LibraryPrefs.setTabOrder(it) })
        // Bilah alat: pencarian (ikon membuka kolom), Filter (lencana jumlah aktif), Urutkan, tampilan grid/daftar, dan Tambah playlist.
        Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.md), verticalAlignment = Alignment.CenterVertically) {
            if (searchOpen || query.isNotEmpty()) {
                OutlinedTextField(
                    value = query, onValueChange = { query = it }, modifier = Modifier.weight(1f), singleLine = true,
                    label = { Text("Cari di ${tab.label}") },
                    trailingIcon = { IconButton(onClick = { query = ""; searchOpen = false }) { Icon(Icons.Default.SearchOff, contentDescription = "Tutup pencarian") } }
                )
            } else {
                // Tab Media: tanpa judul; selector Audio/Video sejajar tombol Cari (disembunyikan selama pencarian terbuka; pilihan tetap di state filter).
                if (tab == LibraryTabId.MEDIA) MediaTypeChips(selection, toggleFilter, Modifier.weight(1f))
                else Text(tab.label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).padding(start = Spacing.xs))
                IconButton(onClick = { searchOpen = true }) { Icon(Icons.Default.Search, contentDescription = "Cari") }
            }
            // Tab Video punya menu Tampilan dan Urutkan sendiri (7 kunci, naik/turun) di dalam tab.
            if (tab != LibraryTabId.VIDEOS && tab != LibraryTabId.MEDIA) { // Video dan Media punya tombolnya sendiri di dalam tab (header seperti tab Video)
                val active = LibraryFilters.activeCount(selection)
                IconButton(onClick = { showFilter = true }) {
                    BadgedBox(badge = { if (active > 0) Badge { Text("$active") } }) { Icon(Icons.Default.FilterList, contentDescription = "Filter") }
                }
                // Satu ikon "Tampilan" (mode, tata letak, urutan) seperti MX Player; menggantikan ikon urutan dan grid yang terpisah.
                IconButton(onClick = { showSort = true }) { Icon(Icons.Default.ViewQuilt, contentDescription = "Tampilan dan urutan: ${spec.field.label}, ${spec.directionLabel}") }
            }
            if (tab == LibraryTabId.PLAYLISTS) IconButton(onClick = { showCreate = true }) { Icon(Icons.Default.Add, contentDescription = "Buat playlist") }
        }
        if (tab != LibraryTabId.VIDEOS && tab != LibraryTabId.MEDIA) ActiveFilters(tab, selection, toggleFilter, resetFilter)

        AnimatedContent(targetState = tab, transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(100)) }, label = "libraryTab") { current ->
            val noResultsHint: (@Composable () -> Unit)? = if (LibraryFilters.isActive(filters[current].orEmpty()) || q.isNotEmpty()) {
                { NoResults(onReset = { query = ""; filters = filters + (current to emptyMap()) }) }
            } else null
            // Setiap cabang menghitung datanya sendiri (hanya tab yang tampil, lihat catatan di atas) dan melaporkan jumlah hasil bila tab ini yang aktif.
            val curFilter = filters[current].orEmpty()
            val curSort = sorts[current] ?: SortSpec.parse(null, current)
            when (current) {
                LibraryTabId.PLAYLISTS -> {
                    val shown = remember(playlists, query, curFilter, curSort) {
                        playlists?.filteredBy(query)?.filter { LibraryFilters.matchesCount(it.trackCount, curFilter) }
                            ?.sortedByField(curSort, { it.name }, number = { p, fl -> when (fl) { SortField.DATE_ADDED -> p.createdAt; SortField.COUNT -> p.trackCount.toLong(); else -> null } })
                    }
                    ReportCount(current == tab, shown?.size) { resultCount = it }
                    MediaCollection(
                        scrollKey = "playlists", data = shown, grid = grid, emptyIcon = Icons.Default.PlaylistAdd,
                        emptyTitle = "Belum ada playlist", emptyMessage = "Buat playlist pertamamu dengan tombol + di atas.",
                        filteredEmpty = noResultsHint, key = { it.id }, title = { it.name }, subtitle = { "${it.trackCount} lagu" },
                        artwork = { it.artworkPath }, placeholder = Icons.Default.PlaylistAdd, onClick = { navigator.openPlaylist(it.id) }
                    )
                }
                LibraryTabId.ALBUMS -> {
                    val shown = remember(albums, query, curFilter, curSort) {
                        albums?.filteredBy(query)?.filter { LibraryFilters.matchesAlbum(it.year, it.trackCount, curFilter) }
                            ?.sortedByField(curSort, { it.title }, text = { a, fl -> if (fl == SortField.ARTIST) a.artist else null },
                                number = { a, fl -> when (fl) { SortField.YEAR -> a.year?.toLong(); SortField.COUNT -> a.trackCount.toLong(); else -> null } })
                    }
                    ReportCount(current == tab, shown?.size) { resultCount = it }
                    MediaCollection(
                        scrollKey = "albums", data = shown, grid = grid, emptyIcon = Icons.Default.Album,
                        emptyTitle = "Belum ada album", emptyMessage = "Album muncul setelah folder musik dipindai (lagu dengan tag album).",
                        filteredEmpty = noResultsHint, key = { it.id }, title = { it.title }, subtitle = { it.artist.orEmpty() },
                        artwork = { it.artworkPath }, placeholder = Icons.Default.Album, onClick = { navigator.openAlbum(it.id) }
                    )
                }
                LibraryTabId.ARTISTS -> {
                    val shown = remember(artists, query, curFilter, curSort) {
                        artists?.filteredBy(query)?.filter { LibraryFilters.matchesCount(it.trackCount, curFilter) }
                            ?.sortedByField(curSort, { it.name }, number = { a, fl -> when (fl) { SortField.COUNT -> a.trackCount.toLong(); SortField.ALBUM_COUNT -> a.albumCount.toLong(); else -> null } })
                    }
                    ReportCount(current == tab, shown?.size) { resultCount = it }
                    MediaCollection(
                        scrollKey = "artists", data = shown, grid = grid, emptyIcon = Icons.Default.Person,
                        emptyTitle = "Belum ada artis", emptyMessage = "Artis muncul setelah folder musik dipindai (lagu dengan tag artis).",
                        filteredEmpty = noResultsHint, key = { it.id }, title = { it.name }, subtitle = { "${it.trackCount} lagu" },
                        artwork = { it.artworkPath }, circular = true, placeholder = Icons.Default.Person, onClick = { navigator.openArtist(it.id) }
                    )
                }
                LibraryTabId.FOLDERS -> {
                    val perFolder = musicVideosPerFolderL.value
                    val shown = remember(folders, perFolder, query, curFilter, curSort) {
                        folders?.filteredBy(query)?.filter { LibraryFilters.matchesCount(it.trackCount + (perFolder[it.id] ?: 0), curFilter) }
                            ?.sortedByField(curSort, { it.displayName }, number = { fo, fl -> if (fl == SortField.COUNT) (fo.trackCount + (perFolder[fo.id] ?: 0)).toLong() else null })
                    }
                    ReportCount(current == tab, shown?.size) { resultCount = it }
                    MediaCollection(
                        scrollKey = "folders", data = shown, grid = false, emptyIcon = Icons.Default.Folder,
                        emptyTitle = "Belum ada folder", emptyMessage = "Tambahkan folder musik di Settings.",
                        filteredEmpty = noResultsHint, key = { it.id }, title = { it.displayName },
                        subtitle = { "${it.trackCount + (perFolder[it.id] ?: 0)} lagu" },
                        artwork = { null }, placeholder = Icons.Default.Folder,
                        onClick = {
                            LibraryPrefs.setLocation(LibraryTabId.FOLDERS, FolderLoc(it.id.toString(), ""))
                            navigator.openFolder(it.id)
                        },
                        // Saklar rekomendasi per folder musik: bila dimatikan, lagu di folder ini tidak muncul di header rekomendasi Home.
                        trailing = { fo ->
                            val key = com.localify.app.domain.home.FeaturedFolderRules.musicKey(fo.id)
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("Rekomendasi", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Switch(checked = key !in featuredBlocked, onCheckedChange = { featuredVm.setAllowed(key, it) })
                            }
                        }
                    )
                }
                LibraryTabId.VIDEOS -> {
                    val loc = locations[LibraryTabId.VIDEOS] ?: FolderLoc.ROOT
                    com.localify.app.feature.video.VideoLibraryContent(
                        filter = query, startVolume = loc.volume, startPath = loc.path,
                        onLocationChange = { v, p -> LibraryPrefs.setLocation(LibraryTabId.VIDEOS, FolderLoc(v, p)) }
                    )
                }
                LibraryTabId.SONGS -> {
                    val stats = if (curSort.field.usesPlayStats()) playStats else emptyMap()
                    val entries = remember(songs, allVideos, stats, favoriteIds, query, curFilter, curSort) {
                        if (songs == null) null else buildEntries(songs.orEmpty(), allVideos.orEmpty().inMusicFolders(), stats, favoriteIds, null, q, curFilter, curSort)
                    }
                    ReportCount(current == tab, entries?.size) { resultCount = it }
                    EntryTab(
                        scrollKey = "songs",
                        entries = entries, source = MediaSource(trackByKeyL.value, videoByKeyL.value), density = com.localify.app.domain.video.VideoViewMode.DETAILS, favoriteIds = favoriteIds, actions = actions,
                        emptyIcon = Icons.Default.MusicNote, emptyTitle = "Belum ada lagu",
                        emptyMessage = "Tambahkan folder musik di Settings untuk memindai lagu.", filteredEmpty = noResultsHint
                    )
                }
                LibraryTabId.FAVORITES -> {
                    val stats = if (curSort.field.usesPlayStats()) playStats else emptyMap()
                    val entries = remember(favorites, stats, query, curFilter, curSort) {
                        if (favorites == null) null else buildEntries(favorites.orEmpty(), emptyList(), stats, emptySet(), true, q, curFilter, curSort)
                    }
                    ReportCount(current == tab, entries?.size) { resultCount = it }
                    EntryTab(
                        scrollKey = "favorites",
                        entries = entries, source = MediaSource(favByKeyL.value, emptyMap()), density = com.localify.app.domain.video.VideoViewMode.DETAILS, favoriteIds = favoriteIds, actions = actions,
                        emptyIcon = Icons.Default.Favorite, emptyTitle = "Belum ada favorit",
                        emptyMessage = "Tandai lagu dengan ikon hati untuk menyimpannya di sini.", filteredEmpty = noResultsHint
                    )
                }
                LibraryTabId.MEDIA -> {
                    val stats = if (curSort.field.usesPlayStats()) playStats else emptyMap()
                    val entries = remember(songs, allVideos, stats, favoriteIds, query, curFilter, curSort) {
                        if (songs == null || allVideos == null) null else buildEntries(songs.orEmpty(), videoList, stats, favoriteIds, null, q, curFilter, curSort)
                    }
                    ReportCount(current == tab, entries?.size) { resultCount = it }
                    MediaTab(
                        entries = entries, source = MediaSource(trackByKeyL.value, videoByKeyL.value), favoriteIds = favoriteIds, actions = actions,
                        selection = curFilter, onToggleFilter = { g, o -> filters = filters + (LibraryTabId.MEDIA to LibraryFilters.toggle(filters[LibraryTabId.MEDIA].orEmpty(), g, o)) },
                        filteredEmpty = noResultsHint, onFilter = { showFilter = true }, onView = { showSort = true }, onReset = { filters = filters + (LibraryTabId.MEDIA to emptyMap()) }
                    )
                }
            }
        }
    }

    if (showFilter) FilterSheet(tab, selection, resultCount, toggleFilter, resetFilter) { showFilter = false }
    if (showSort) {
        val mediaMode by LibraryPrefs.mediaMode.collectAsState()
        val mediaDensity by LibraryPrefs.mediaDensity.collectAsState()
        ViewSortDialog(
            tab = tab, spec = spec, onSort = { LibraryPrefs.setSort(tab, it) },
            grid = if (tab.supportsGrid() && tab != LibraryTabId.MEDIA) grid else null, onGrid = { grid = it },
            density = if (tab == LibraryTabId.MEDIA) mediaDensity else null, onDensity = { LibraryPrefs.setMediaDensity(it) },
            mode = if (tab == LibraryTabId.MEDIA) mediaMode else null, onMode = { LibraryPrefs.setMediaMode(it) },
            onDismiss = { showSort = false }
        )
    }
    if (showCreate) {
        CreatePlaylistDialog(onCreate = { viewModel.createPlaylist(it); showCreate = false }, onDismiss = { showCreate = false })
    }
}

/** Selector jenis Audio/Video tab Media (memakai filter G_TYPE yang sama; tidak menyimpan state sendiri). */
@Composable
private fun MediaTypeChips(selection: FilterSelection, onToggle: (String, String) -> Unit, modifier: Modifier = Modifier) {
    val chipIcon = Modifier.size(androidx.compose.material3.FilterChipDefaults.IconSize)
    Row(modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
        val types = selection[LibraryFilters.G_TYPE].orEmpty()
        FilterChip(selected = "audio" in types, onClick = { onToggle(LibraryFilters.G_TYPE, "audio") }, label = { Text("Audio") }, leadingIcon = { Icon(Icons.Default.MusicNote, null, chipIcon) })
        FilterChip(selected = "video" in types, onClick = { onToggle(LibraryFilters.G_TYPE, "video") }, label = { Text("Video") }, leadingIcon = { Icon(Icons.Default.Movie, null, chipIcon) })
    }
}

/** Pesan saat pencarian/filter tidak menghasilkan apa pun, dengan tombol untuk mengosongkannya. */
@Composable
private fun NoResults(onReset: () -> Unit) {
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        EmptyState(Icons.Default.SearchOff, "Tidak ada hasil", "Tidak ada yang cocok dengan pencarian atau filter ini.")
        TextButton(onClick = onReset) { Text("Reset pencarian dan filter") }
    }
}

/** Tab daftar lagu (Songs, Favorites): memuat, kosong, atau [MediaEntryList]. */
@Composable
private fun EntryTab(
    scrollKey: String,
    entries: List<MediaEntry>?, source: MediaSource, density: com.localify.app.domain.video.VideoViewMode, favoriteIds: Set<String>, actions: TrackActionsViewModel,
    emptyIcon: ImageVector, emptyTitle: String, emptyMessage: String, filteredEmpty: (@Composable () -> Unit)?
) {
    when {
        entries == null -> LoadingState()
        entries.isEmpty() -> filteredEmpty?.invoke() ?: EmptyState(emptyIcon, emptyTitle, emptyMessage)
        else -> MediaEntryList(entries, source, density, scrollKey, favoriteIds = favoriteIds, actions = actions)
    }
}

/**
 * Tab Media: lagu dan video di satu tempat. Mode "Semua" = daftar datar; mode "Folder" = telusur Tab -> Folder -> Berkas (memakai pohon folder Video yang
 * sudah ada). Jenis dibedakan dengan ikon dan keterangan; filter cepat Audio/Video di atas. Back naik satu folder dulu, lalu meninggalkan tab.
 */
@Composable
private fun MediaTab(
    entries: List<MediaEntry>?, source: MediaSource, favoriteIds: Set<String>, actions: TrackActionsViewModel,
    selection: FilterSelection, onToggleFilter: (String, String) -> Unit, filteredEmpty: (@Composable () -> Unit)?,
    onFilter: () -> Unit, onView: () -> Unit, onReset: () -> Unit
) {
    val mode by LibraryPrefs.mediaMode.collectAsState()
    val density by LibraryPrefs.mediaDensity.collectAsState()
    val locations by LibraryPrefs.locations.collectAsState()
    val loc = locations[LibraryTabId.MEDIA] ?: FolderLoc.ROOT
    val inFolders = mode == MediaMode.FOLDERS
    // Tab Media ikut mode immersive seperti Library video (saklar yang sama di Pengaturan); terdaftar hanya selagi tab Media tampil.
    com.localify.app.core.window.ImmersivePageEffect(com.localify.app.domain.ui.ImmersivePage.VIDEO_LIBRARY)
    // Aturan rekomendasi Home per folder (sama dengan tab Video/Folders) dan pintasan putar isi folder.
    val featuredVm: com.localify.app.feature.common.FeaturedFolderViewModel = hiltViewModel()
    val blocked by featuredVm.blocked.collectAsStateWithLifecycle()
    val playerVm: com.localify.app.feature.video.VideoPlayerViewModel = hiltViewModel()
    val shortcutCtx = androidx.compose.ui.platform.LocalContext.current
    val widgetItems = com.localify.app.core.shortcut.rememberWidgetItems()
    var ruleFolder by remember { mutableStateOf<MediaFolderRow?>(null) }

    // Lokasi tiap baris (volume dan jalur dibakukan seperti pohon video) -> level folder saat ini.
    val located = remember(entries, source, inFolders) {
        if (!inFolders) return@remember emptyList<Pair<MediaEntry, Pair<String, String>>>() // mode "Semua" tidak memerlukan lokasi: hemat normalisasi jalur ribuan berkas
        entries.orEmpty().map { e ->
            val (vol, rel) = when (e.kind) {
                MediaKind.AUDIO -> source.tracks[e.key]?.let { it.volumeName to it.relativePath }
                MediaKind.VIDEO -> source.videos[e.key]?.let { it.volumeName to it.relativePath }
            } ?: (null to null)
            e to VideoTree.locationOf(vol, rel)
        }
    }
    // Agregat per folder (jumlah audio/video, ukuran, folder musik) sekali per daftar, bukan pemindaian seluruh daftar untuk tiap folder.
    val folderStats = remember(located) {
        FolderStats.aggregate(located.map { (e, l) -> FolderStats.Item(l.first, l.second, e.kind == MediaKind.AUDIO, e.sizeBytes, if (e.kind == MediaKind.AUDIO) source.tracks[e.key]?.folderId else null) })
    }
    val level = remember(located, loc, inFolders) {
        if (!inFolders) null else VideoTree.level(located.map { (e, l) -> TreeVideo(e.key, l.first.takeIf { it != VideoTree.OTHER }, if (l.first == VideoTree.OTHER) null else l.second) }, loc.volume, loc.path)
    }
    // Folder yang sedang dibuka sudah kosong/hilang (berkas dihapus, izin dicabut): naik ke induk terdekat yang masih ada, akhirnya ke tingkat tab.
    LaunchedEffect(level, inFolders) {
        val lv = level ?: return@LaunchedEffect
        if (entries == null) return@LaunchedEffect // data belum dimuat (mulai dingin): daftar kosong bukan berarti folder kosong; lokasi tersimpan/dari shortcut tidak boleh direset
        if (!loc.isRoot && lv.folders.isEmpty() && lv.videoIds.isEmpty()) {
            val up = VideoTree.parent(loc.volume, loc.path)
            LibraryPrefs.setLocation(LibraryTabId.MEDIA, if (up == null || up.first == null) FolderLoc.ROOT else FolderLoc(up.first, up.second))
        }
    }
    fun up() { VideoTree.parent(loc.volume, loc.path)?.let { LibraryPrefs.setLocation(LibraryTabId.MEDIA, if (it.first == null) FolderLoc.ROOT else FolderLoc(it.first, it.second)) } }
    BackHandler(enabled = inFolders && !loc.isRoot) { up() }
    // Tombol Kembali immersive juga naik satu folder dulu (seperti tab Video).
    androidx.compose.runtime.DisposableEffect(inFolders, loc) {
        com.localify.app.navigation.LibraryBackBridge.mediaUp = if (inFolders && !loc.isRoot) ({ up(); true }) else null
        onDispose { com.localify.app.navigation.LibraryBackBridge.mediaUp = null }
    }

    Column(Modifier.fillMaxSize()) {
        // Floating Filter Bar (satu pill): mode Folder/Semua (dropdown), filter aktif + hapus, lalu Filter (lencana), Tampilan, Urutkan, dan Reset saat ada filter aktif.
        Surface(
            Modifier.fillMaxWidth().padding(horizontal = Spacing.md), shape = androidx.compose.foundation.shape.CircleShape,
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f), border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Row(Modifier.padding(start = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
                    var modeMenu by remember { mutableStateOf(false) }
                    Box {
                        TextButton(onClick = { modeMenu = true }) {
                            Icon(Icons.Default.Folder, null, Modifier.size(18.dp)); Spacer(Modifier.width(Spacing.xs))
                            Text(if (inFolders) "Folder" else "Semua"); Icon(Icons.Default.ArrowDropDown, null)
                        }
                        DropdownMenu(expanded = modeMenu, onDismissRequest = { modeMenu = false }) {
                            com.localify.app.core.window.ImmersivePopupEffect() // popup tidak memutus mode immersive
                            DropdownMenuItem(text = { Text("Folder") }, onClick = { LibraryPrefs.setMediaMode(MediaMode.FOLDERS); modeMenu = false })
                            DropdownMenuItem(text = { Text("Semua") }, onClick = { LibraryPrefs.setMediaMode(MediaMode.ALL); modeMenu = false })
                        }
                    }
                    LibraryFilters.activeLabels(LibraryTabId.MEDIA, selection).forEach { (g, o, label) ->
                        AssistChip(onClick = { onToggleFilter(g, o) }, label = { Text(label) }, trailingIcon = { Icon(Icons.Default.Close, "Lepas filter $label", Modifier.size(AssistChipDefaults.IconSize)) })
                    }
                }
                val active = LibraryFilters.activeCount(selection)
                IconButton(onClick = onFilter) { BadgedBox(badge = { if (active > 0) Badge { Text("$active") } }) { Icon(Icons.Default.FilterList, contentDescription = "Filter") } }
                IconButton(onClick = onView) { Icon(Icons.Default.GridView, contentDescription = "Tampilan") }
                IconButton(onClick = onView) { Icon(Icons.Default.Sort, contentDescription = "Urutkan") }
                if (active > 0) TextButton(onClick = onReset) { Text("Reset") } else Spacer(Modifier.width(Spacing.sm))
            }
        }
        when {
            entries == null -> LoadingState()
            entries.isEmpty() -> filteredEmpty?.invoke() ?: EmptyState(Icons.Default.Movie, "Belum ada media", "Tambahkan folder musik di Settings dan izinkan akses video untuk memindai media.")
            !inFolders -> MediaEntryList(entries, source, density, "media|all", true, favoriteIds, actions)
            else -> {
                val lv = level ?: return@Column
                val byKey = remember(entries) { entries.associateBy { it.key } }
                val here = lv.videoIds.mapNotNull { byKey[it] }
                // Urutan di dalam folder mengikuti urutan tampilan (sudah terurut): pertahankan urutan [entries].
                val hereOrdered = remember(here, entries) { val set = here.map { it.key }.toSet(); entries.filter { it.key in set } }
                val folderRows = lv.folders.map { f ->
                    val agg = folderStats[FolderStats.key(f.volume, f.path)]
                    MediaFolderRow(f.volume, f.path, f.name, agg?.audio ?: 0, agg?.video ?: 0, agg?.sizeBytes ?: 0L)
                }
                // Entri dalam sebuah folder (seluruh cabang) menurut urutan tampilan, dan kunci rekomendasi yang mengaturnya (video: per jalur; lagu: per folder musik).
                fun insideOf(fd: MediaFolderRow) = located.filter { (_, l) -> l.first == fd.volume && l.second.startsWith(fd.path) }.map { it.first }
                fun keysOf(fd: MediaFolderRow): List<String> {
                    val music = (folderStats[FolderStats.key(fd.volume, fd.path)]?.musicFolderIds.orEmpty()).map { com.localify.app.domain.home.FeaturedFolderRules.musicKey(it) }
                    return listOf(com.localify.app.domain.home.FeaturedFolderRules.videoKey(fd.volume, fd.path)) + music
                }
                fun allowedOf(fd: MediaFolderRow) = keysOf(fd).none { it in blocked }
                fun setAllowed(fd: MediaFolderRow, allowed: Boolean) = keysOf(fd).forEach { featuredVm.setAllowed(it, allowed) }
                fun refsOf(fd: MediaFolderRow): List<com.localify.app.feature.video.MixedRef> = insideOf(fd).mapNotNull { e ->
                    when (e.kind) {
                        MediaKind.AUDIO -> source.tracks[e.key]?.takeIf { !it.isMissing }?.let { com.localify.app.feature.video.MixedRef.Song(it) as com.localify.app.feature.video.MixedRef }
                        MediaKind.VIDEO -> source.videos[e.key]?.takeIf { it.playable }?.let { com.localify.app.feature.video.MixedRef.VideoRef(it) as com.localify.app.feature.video.MixedRef }
                    }
                }
                ruleFolder?.let { fd ->
                    com.localify.app.feature.common.FeaturedFolderDialog(
                        folderName = fd.name, allowed = allowedOf(fd),
                        parentBlocked = com.localify.app.domain.home.FeaturedFolderRules.blockedByParent(blocked, fd.volume, fd.path),
                        onChange = { setAllowed(fd, it) }, onDismiss = { ruleFolder = null }
                    )
                }
                MediaEntryList(
                    entries = hereOrdered, source = source, density = density, scrollKey = "media|${loc.volume}|${loc.path}", unifiedRows = true, favoriteIds = favoriteIds, actions = actions,
                    folders = folderRows,
                    // Folder yang sedang dilihat = asal sesi bila satu media dipilih (cakupan hanya isi folder itu); di akar tidak ada folder.
                    playSource = if (!loc.isRoot && loc.volume != null) com.localify.app.domain.video.VideoPlaySource.Folder(loc.volume!!, loc.path, VideoTree.breadcrumb(loc.volume, loc.path).lastOrNull()?.label ?: VideoTree.volumeLabel(loc.volume!!), recursive = false) else com.localify.app.domain.video.VideoPlaySource.None,
                    onOpenFolder = { LibraryPrefs.setLocation(LibraryTabId.MEDIA, FolderLoc(it.volume, it.path)) },
                    folderMenu = { fd ->
                        com.localify.app.feature.video.folderMenu(
                            allowed = allowedOf(fd), onToggleAllowed = { setAllowed(fd, !allowedOf(fd)) },
                            onPlayAll = { refsOf(fd).let { if (it.isNotEmpty()) playerVm.playMixed(it, 0, com.localify.app.domain.video.VideoPlaySource.Folder(fd.volume, fd.path, fd.name, recursive = true)) } },
                            onShuffle = { refsOf(fd).shuffled().let { if (it.isNotEmpty()) playerVm.playMixed(it, 0, com.localify.app.domain.video.VideoPlaySource.Folder(fd.volume, fd.path, fd.name, recursive = true)) } },
                            onInfo = { ruleFolder = fd },
                            onShortcut = { com.localify.app.core.shortcut.HomeShortcuts.toggleInWidget(shortcutCtx, com.localify.app.domain.shortcut.ShortcutTarget.MediaFolder(fd.volume, fd.path)) },
                            shortcutLabel = com.localify.app.core.shortcut.widgetMenuLabel(com.localify.app.domain.shortcut.ShortcutTarget.MediaFolder(fd.volume, fd.path) in widgetItems)
                        )
                    },
                    header = {
                        // Jejak lokasi seperti tab Video: "Media › Penyimpanan internal › ..." (induk bisa diketuk), folder aktif tebal, ikon bintang mengatur rekomendasi.
                        val crumbs = VideoTree.breadcrumb(loc.volume, loc.path).mapIndexed { i, c -> (if (i == 0) "Media" else c.label) to c }
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                            crumbs.forEachIndexed { i, (label, c) ->
                                if (i > 0) Text("›", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (i == crumbs.lastIndex) Text(label, Modifier.padding(horizontal = Spacing.sm), fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                                else TextButton(onClick = { LibraryPrefs.setLocation(LibraryTabId.MEDIA, if (c.volume == null) FolderLoc.ROOT else FolderLoc(c.volume, c.path)) }) { Text(label) }
                            }
                            if (loc.volume != null) {
                                val here = MediaFolderRow(loc.volume, loc.path, crumbs.last().first, 0, 0)
                                IconButton(onClick = { ruleFolder = here }) {
                                    Icon(
                                        Icons.Default.AutoAwesome, contentDescription = "Atur rekomendasi folder ini",
                                        tint = if (allowedOf(here)) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                    )
                                }
                            }
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun <T> MediaCollection(
    scrollKey: String,
    data: List<T>?,
    grid: Boolean,
    emptyIcon: ImageVector,
    emptyTitle: String,
    emptyMessage: String,
    key: (T) -> Any,
    title: (T) -> String,
    subtitle: (T) -> String,
    artwork: (T) -> String?,
    placeholder: ImageVector,
    onClick: (T) -> Unit,
    circular: Boolean = false,
    trailing: (@Composable (T) -> Unit)? = null,
    filteredEmpty: (@Composable () -> Unit)? = null
) {
    val endPad = if (com.localify.app.core.window.rememberImmersiveHidden()) com.localify.app.core.window.ImmersiveBackSpace else 0.dp
    when {
        data == null -> LoadingState()
        data.isEmpty() -> filteredEmpty?.invoke() ?: EmptyState(emptyIcon, emptyTitle, emptyMessage)
        grid -> LazyVerticalGrid(
            state = com.localify.app.core.design.rememberRestoredGridState(scrollKey),
            columns = GridCells.Adaptive(Sizes.cardWidth),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = Spacing.md, top = Spacing.md, end = Spacing.md, bottom = Spacing.md + endPad),
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            items(data, key = key) { item ->
                MediaCard(title = title(item), subtitle = subtitle(item), artworkPath = artwork(item), onClick = { onClick(item) }, circular = circular, placeholder = placeholder)
            }
        }
        else -> LazyColumn(Modifier.fillMaxSize(), state = com.localify.app.core.design.rememberRestoredListState(scrollKey), contentPadding = PaddingValues(bottom = endPad)) {
            items(data, key = key) { item ->
                MediaListRow(
                    title = title(item), subtitle = subtitle(item), artworkPath = artwork(item), onClick = { onClick(item) },
                    circular = circular, placeholder = placeholder, trailing = trailing?.let { t -> { t(item) } }
                )
            }
        }
    }
}

private fun SortField.usesPlayStats() = this == SortField.LAST_PLAYED || this == SortField.MOST_PLAYED

/** Melaporkan jumlah hasil tab aktif ke pemanggil (hanya bila [active]); tidak menulis bila nilainya sama. */
@Composable
private fun ReportCount(active: Boolean, count: Int?, report: (Int?) -> Unit) {
    androidx.compose.runtime.SideEffect { if (active) report(count) }
}

/**
 * Lagu (+ video) -> baris netral -> filter teks -> filter panel -> urutan. [onlyFavorite] true menandai semua lagu sebagai favorit (tab Favorites); null memakai [favoriteIds].
 * Fungsi biasa (bukan @Composable) sehingga murah dipanggil dari remember dan dapat diuji.
 */
private fun buildEntries(
    tracks: List<com.localify.app.domain.model.Track>, videos: List<com.localify.app.domain.repository.VideoItem>,
    stats: Map<String, com.localify.app.domain.model.SongPlayStat>, favoriteIds: Set<String>, onlyFavorite: Boolean?,
    q: String, selection: FilterSelection, spec: SortSpec
): List<MediaEntry> {
    val out = ArrayList<MediaEntry>(tracks.size + videos.size)
    for (t in tracks) {
        val e = t.toEntry(stats[t.id], onlyFavorite ?: (t.id in favoriteIds))
        if ((q.isEmpty() || e.title.contains(q, true) || (e.artist?.contains(q, true) == true) || (e.album?.contains(q, true) == true)) && LibraryFilters.matches(e, selection)) out += e
    }
    for (v in videos) {
        val e = v.toEntry()
        if ((q.isEmpty() || e.title.contains(q, true)) && LibraryFilters.matches(e, selection)) out += e
    }
    return out.sortedBy(spec)
}
