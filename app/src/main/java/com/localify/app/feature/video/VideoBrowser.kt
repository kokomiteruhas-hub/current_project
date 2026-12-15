package com.localify.app.feature.video

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localify.app.core.design.Spacing
import com.localify.app.core.design.components.EmptyState
import com.localify.app.core.design.components.LoadingState
import com.localify.app.domain.repository.VideoItem
import com.localify.app.domain.video.TreeFolder
import com.localify.app.domain.video.TreeVideo
import com.localify.app.domain.video.VideoFormat
import com.localify.app.domain.video.VideoSortKey
import com.localify.app.domain.video.VideoSorter
import com.localify.app.domain.video.VideoTree
import com.localify.app.domain.video.VideoViewMode
import com.localify.app.navigation.LibraryBackBridge
import java.text.DateFormat
import java.util.Date

private sealed interface Entry {
    class Fld(val folder: TreeFolder) : Entry
    class Vid(val video: VideoItem) : Entry
}

private fun Entry.key(): String = when (this) {
    is Entry.Fld -> "f:" + folder.volume + "|" + folder.path
    is Entry.Vid -> "v:" + video.id
}

private fun VideoItem.detailsLine(): String = buildList {
    if (durationMs > 0) add(formatDuration(durationMs))
    if (width > 0 && height > 0) add("${width}x$height")
    if (sizeBytes > 0) add(formatSize(sizeBytes))
    val t = if (lastModified > 0) lastModified else dateAdded
    if (t > 0) add(DateFormat.getDateInstance(DateFormat.SHORT).format(Date(t)))
    VideoFormat.label(mimeType).takeIf { it.isNotEmpty() }?.let { add(it) }
}.joinToString(" · ")

