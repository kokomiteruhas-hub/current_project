package com.localify.app.feature.playlist

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localify.app.core.design.Spacing
import com.localify.app.core.design.components.OverflowMenu
import com.localify.app.core.design.components.TrackAction
import com.localify.app.core.util.formatDuration
import com.localify.app.domain.playlist.PlaylistCardUi
import com.localify.app.domain.playlist.PlaylistInfo
import com.localify.app.domain.playlist.PlaylistKind
import com.localify.app.domain.playlist.PlaylistRow
import com.localify.app.domain.playlist.PlaylistRules
import com.localify.app.domain.playlist.PlaylistSort
import com.localify.app.domain.playlist.PlaylistSummaries
import com.localify.app.feature.video.VideoLibraryViewModel
import com.localify.app.feature.video.VideoThumbnail
import com.localify.app.navigation.LocalAppNavigator
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private class DetailData(val card: PlaylistCardUi, val rows: List<PlaylistRow>)

/**
 * Halaman detail playlist video. Header cover besar (elemen bersama dengan kartu Home), info, Putar Semua/Acak/Edit; sortir per playlist (popup);
 * daftar dengan animateItem (tambah/hapus/sortir); reorder manual (tekan lama > angkat > seret > lepas) hanya untuk playlist manual dengan sortir "Urutan manual".
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VideoPlaylistDetailScreen(playlistId: Long, vm: VideoPlaylistViewModel = hiltViewModel(), videoVm: VideoLibraryViewModel = hiltViewModel()) {
    val ctx = LocalContext.current
    // Ikuti pengelola immersive yang ada (satu-satunya): halaman ini terdaftar sebagai halaman Home, jadi mengikuti saklar immersive Home dan dipulihkan saat keluar.
    com.localify.app.core.window.ImmersivePageEffect(com.localify.app.domain.ui.ImmersivePage.HOME)
    val navigator = LocalAppNavigator.current
    val infos by vm.playlists.collectAsStateWithLifecycle()
    val info = infos?.firstOrNull { it.id == playlistId }
    val manual by remember(playlistId) { vm.items(playlistId) }.collectAsStateWithLifecycle(emptyList())
    val allVideos by videoVm.videos.collectAsStateWithLifecycle()
    val favorites by vm.favorites.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val nowPlaying by vm.nowPlayingVideoId.collectAsStateWithLifecycle()
    val reduceMotion = rememberReduceMotion()

    // Playlist dihapus (mis. dari tempat lain): kembali.
    LaunchedEffect(infos, info) { if (infos != null && info == null) navigator.back() }

    val data by produceState<DetailData?>(null, info, manual, allVideos, favorites, settings.coverStyle) {
        val i = info ?: return@produceState
        val vids = allVideos ?: return@produceState
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            val byId = vids.associateBy { it.id }
            val rows = PlaylistSummaries.rowsFor(i, vids, byId, manual, favorites)
            val card = PlaylistSummaries.build(listOf(i), mapOf(i.id to manual), vids, favorites, settings.coverStyle) { File(it).exists() }.single()
            DetailData(card, rows)
        }
    }

    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    var showAdd by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var addToList by remember { mutableStateOf<List<String>?>(null) }
    var showInfo by remember { mutableStateOf(false) }

    val rows = data?.rows.orEmpty()
    val rowIds = rows.map { it.entry.videoId }
    val rowById = remember(rows) { rows.associateBy { it.entry.videoId } }
    val reorderEnabled = info != null && info.kind.isManual && info.sort == PlaylistSort.MANUAL && rows.size > 1

    // --- Reorder manual ---
    var localOrder by remember { mutableStateOf<List<String>>(emptyList()) }
    var pendingOrder by remember { mutableStateOf<List<String>?>(null) }
    var draggingId by remember { mutableStateOf<String?>(null) }
    var dragTop by remember { mutableFloatStateOf(0f) }
    var settleId by remember { mutableStateOf<String?>(null) }
    // Tekan-lama untuk menyeret tidak boleh berakhir sebagai ketukan (memutar video) saat jari dilepas.
    var clickGuard by remember { mutableStateOf(false) }
    val settle = remember { Animatable(0f) }
    // Sinkron dari DB bila tidak sedang menyeret dan tidak menunggu penyimpanan; menunggu penyimpanan dibatalkan setelah 1,5 dtk.
    LaunchedEffect(rowIds) {
        if (draggingId == null && (pendingOrder == null || rowIds == pendingOrder)) { localOrder = rowIds; pendingOrder = null }
    }
    LaunchedEffect(pendingOrder) { if (pendingOrder != null) { delay(1500); if (draggingId == null) { pendingOrder = null; localOrder = rowIds } } }
    val displayIds = if (draggingId != null || pendingOrder != null) localOrder.filter { it in rowById } + rowIds.filter { it !in localOrder } else rowIds

    fun reorderStep() {
        val id = draggingId ?: return
        val visible = listState.layoutInfo.visibleItemsInfo
        val me = visible.firstOrNull { it.key == id } ?: return
        val center = dragTop + me.size / 2f
        val target = visible.firstOrNull { it.key != id && (it.key as? String) in rowById && center >= it.offset && center <= it.offset + it.size } ?: return
        val from = localOrder.indexOf(id); val to = localOrder.indexOf(target.key as String)
        if (from >= 0 && to >= 0 && from != to) localOrder = PlaylistRules.move(localOrder, from, to)
    }
    fun residual(id: String): Float {
        val me = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == id } ?: return 0f
        return dragTop - me.offset
    }
    fun finishDrag() {
        val id = draggingId ?: return
        val res = residual(id)
        draggingId = null
        scope.launch { delay(200); clickGuard = false }
        val newOrder = localOrder
        if (newOrder != rowIds) { pendingOrder = newOrder; vm.applyOrder(playlistId, rowIds, newOrder) } else pendingOrder = null
        scope.launch { settleId = id; settle.snapTo(res); settle.animateTo(0f, tween(if (reduceMotion) 0 else 160)); settleId = null }
    }
    // Gulir otomatis saat item diangkat didekatkan ke tepi.
    LaunchedEffect(draggingId) {
        while (draggingId != null) {
            val id = draggingId ?: break
            val me = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == id }
            if (me != null) {
                val bottom = dragTop + me.size
                val vpEnd = listState.layoutInfo.viewportEndOffset
                val delta = when { bottom > vpEnd - 72 -> 16f; dragTop < listState.layoutInfo.viewportStartOffset + 72 -> -16f; else -> 0f }
                if (delta != 0f) { listState.scrollBy(delta); reorderStep() }
            }
            androidx.compose.runtime.withFrameNanos { }
        }
    }

    val collapse by remember { derivedStateOf { if (listState.firstVisibleItemIndex > 0) 1f else (listState.firstVisibleItemScrollOffset / 420f).coerceIn(0f, 1f) } }

    fun playFrom(startId: String?, shuffle: Boolean) {
        val ids = displayIds.filter { rowById[it]?.available == true }
        vm.play(playlistId, ids, startId, shuffle) { Toast.makeText(ctx, "Tidak ada video yang bisa diputar.", Toast.LENGTH_SHORT).show() }
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = navigator::back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali") }
            Text(
                info?.name.orEmpty(), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).graphicsLayer { alpha = ((collapse - 0.6f) / 0.4f).coerceIn(0f, 1f) }
            )
        }
        val d = data
        if (info == null || d == null) return@Column
        LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(bottom = 96.dp)) {
            item(key = "header") {
                DetailHeader(info, d.card, videoVm, listState, collapse, reduceMotion, onPlay = { playFrom(null, false) }, onShuffle = { playFrom(null, true) }, onEdit = { editing = true }, onInfo = { showInfo = true })
            }
            item(key = "bar") {
                SortBar(info, canAdd = info.kind.isManual, onAdd = { showAdd = true }, onSort = { vm.setSort(playlistId, it) },
                    hasMissing = d.card.unavailableCount > 0 && info.kind.isManual,
                    onClean = { vm.removeVideos(playlistId, rows.filter { !it.available }.map { it.entry.videoId }) })
            }
            if (rows.isEmpty()) item(key = "empty") {
                Text(emptyText(info.kind), Modifier.padding(Spacing.lg), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(displayIds, key = { it }) { vid ->
                val row = rowById[vid] ?: return@items
                val dragging = draggingId == vid
                val settling = settleId == vid
                val lifted by animateDpAsState(if (dragging) 12.dp else 0.dp, tween(if (reduceMotion) 0 else 140), label = "lift")
                val base = if (dragging || settling) Modifier.zIndex(1f) else Modifier.animateItem(fadeInSpec = tween(180), fadeOutSpec = tween(140), placementSpec = tween(if (reduceMotion) 0 else 220))
                Surface(
                    modifier = base.fillMaxWidth().graphicsLayer {
                        val s = if (dragging) 1.02f else 1f
                        scaleX = s; scaleY = s
                        translationY = when { dragging -> residual(vid); settling -> settle.value; else -> 0f }
                    },
                    color = if (com.localify.app.core.design.LocalWallpaperActive.current && !dragging && !settling) androidx.compose.ui.graphics.Color.Transparent else MaterialTheme.colorScheme.background, shadowElevation = lifted, shape = MaterialTheme.shapes.small
                ) {
                    VideoRowContent(
                        row, videoVm, isNow = nowPlaying == vid, favorite = vid in favorites,
                        modifier = if (reorderEnabled) Modifier.pointerInput(vid, reorderEnabled) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = {
                                    val me = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == vid } ?: return@detectDragGesturesAfterLongPress
                                    clickGuard = true
                                    localOrder = rowIds; pendingOrder = null
                                    draggingId = vid; dragTop = me.offset.toFloat()
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                },
                                onDrag = { change, amount -> change.consume(); dragTop += amount.y; reorderStep() },
                                onDragEnd = { finishDrag() }, onDragCancel = { finishDrag() }
                            )
                        } else Modifier,
                        onClick = { if (clickGuard) Unit else if (row.available) playFrom(vid, false) else Toast.makeText(ctx, "Video tidak tersedia.", Toast.LENGTH_SHORT).show() },
                        menu = buildList {
                            if (row.available) add(TrackAction("Putar dari sini") { playFrom(vid, false) })
                            if (row.video != null) add(TrackAction(if (vid in favorites) "Hapus dari Favorit" else "Tambah ke Favorit") { vm.setFavorite(vid, vid !in favorites) })
                            add(TrackAction("Simpan ke playlist") { addToList = listOf(vid) })
                            if (info.kind.isManual) add(TrackAction("Hapus dari playlist") { vm.removeVideos(playlistId, listOf(vid)) })
                        }
                    )
                }
            }
        }
        if (showAdd) AddVideosDialog(allVideos.orEmpty(), rowIds.toSet(), { ids -> vm.addVideos(playlistId, ids); showAdd = false }, { showAdd = false })
        if (editing) EditPlaylistDialog(info, vm, onDelete = { editing = false; confirmDelete = true }, onDismiss = { editing = false })
        if (confirmDelete) ConfirmDeletePlaylistDialog(info.name, { vm.delete(playlistId); confirmDelete = false }, { confirmDelete = false })
        if (showInfo) PlaylistInfoDialog(d.card) { showInfo = false }
        addToList?.let { AddToPlaylistDialog(it, vm) { addToList = null } }
    }
}

private fun emptyText(kind: PlaylistKind) = when (kind) {
    PlaylistKind.FAVORITES -> "Belum ada favorit. Pilih \"Tambah ke Favorit\" di menu video."
    PlaylistKind.CONTINUE -> "Tidak ada video yang belum selesai ditonton."
    PlaylistKind.MOST_PLAYED -> "Belum ada video yang diputar."
    PlaylistKind.RECENT -> "Belum ada video di library."
    PlaylistKind.SHORTS_FAVORITES -> "Belum ada Shorts favorit. Ketuk Favorit di layar Shorts."
    else -> "Belum ada video. Gunakan \"Tambah video\"."
}

@Composable
private fun DetailHeader(
    info: PlaylistInfo, card: PlaylistCardUi, videoVm: VideoLibraryViewModel, listState: LazyListState, collapse: Float, reduceMotion: Boolean,
    onPlay: () -> Unit, onShuffle: () -> Unit, onEdit: () -> Unit, onInfo: () -> Unit
) {
    var shown by remember { mutableStateOf(reduceMotion) }
    LaunchedEffect(Unit) { shown = true }
    Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.md)) {
        PlaylistCover(
            card, videoVm,
            Modifier.fillMaxWidth().aspectRatio(16f / 9f).playlistSharedCover(info.id).graphicsLayer {
                val c = if (listState.firstVisibleItemIndex > 0) 1f else (listState.firstVisibleItemScrollOffset / 420f).coerceIn(0f, 1f)
                translationY = listState.firstVisibleItemScrollOffset * 0.4f
                alpha = 1f - 0.7f * c
                val s = 1f - 0.06f * c; scaleX = s; scaleY = s
            }
        )
        AnimatedVisibility(
            visible = shown,
            enter = if (reduceMotion) EnterTransition.None else fadeIn(tween(300, delayMillis = 140)) + slideInVertically(tween(300, delayMillis = 140)) { it / 8 }
        ) {
            Column(Modifier.padding(top = Spacing.md).alpha(1f - 0.5f * collapse)) {
                Text(info.name, style = MaterialTheme.typography.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    buildString {
                        append("${card.availableCount} video")
                        if (card.unavailableCount > 0) append(" · ${card.unavailableCount} tidak tersedia")
                    },
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text("Sesi dimulai ${card.sessionsStarted}× · Sesi selesai ${card.sessionsCompleted}×", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(Modifier.padding(top = Spacing.sm), horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                    Button(onClick = onPlay, enabled = card.availableCount > 0) { Icon(Icons.Default.PlayArrow, null); Text("Putar Semua", Modifier.padding(start = 4.dp)) }
                    FilledTonalButton(onClick = onShuffle, enabled = card.availableCount > 0) { Icon(Icons.Default.Shuffle, null); Text("Acak", Modifier.padding(start = 4.dp)) }
                    if (info.kind.canRename) OutlinedButton(onClick = onEdit) { Text("Edit") } else TextButton(onClick = onInfo) { Text("Info") }
                }
            }
        }
    }
}

@Composable
private fun SortBar(info: PlaylistInfo, canAdd: Boolean, onAdd: () -> Unit, onSort: (PlaylistSort) -> Unit, hasMissing: Boolean, onClean: () -> Unit) {
    val options = PlaylistSort.optionsFor(info.kind)
    var open by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.sm, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (canAdd) TextButton(onClick = onAdd) { Text("Tambah video") }
        if (hasMissing) TextButton(onClick = onClean) { Text("Bersihkan yang hilang") }
        Box(Modifier.weight(1f))
        if (options.isNotEmpty()) Box {
            IconButton(onClick = { open = true }) { Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = "Urutkan: ${info.sort.label}") }
            DropdownMenu(open, { open = false }) {
                com.localify.app.core.window.ImmersivePopupEffect()
                options.forEach { o ->
                    DropdownMenuItem(
                        text = { Text(o.label) },
                        leadingIcon = { if (o == info.sort) Icon(Icons.Default.Check, null) else Box(Modifier.width(24.dp)) },
                        onClick = { open = false; onSort(o) }
                    )
                }
            }
        } else Text("Urutan otomatis", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(end = Spacing.sm))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VideoRowContent(
    row: PlaylistRow, videoVm: VideoLibraryViewModel, isNow: Boolean, favorite: Boolean, modifier: Modifier,
    onClick: () -> Unit, menu: List<TrackAction>
) {
    val v = row.video
    Row(
        modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = Spacing.md, vertical = 6.dp).alpha(if (row.available) 1f else 0.5f),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.width(124.dp).aspectRatio(16f / 9f).clip(MaterialTheme.shapes.small)) {
            if (v != null) VideoThumbnail(v, videoVm, Modifier.fillMaxSize()) else Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant))
            if (v != null && v.durationMs > 0) Text(
                formatDuration(v.durationMs), style = MaterialTheme.typography.labelSmall, color = androidx.compose.ui.graphics.Color.White,
                modifier = Modifier.align(Alignment.BottomEnd).padding(3.dp).background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.7f), MaterialTheme.shapes.extraSmall).padding(horizontal = 4.dp)
            )
        }
        Column(Modifier.weight(1f).padding(horizontal = Spacing.sm)) {
            Text(v?.title ?: "Video tidak ada di library", style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis,
                color = if (isNow) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground)
            val sub = when {
                v == null -> "Tidak tersedia"
                v.isMissing -> "Tidak tersedia"
                else -> "${v.playCount}× diputar"
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isNow) { Icon(Icons.Default.GraphicEq, null, Modifier.padding(end = 4.dp).width(16.dp), tint = MaterialTheme.colorScheme.primary); Text("Sedang diputar · ", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary) }
                Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
        OverflowMenu(menu)
    }
}
