package com.localify.app.feature.playlist

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.zIndex
import kotlinx.coroutines.launch
import androidx.compose.ui.composed
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localify.app.core.design.Spacing
import com.localify.app.core.design.components.OverflowMenu
import com.localify.app.core.design.components.SectionHeader
import com.localify.app.core.design.components.TrackAction
import com.localify.app.domain.playlist.PlaylistCardUi
import com.localify.app.domain.playlist.PlaylistSummaries
import com.localify.app.domain.repository.VideoItem
import com.localify.app.feature.video.VideoLibraryViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Section "Playlist Video" di Home (paling bawah, sesudah Genre): carousel horizontal kartu playlist + tombol tambah. Kartu dihitung satu lintasan
 * di thread Default dari daftar video yang SUDAH dimuat Home (tanpa query baru); hanya section ini yang recompose saat satu playlist berubah.
 */
@Composable
fun VideoPlaylistHomeSection(videos: List<VideoItem>, videoVm: VideoLibraryViewModel, onOpen: (Long) -> Unit, vm: VideoPlaylistViewModel = hiltViewModel()) {
    val ctx = LocalContext.current
    val widgetItems = com.localify.app.core.shortcut.rememberWidgetItems()
    val infos by vm.playlists.collectAsStateWithLifecycle()
    val items by vm.allItems.collectAsStateWithLifecycle()
    val favorites by vm.favorites.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val cards by produceState<List<PlaylistCardUi>?>(null, infos, items, favorites, settings, videos) {
        val i = infos ?: return@produceState
        value = withContext(Dispatchers.Default) { PlaylistSummaries.build(i, items, videos, favorites, settings.coverStyle) { File(it).exists() } }
    }
    var creating by remember { mutableStateOf(false) }
    var infoOf by remember { mutableStateOf<PlaylistCardUi?>(null) }
    var editing by remember { mutableStateOf<Long?>(null) }
    var deleting by remember { mutableStateOf<PlaylistCardUi?>(null) }

    fun playCard(card: PlaylistCardUi, shuffle: Boolean) {
        val info = infos?.firstOrNull { it.id == card.id } ?: return
        val rows = PlaylistSummaries.rowsFor(info, videos, videos.associateBy { it.id }, items[card.id].orEmpty(), favorites).filter { it.available }.map { it.entry.videoId }
        vm.play(card.id, rows, null, shuffle) { Toast.makeText(ctx, "Tidak ada video yang bisa diputar di playlist ini.", Toast.LENGTH_SHORT).show() }
    }

    // Area section dilaporkan sebagai "jangan tutupi" untuk jendela mini video (PiP internal) selama tampil.
    val clearBounds = remember { androidx.compose.runtime.mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { com.localify.app.feature.video.VideoUi.keepClear.value = com.localify.app.feature.video.VideoUi.keepClear.value - "vpl-home" } }
    Column(Modifier.androidx_report { r -> com.localify.app.feature.video.VideoUi.keepClear.value = com.localify.app.feature.video.VideoUi.keepClear.value + ("vpl-home" to r) }) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        SectionHeader("Playlist Video", Modifier.weight(1f))
        IconButton(onClick = { creating = true }) { Icon(Icons.Default.Add, contentDescription = "Tambah playlist") }
    }
    // Urutan kartu diatur pengguna (tekan lama lalu geser kiri/kanan); disimpan sebagai daftar id (`vpl_card_order`), tanpa migrasi.
    // Selama drag DAFTAR TIDAK DIURUTKAN ULANG: kartu lain digeser lewat translasi dan urutan baru baru diterapkan (dan disimpan) saat jari dilepas. Mengurutkan ulang
    // LazyRow saat drag membuat LazyList memindahkan posisi scroll mengikuti key item pertama sehingga kartu yang dipegang keluar dari viewport, composable-nya dilepas,
    // dan gesture dibatalkan ("terlepas", khususnya ke kiri).
    val savedOrder by vm.cardOrder.collectAsStateWithLifecycle()
    val byId = remember(cards) { cards.orEmpty().associateBy { it.id } }
    val baseIds = remember(cards, savedOrder) { com.localify.app.domain.playlist.CardOrder.apply(cards.orEmpty().map { it.id }, savedOrder) }
    val rowState = androidx.compose.foundation.lazy.rememberLazyListState()
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val density = androidx.compose.ui.platform.LocalDensity.current
    val padPx = with(density) { Spacing.md.toPx() }
    val gapPx = with(density) { Spacing.md.toPx() }
    var pending by remember { mutableStateOf<List<Long>?>(null) }
    var draggingId by remember { mutableStateOf<Long?>(null) }
    var fromIdx by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    var dropIdx by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    var dragLeft by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    var dragSize by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    var grabX by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    var scrollStart by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    var scrolled by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    var guard by remember { mutableStateOf(false) }
    val settle = remember { androidx.compose.animation.core.Animatable(0f) }
    var settleId by remember { mutableStateOf<Long?>(null) }
    androidx.compose.runtime.LaunchedEffect(baseIds) { if (draggingId == null && (pending == null || baseIds == pending)) pending = null }
    androidx.compose.runtime.LaunchedEffect(pending) { if (pending != null) { kotlinx.coroutines.delay(1500); if (draggingId == null) pending = null } }
    val shownIds = (pending?.filter { it in byId }?.let { p -> p + baseIds.filter { it !in p } }) ?: baseIds
    fun slot() = dragSize + gapPx
    fun scrollPx() = scrollStart + scrolled // dilacak sendiri: firstVisibleItemIndex/Offset ikut berpindah mengikuti key
    fun slotLeft(idx: Int) = com.localify.app.domain.playlist.CardDrag.slotLeft(idx, dragSize, gapPx, padPx, scrollPx())

    fun step() {
        if (draggingId == null || dragSize <= 0f) return
        dropIdx = com.localify.app.domain.playlist.CardDrag.dropIndex(dragLeft, dragSize, gapPx, padPx, scrollPx(), shownIds.size)
    }
    fun cancelDrag() { draggingId = null; guard = false } // dibatalkan sistem: tidak ada urutan yang disimpan
    fun finish() {
        val id = draggingId ?: return
        val from = fromIdx; val to = dropIdx
        val res = dragLeft - slotLeft(to)
        val desired = scrollPx()
        draggingId = null
        com.localify.app.domain.playlist.CardDrag.commit(shownIds, from, to)?.let { newOrder -> pending = newOrder; vm.setCardOrder(newOrder) }
        scope.launch {
            // Urutan baru diterapkan serentak dengan reset translasi (seamless); posisi scroll dipulihkan karena LazyList menggeser scroll mengikuti key item pertama.
            if (to != from) { androidx.compose.runtime.withFrameNanos { }; val s = slot(); rowState.scrollToItem((desired / s).toInt().coerceAtLeast(0), (desired % s).toInt()) }
            settleId = id; settle.snapTo(res); settle.animateTo(0f, androidx.compose.animation.core.tween(160)); settleId = null
            kotlinx.coroutines.delay(100); guard = false
        }
    }
    LazyRow(state = rowState, modifier = Modifier.systemGestureExclusion(), contentPadding = PaddingValues(horizontal = Spacing.md), horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
        itemsIndexed(shownIds, key = { _, id -> id }) { index, cid ->
            val card = byId[cid] ?: return@itemsIndexed
            val dragging = draggingId == cid
            val settling = settleId == cid
            // Kartu lain bergeser selebar satu slot untuk memberi ruang; snap saat tidak ada drag (urutan baru sudah diterapkan serentak).
            val target = if (draggingId == null) 0f else com.localify.app.domain.playlist.CardDrag.shift(index, fromIdx, dropIdx, slot())
            val shift by androidx.compose.animation.core.animateFloatAsState(target, if (draggingId == null) androidx.compose.animation.core.snap() else androidx.compose.animation.core.tween(150), label = "cardShift")
            PlaylistCard(
                card, videoVm, onClick = { if (!guard) onOpen(card.id) },
                modifier = (if (dragging || settling) Modifier.zIndex(1f) else Modifier.animateItem(placementSpec = null)).graphicsLayer {
                    val s = if (dragging) 1.04f else 1f; scaleX = s; scaleY = s
                    translationX = when { dragging -> dragLeft - slotLeft(fromIdx); settling -> settle.value; else -> shift }
                    shadowElevation = if (dragging) 24f else 0f
                }.pointerInput(cid) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = { startPos ->
                            val me = rowState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == cid } ?: return@detectDragGesturesAfterLongPress
                            guard = true; dragSize = me.size.toFloat(); grabX = startPos.x; scrolled = 0f
                            scrollStart = rowState.firstVisibleItemIndex * (dragSize + gapPx) + rowState.firstVisibleItemScrollOffset
                            fromIdx = shownIds.indexOf(cid); dropIdx = fromIdx
                            dragLeft = me.offset.toFloat(); draggingId = cid
                            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                        },
                        onDrag = { change, amount -> change.consume(); dragLeft += amount.x; step() },
                        onDragEnd = { finish() }, onDragCancel = { cancelDrag() }
                    )
                },
                menu = buildList {
                    add(TrackAction("Putar semua") { playCard(card, false) })
                    add(TrackAction("Acak") { playCard(card, true) })
                    add(TrackAction("Info playlist") { infoOf = card })
                    if (card.kind.canRename) add(TrackAction("Edit playlist") { editing = card.id })
                    add(TrackAction(com.localify.app.core.shortcut.widgetMenuLabel(com.localify.app.domain.shortcut.ShortcutTarget.VideoPlaylist(card.id) in widgetItems)) {
                        com.localify.app.core.shortcut.HomeShortcuts.toggleInWidget(ctx, com.localify.app.domain.shortcut.ShortcutTarget.VideoPlaylist(card.id))
                    })
                }
            )
        }
    }
    // Gulir otomatis berdasarkan posisi JARI di dekat tepi; dihentikan bila slot asal kartu yang dipegang akan keluar dari viewport (composable-nya dilepas bila keluar).
    androidx.compose.runtime.LaunchedEffect(draggingId) {
        while (draggingId != null) {
            val finger = dragLeft + grabX
            val vpEnd = rowState.layoutInfo.viewportEndOffset.toFloat(); val vpStart = rowState.layoutInfo.viewportStartOffset.toFloat()
            val d = when { finger > vpEnd - 72 -> 14f; finger < vpStart + 72 -> -14f; else -> 0f }
            if (d != 0f) {
                val left = slotLeft(fromIdx)
                val ok = com.localify.app.domain.playlist.CardDrag.canAutoScroll(left, d, dragSize, vpEnd)
                if (ok) { scrolled += rowState.scrollBy(d); step() }
            }
            androidx.compose.runtime.withFrameNanos { }
        }
    }
    }
    if (creating) PlaylistNameDialog("Playlist baru", "", "Buat", { n -> vm.create(n) { id -> onOpen(id) }; creating = false }, { creating = false })
    infoOf?.let { PlaylistInfoDialog(it) { infoOf = null } }
    editing?.let { id ->
        val info = infos?.firstOrNull { it.id == id }
        if (info == null) editing = null else EditPlaylistDialog(info, vm, onDelete = { deleting = cards?.firstOrNull { it.id == id }; editing = null }, onDismiss = { editing = null })
    }
    deleting?.let { c -> ConfirmDeletePlaylistDialog(c.name, { vm.delete(c.id); deleting = null }, { deleting = null }) }
}