/**
 * Library > Video: pohon folder dari akar penyimpanan (Penyimpanan internal / Kartu SD, lalu subfolder) dengan jejak di
 * atas, lima mode tampilan ala File Explorer (ikon besar/sedang/kecil, daftar, rincian), dan pengurutan. Tampilan dan
 * urutan satu pengaturan untuk seluruh tab dan diingat. "Semua" atau mengetik filter menampilkan daftar datar.
 * Ketukan ikon Your Library di menu bawah, serta tombol kembali sistem, naik satu tingkat di pohon.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun VideoLibraryContent(
    filter: String,
    /** Folder terakhir yang dibuka (dipulihkan dari penyimpanan) dan pelapor perubahan lokasi; bawaan akar tanpa pelapor. */
    startVolume: String? = null,
    startPath: String = "",
    onLocationChange: (String?, String) -> Unit = { _, _ -> },
    viewModel: VideoLibraryViewModel = hiltViewModel(),
    playerViewModel: VideoPlayerViewModel = hiltViewModel()
) {
    com.localify.app.core.window.ImmersivePageEffect(com.localify.app.domain.ui.ImmersivePage.VIDEO_LIBRARY)
    val videos by viewModel.videos.collectAsStateWithLifecycle()
    val mode by viewModel.viewMode.collectAsStateWithLifecycle()
    val sortKey by viewModel.sortKey.collectAsStateWithLifecycle()
    val desc by viewModel.sortDescending.collectAsStateWithLifecycle()
    var showAll by rememberSaveable { mutableStateOf(false) }
    var volume by rememberSaveable { mutableStateOf(startVolume) }
    var path by rememberSaveable { mutableStateOf(startPath) }
    LaunchedEffect(volume, path) { onLocationChange(volume, path) }
    var selected by remember { mutableStateOf<VideoItem?>(null) }
    // Aturan rekomendasi per folder: (volume, path, nama) folder yang sedang diatur; daftar folder yang diblokir dari ViewModel bersama.
    val featuredVm: com.localify.app.feature.common.FeaturedFolderViewModel = hiltViewModel()
    val shortcutCtx = androidx.compose.ui.platform.LocalContext.current
    val widgetItems = com.localify.app.core.shortcut.rememberWidgetItems()
    val blocked by featuredVm.blocked.collectAsStateWithLifecycle()
    var ruleFolder by remember { mutableStateOf<Triple<String, String, String>?>(null) }

    val q = filter.trim()
    val flat = showAll || q.isNotEmpty()
    val available = remember(videos) { videos.orEmpty().filter { !it.isMissing } }
    val byId = remember(videos) { videos.orEmpty().associateBy { it.id } }
    val level = remember(available, volume, path) {
        VideoTree.level(available.map { TreeVideo(it.id, it.volumeName, it.relativePath) }, volume, path)
    }
    // Folder yang sedang dibuka sudah kosong (mis. videonya hilang): kembali ke akar.
    LaunchedEffect(level, flat) {
        if (!flat && volume != null && level.folders.isEmpty() && level.videoIds.isEmpty()) {
            // Folder terakhir sudah kosong/hilang: naik ke induk terdekat (berulang sampai akar).
            val up = VideoTree.parent(volume, path)
            if (up == null) { volume = null; path = "" } else { volume = up.first; path = up.second }
        }
    }

    val entries: List<Entry>? = remember(videos, level, flat, showAll, q, sortKey, desc) {
        val all = videos ?: return@remember null
        if (flat) {
            val pool = if (showAll) all else available
            VideoSorter.sort(pool.filter { q.isEmpty() || it.title.contains(q, ignoreCase = true) }, sortKey, desc).map { Entry.Vid(it) }
        } else {
            val folders = level.folders.let { if (sortKey == VideoSortKey.NAME && desc) it.reversed() else it }
            folders.map { Entry.Fld(it) } +
                VideoSorter.sort(level.videoIds.mapNotNull { byId[it] }, sortKey, desc).map { Entry.Vid(it) }
        }
    }

    val canUp = !flat && volume != null
    fun up() { VideoTree.parent(volume, path)?.let { volume = it.first; path = it.second } }
    BackHandler(enabled = canUp) { up() }
    DisposableEffect(canUp) {
        LibraryBackBridge.videoUp = if (canUp) ({ up(); true }) else null
        onDispose { LibraryBackBridge.videoUp = null }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            FilterChip(selected = !showAll, onClick = { showAll = false }, label = { Text("Folder") })
            FilterChip(selected = showAll, onClick = { showAll = true }, label = { Text("Semua") })
            Spacer(Modifier.weight(1f))
            ViewModeMenu(mode) { viewModel.setViewMode(it) }
            SortMenu(sortKey, desc) { k, d -> viewModel.setSort(k, d) }
        }
        if (!flat) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                val crumbs = VideoTree.breadcrumb(volume, path)
                crumbs.forEachIndexed { i, c ->
                    if (i > 0) Text("›", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (i == crumbs.lastIndex) {
                        Text(c.label, Modifier.padding(horizontal = Spacing.sm), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                    } else {
                        TextButton(onClick = { volume = c.volume; path = c.path }) { Text(c.label) }
                    }
                }
                // Saklar rekomendasi untuk folder yang sedang dibuka (berlaku juga untuk subfoldernya).
                if (volume != null) {
                    val allowedHere = com.localify.app.domain.home.FeaturedFolderRules.videoKey(volume!!, path) !in blocked
                    IconButton(onClick = { ruleFolder = Triple(volume!!, path, crumbs.last().label) }) {
                        Icon(
                            Icons.Default.AutoAwesome, contentDescription = "Atur rekomendasi folder ini",
                            tint = if (allowedHere) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                        )
                    }
                }
            }
        }
        val open = { e: Entry ->
            when (e) {
                is Entry.Fld -> { volume = e.folder.volume; path = e.folder.path }
                is Entry.Vid -> {
                    val v = e.video
                    // Ketuk memutar (antrean = video di daftar yang sedang dilihat); format tidak didukung atau hilang: rincian.
                    if (v.isMissing || !v.playable) { selected = v; viewModel.clearCheck() }
                    else {
                        // Sumber = folder yang sedang dilihat (hanya isinya); tanpa folder (daftar datar "Semua") = tanpa sumber folder.
                        val src = if (!flat && volume != null) com.localify.app.domain.video.VideoPlaySource.Folder(volume!!, path, VideoTree.breadcrumb(volume, path).lastOrNull()?.label ?: VideoTree.volumeLabel(volume!!), recursive = false)
                        else com.localify.app.domain.video.VideoPlaySource.None
                        playerViewModel.play(entries.orEmpty().filterIsInstance<Entry.Vid>().map { it.video.id }, v.id, src)
                    }
                }
            }
        }
        val endPad = if (com.localify.app.core.window.rememberImmersiveHidden()) com.localify.app.core.window.ImmersiveBackSpace else 0.dp

        // Posisi gulir diingat per lokasi: membuka folder lalu kembali mengembalikan daftar ke titik yang sama.
        val scrollKey = "video|" + (if (flat) "flat" else volume.orEmpty()) + "|" + path
        fun idsUnder(f: TreeFolder): List<String> = available.filter { vd -> vd.playable && VideoTree.locationOf(vd.volumeName, vd.relativePath).let { it.first == f.volume && it.second.startsWith(f.path) } }.sortedBy { it.title.lowercase() }.map { it.id }
        // Menu ⋮ per baris/ubin: video (Putar, Detail, Bagikan, Ganti nama, Hapus ke Sampah) atau folder (putar/acak isi, rekomendasi Home).
        @androidx.compose.runtime.Composable
        fun menuFor(e: Entry): List<com.localify.app.core.design.components.TrackAction> = when (e) {
            is Entry.Vid -> rememberVideoMenu(e.video, viewModel, onPlay = { open(e) }, onDetail = { selected = e.video; viewModel.clearCheck() })
            is Entry.Fld -> {
                val f = e.folder
                val key = com.localify.app.domain.home.FeaturedFolderRules.videoKey(f.volume, f.path)
                folderMenu(
                    allowed = key !in blocked,
                    onToggleAllowed = { featuredVm.setAllowed(key, key in blocked) },
                    // Isi folder dicari saat aksi dipilih (bukan tiap baris disusun ulang).
                    onPlayAll = { val under = idsUnder(f); under.firstOrNull()?.let { first -> playerViewModel.play(under, first, com.localify.app.domain.video.VideoPlaySource.Folder(f.volume, f.path, f.name, recursive = true)) } },
                    onShuffle = { val ids = idsUnder(f).shuffled(); ids.firstOrNull()?.let { playerViewModel.play(ids, it, com.localify.app.domain.video.VideoPlaySource.Folder(f.volume, f.path, f.name, recursive = true)) } },
                    onInfo = { ruleFolder = Triple(f.volume, f.path, f.name) },
                    onShortcut = { com.localify.app.core.shortcut.HomeShortcuts.toggleInWidget(shortcutCtx, com.localify.app.domain.shortcut.ShortcutTarget.MediaFolder(f.volume, f.path)) },
                    shortcutLabel = com.localify.app.core.shortcut.widgetMenuLabel(com.localify.app.domain.shortcut.ShortcutTarget.MediaFolder(f.volume, f.path) in widgetItems)
                )
            }
        }
        val info = { e: Entry ->
            if (e is Entry.Vid) { selected = e.video; viewModel.clearCheck() }
            else if (e is Entry.Fld) ruleFolder = Triple(e.folder.volume, e.folder.path, e.folder.name) // tekan lama folder: atur rekomendasi
        }
        when {
            entries == null -> LoadingState()
            entries.isEmpty() -> EmptyState(
                Icons.Default.Movie,
                if (available.isEmpty()) "Belum ada video" else "Tidak ada video di sini",
                if (available.isEmpty()) "Tambahkan folder di Pengaturan, atau nyalakan \"Temukan video otomatis\"." else "Folder atau filter ini tidak berisi video."
            )
            mode.isGrid -> LazyVerticalGrid(
                state = com.localify.app.core.design.rememberRestoredGridState(scrollKey),
                columns = GridCells.Fixed(mode.columns),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = Spacing.md, top = Spacing.md, end = Spacing.md, bottom = Spacing.md + endPad),
                horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                verticalArrangement = Arrangement.spacedBy(Spacing.md)
            ) {
                items(entries, key = { it.key() }) { e -> GridTile(e, mode, viewModel, onLongClick = { info(e) }, menu = menuFor(e)) { open(e) } }
            }
            mode == VideoViewMode.LIST -> LazyColumn(Modifier.fillMaxSize(), state = com.localify.app.core.design.rememberRestoredListState(scrollKey), contentPadding = PaddingValues(bottom = endPad)) {
                items(entries, key = { it.key() }) { e -> CompactRow(e, onLongClick = { info(e) }, menu = menuFor(e)) { open(e) } }
            }
            else -> LazyColumn(Modifier.fillMaxSize(), state = com.localify.app.core.design.rememberRestoredListState(scrollKey), contentPadding = PaddingValues(bottom = endPad)) {
                items(entries, key = { it.key() }) { e -> DetailsRow(e, viewModel, onLongClick = { info(e) }, menu = menuFor(e)) { open(e) } }
            }
        }
    }
    ruleFolder?.let { (vol, p, name) ->
        com.localify.app.feature.common.FeaturedFolderDialog(
            folderName = name,
            allowed = com.localify.app.domain.home.FeaturedFolderRules.videoKey(vol, p) !in blocked,
            parentBlocked = com.localify.app.domain.home.FeaturedFolderRules.blockedByParent(blocked, vol, p),
            onChange = { featuredVm.setAllowed(com.localify.app.domain.home.FeaturedFolderRules.videoKey(vol, p), it) },
            onDismiss = { ruleFolder = null }
        )
    }
    selected?.let { v ->
        VideoInfoDialog(v.id, v.title, onDismiss = { selected = null }, viewModel = viewModel)
    }
}

@Composable
private fun ViewModeMenu(current: VideoViewMode, onSelect: (VideoViewMode) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) { Icon(Icons.Default.GridView, contentDescription = "Tampilan") }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) { com.localify.app.core.window.ImmersivePopupEffect()
            VideoViewMode.entries.forEach { m ->
                DropdownMenuItem(
                    text = { Text(if (m == current) "✓ ${m.label}" else m.label) },
                    onClick = { expanded = false; onSelect(m) }
                )
            }
        }
    }
}

@Composable
private fun SortMenu(key: VideoSortKey, descending: Boolean, onSelect: (VideoSortKey, Boolean) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) { Icon(Icons.Default.Sort, contentDescription = "Urutkan") }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) { com.localify.app.core.window.ImmersivePopupEffect()
            VideoSortKey.entries.forEach { k ->
                DropdownMenuItem(
                    text = { Text(if (k == key) "✓ ${k.label}" else k.label) },
                    onClick = { expanded = false; onSelect(k, descending) }
                )
            }
            HorizontalDivider()
            DropdownMenuItem(text = { Text(if (!descending) "✓ Naik" else "Naik") }, onClick = { expanded = false; onSelect(key, false) })
            DropdownMenuItem(text = { Text(if (descending) "✓ Turun" else "Turun") }, onClick = { expanded = false; onSelect(key, true) })
        }
    }
}