@Composable
private fun PlaylistCard(card: PlaylistCardUi, videoVm: VideoLibraryViewModel, onClick: () -> Unit, menu: List<TrackAction>, modifier: Modifier = Modifier) {
    Column(modifier.width(200.dp).clickable(onClick = onClick)) {
        PlaylistCover(card, videoVm, Modifier.fillMaxWidth().aspectRatio(16f / 9f).playlistSharedCover(card.id))
        Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(card.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    if (card.unavailableCount > 0) "${card.availableCount} video · ${card.unavailableCount} tidak tersedia" else "${card.availableCount} video",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1
                )
                Text(sessionInfo(card), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
            OverflowMenu(menu)
        }
    }
}

internal fun sessionInfo(card: PlaylistCardUi): String =
    if (card.sessionsStarted == 0) "Belum diputar" else "Dimulai ${card.sessionsStarted}× · Selesai ${card.sessionsCompleted}×"

/** Melaporkan batas (koordinat akar) setiap berubah; hanya bila bergeser lebih dari 2 px agar tidak membanjiri aliran saat scroll. */
private fun Modifier.androidx_report(onBounds: (androidx.compose.ui.geometry.Rect) -> Unit): Modifier = composed {
    var last by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    this.onGloballyPositioned { c ->
        val r = c.boundsInRoot()
        val l = last
        if (l == null || kotlin.math.abs(l.top - r.top) > 2f || kotlin.math.abs(l.left - r.left) > 2f || kotlin.math.abs(l.bottom - r.bottom) > 2f) { last = r; onBounds(r) }
    }
}