@Composable
private fun FolderTileIcon(modifier: Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surfaceVariant) {}
        Icon(Icons.Default.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun GridTile(e: Entry, mode: VideoViewMode, viewModel: VideoLibraryViewModel, onLongClick: () -> Unit, menu: List<com.localify.app.core.design.components.TrackAction> = emptyList(), onClick: () -> Unit) {
    val small = mode == VideoViewMode.SMALL
    Column(Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        val thumbMod = Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(MaterialTheme.shapes.small)
        androidx.compose.foundation.layout.Box {
            when (e) {
                is Entry.Fld -> FolderTileIcon(thumbMod)
                is Entry.Vid -> VideoThumbnail(e.video, viewModel, thumbMod)
            }
            if (menu.isNotEmpty()) com.localify.app.core.design.components.OverflowMenu(
                menu, Modifier.align(Alignment.TopEnd).padding(2.dp).clip(androidx.compose.foundation.shape.CircleShape).background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.45f))
            )
        }
        val title = when (e) { is Entry.Fld -> e.folder.name; is Entry.Vid -> e.video.title }
        Text(title, maxLines = if (small) 1 else 2, overflow = TextOverflow.Ellipsis, style = if (small) MaterialTheme.typography.labelMedium else MaterialTheme.typography.bodyMedium)
        if (!small) {
            val sub = when (e) {
                is Entry.Fld -> "${e.folder.count} video"
                is Entry.Vid -> if (e.video.isMissing) "Tidak tersedia" else e.video.subtitle()
            }
            Text(sub, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun CompactRow(e: Entry, onLongClick: () -> Unit, menu: List<com.localify.app.core.design.components.TrackAction> = emptyList(), onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = onLongClick).padding(horizontal = Spacing.md, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md)
    ) {
        Icon(if (e is Entry.Fld) Icons.Default.Folder else Icons.Default.Movie, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        val title = when (e) { is Entry.Fld -> e.folder.name; is Entry.Vid -> e.video.title }
        Text(title, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
        if (e is Entry.Fld) Text("${e.folder.count}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (menu.isNotEmpty()) com.localify.app.core.design.components.OverflowMenu(menu)
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun DetailsRow(e: Entry, viewModel: VideoLibraryViewModel, onLongClick: () -> Unit, menu: List<com.localify.app.core.design.components.TrackAction> = emptyList(), onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = onLongClick).padding(horizontal = Spacing.md, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md)
    ) {
        val thumbMod = Modifier.size(width = 80.dp, height = 45.dp).clip(MaterialTheme.shapes.small)
        when (e) {
            is Entry.Fld -> FolderTileIcon(thumbMod)
            is Entry.Vid -> VideoThumbnail(e.video, viewModel, thumbMod)
        }
        Column(Modifier.weight(1f)) {
            when (e) {
                is Entry.Fld -> {
                    Text(e.folder.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
                    Text("Folder · ${e.folder.count} video", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                is Entry.Vid -> {
                    Text(e.video.title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        if (e.video.isMissing) "Tidak tersedia" else e.video.detailsLine(),
                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        if (menu.isNotEmpty()) com.localify.app.core.design.components.OverflowMenu(menu)
    }
}
