package com.localify.app.feature.history

import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localify.app.core.design.Spacing
import com.localify.app.core.design.ThumbnailMemoryCache
import com.localify.app.core.design.components.ArtworkImage
import com.localify.app.core.design.rememberRestoredListState
import com.localify.app.core.util.formatDuration
import com.localify.app.domain.history.HistoryEntry
import com.localify.app.domain.history.HistoryListItem
import com.localify.app.domain.history.HistoryRules
import com.localify.app.domain.history.HistoryType
import com.localify.app.feature.video.VideoPlayerViewModel
import com.localify.app.navigation.LocalAppNavigator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val ProgressRed = Color(0xFFFF0033)

@Composable
fun HistoryScreen(vm: HistoryViewModel = hiltViewModel(), videoVm: VideoPlayerViewModel = hiltViewModel()) {
    com.localify.app.core.window.ImmersivePageEffect(com.localify.app.domain.ui.ImmersivePage.SETTINGS) // sub-halaman Pengaturan ikut saklar immersive Pengaturan
    val endPad = if (com.localify.app.core.window.rememberImmersiveHidden()) com.localify.app.core.window.ImmersiveBackSpace else androidx.compose.ui.unit.Dp.Hairline
    val navigator = LocalAppNavigator.current
    val context = LocalContext.current
    val items by vm.items.collectAsStateWithLifecycle()
    val total by vm.total.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val dayTotals by vm.dayTotals.collectAsStateWithLifecycle()
    var searching by rememberSaveable { mutableStateOf(false) }
    var confirmClear by rememberSaveable { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    val listState = rememberRestoredListState("history")

    val onPlay = rememberHistoryPlayer(vm, videoVm)

    LaunchedEffect(query) { listState.scrollToItem(0) } // pencarian baru mulai dari atas

    // Pemuatan bertahap: dekati ujung daftar = amati lebih banyak baris.
    LaunchedEffect(listState) {
        snapshotFlow { (listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) to listState.layoutInfo.totalItemsCount }
            .collect { (last, count) -> if (count > 0 && last >= count - 8) vm.loadMore() }
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { if (searching) { searching = false; vm.setQuery("") } else navigator.back() }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
            }
            if (searching) {
                val focus = remember { FocusRequester() }
                LaunchedEffect(Unit) { focus.requestFocus() }
                TextField(
                    value = query, onValueChange = vm::setQuery, singleLine = true,
                    placeholder = { Text("Cari di History") },
                    modifier = Modifier.weight(1f).focusRequester(focus),
                    colors = TextFieldDefaults.colors(focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent, focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = {})
                )
                if (query.isNotEmpty()) IconButton(onClick = { vm.setQuery("") }) { Icon(Icons.Default.Close, contentDescription = "Hapus teks") }
            } else {
                Text("History", Modifier.weight(1f).padding(start = Spacing.xs), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Medium)
                IconButton(onClick = { searching = true }) { Icon(Icons.Default.Search, contentDescription = "Cari") }
                Box {
                    IconButton(onClick = { menuOpen = true }) { Icon(Icons.Default.MoreVert, contentDescription = "Opsi") }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        com.localify.app.core.window.ImmersivePopupEffect()
                        DropdownMenuItem(text = { Text("Hapus semua History") }, enabled = total > 0, onClick = { menuOpen = false; confirmClear = true })
                    }
                }
            }
        }
        val list = items
        when {
            list == null -> Box(Modifier.fillMaxSize())
            list.isEmpty() -> Box(Modifier.fillMaxSize().padding(Spacing.lg), contentAlignment = Alignment.Center) {
                Text(
                    if (query.isNotBlank()) "Tidak ada hasil untuk \"$query\"" else "Belum ada History. Lagu dan video yang kamu putar akan muncul di sini.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            else -> LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(bottom = endPad + Spacing.md)) {
                items(list, key = { it.key() }, contentType = { it::class }) { item ->
                    when (item) {
                        is HistoryListItem.Header -> Row(
                            Modifier.fillMaxWidth().padding(start = Spacing.md, end = Spacing.md, top = Spacing.md, bottom = Spacing.sm), verticalAlignment = Alignment.Bottom
                        ) {
                            Text(item.label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            // Total putaran hari itu (seluruh riwayat); disembunyikan saat mencari karena daftar sudah difilter.
                            val t = if (query.isBlank()) dayTotals[item.day] else null
                            val summary = t?.let { HistoryRules.totalsLabel(it.video, it.music) }.orEmpty()
                            if (summary.isNotEmpty()) Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        is HistoryListItem.ShortsRow -> CardRow(item.entries, vm, onPlay)
                        is HistoryListItem.MusicRow -> CardRow(item.entries, vm, onPlay)
                        is HistoryListItem.Entry -> EntryRow(item.entry, vm, { onPlay(item.entry) }, { vm.delete(item.entry) })
                    }
                }
            }
        }
    }

    if (confirmClear) AlertDialog(
        onDismissRequest = { confirmClear = false },
        title = { Text("Hapus semua History?") },
        text = { Text("Semua riwayat putar akan dihapus. Lagu dan video tidak ikut terhapus.") },
        confirmButton = { TextButton(onClick = { confirmClear = false; vm.deleteAll() }) { Text("Hapus semua") } },
        dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Batal") } }
    )
}

private fun HistoryListItem.key(): Any = when (this) {
    is HistoryListItem.Header -> "h${day}"
    is HistoryListItem.ShortsRow -> "s${entries.first().id}"
    is HistoryListItem.MusicRow -> "m${entries.first().id}"
    is HistoryListItem.Entry -> "e${entry.id}"
}

/** Thumbnail video dari cache memori bersama (kunci sama dengan Library/Feed); dekode di IO. */
@Composable
internal fun VideoThumb(e: HistoryEntry, vm: HistoryViewModel, modifier: Modifier) {
    val cacheKey = "${e.mediaId}:${e.modified}"
    val bitmap by produceState<ImageBitmap?>(ThumbnailMemoryCache.get(cacheKey), cacheKey) {
        if (value != null || e.missing) return@produceState
        value = withContext(Dispatchers.IO) {
            vm.thumbnail(e.mediaId)?.let { BitmapFactory.decodeFile(it)?.asImageBitmap() }?.also { ThumbnailMemoryCache.put(cacheKey, it) }
        }
    }
    Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
        val b = bitmap
        if (b != null) Image(b, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        else Icon(Icons.Default.Movie, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun EntryMenu(onPlay: () -> Unit, onDelete: () -> Unit, modifier: Modifier = Modifier, tint: Color = MaterialTheme.colorScheme.onSurface, compact: Boolean = false) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        IconButton(onClick = { open = true }, modifier = Modifier.size(if (compact) 28.dp else 36.dp)) { Icon(if (compact) Icons.Default.MoreHoriz else Icons.Default.MoreVert, contentDescription = "Opsi", tint = tint, modifier = if (compact) Modifier.size(18.dp) else Modifier) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            com.localify.app.core.window.ImmersivePopupEffect()
            DropdownMenuItem(text = { Text("Putar") }, onClick = { open = false; onPlay() })
            DropdownMenuItem(text = { Text("Hapus dari History") }, onClick = { open = false; onDelete() })
        }
    }
}

private fun meta(e: HistoryEntry): String = buildList {
    add(SimpleDateFormat("HH.mm", Locale("id", "ID")).format(Date(e.playedAt)))
    if (e.type == HistoryType.VIDEO && e.playCount > 0) add("${e.playCount} x diputar")
}.joinToString(" · ")

/** Video biasa: thumbnail 16:9 kiri (durasi + bilah progres merah), teks kanan, menu di ujung. Musik: sampul persegi kiri, judul/artis kanan. */
@Composable
private fun EntryRow(e: HistoryEntry, vm: HistoryViewModel, onPlay: () -> Unit, onDelete: () -> Unit) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onPlay).padding(horizontal = Spacing.md, vertical = Spacing.sm),
        verticalAlignment = Alignment.Top
    ) {
        if (e.type == HistoryType.MUSIC) {
            Box(Modifier.width(160.dp), contentAlignment = Alignment.CenterStart) { ArtworkImage(e.artworkPath, Modifier.size(90.dp), shape = RoundedCornerShape(12.dp)) }
        } else {
            Box(Modifier.width(160.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(12.dp))) {
                VideoThumb(e, vm, Modifier.fillMaxSize())
                if (e.durationMs > 0) Text(
                    formatDuration(e.durationMs),
                    Modifier.align(Alignment.BottomEnd).padding(6.dp).background(Color.Black.copy(alpha = 0.8f), RoundedCornerShape(4.dp)).padding(horizontal = 4.dp, vertical = 1.dp),
                    color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Medium
                )
                val p = HistoryRules.progress(e.positionMs, e.durationMs)
                if (p > 0f) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp).background(Color.White.copy(alpha = 0.35f))) {
                    Box(Modifier.fillMaxWidth(p).height(3.dp).background(ProgressRed))
                }
            }
        }
        Column(Modifier.weight(1f).padding(start = Spacing.sm + Spacing.xs, end = Spacing.xs)) {
            Text(e.title.ifBlank { "(tanpa judul)" }, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            val sub = if (e.type == HistoryType.MUSIC) listOfNotNull(e.subtitle?.takeIf { it.isNotBlank() }, "Musik").joinToString(" · ") else null
            if (sub != null) Text(sub, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = muted, modifier = Modifier.padding(top = 2.dp))
            Text(meta(e), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = muted, modifier = Modifier.padding(top = 2.dp))
            if (e.missing) Text("Tidak tersedia", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
        EntryMenu(onPlay, onDelete)
    }
}

/** Baris horizontal kartu portrait kecil (Shorts atau lagu), ukuran mengikuti halaman Histori YouTube (±27% lebar layar, rasio 2:3). */
@Composable
private fun CardRow(entries: List<HistoryEntry>, vm: HistoryViewModel, onPlay: (HistoryEntry) -> Unit) {
    LazyRow(contentPadding = PaddingValues(horizontal = Spacing.md), horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = Spacing.sm)) {
        items(entries, key = { it.id }) { e -> PortraitCard(e, vm, { onPlay(e) }, { vm.delete(e) }) }
    }
}

/** Kartu portrait: gambar penuh, menu horizontal di pojok atas, judul dan keterangan kecil di dalam gradasi bawah. */
@Composable
private fun PortraitCard(e: HistoryEntry, vm: HistoryViewModel, onPlay: () -> Unit, onDelete: () -> Unit) {
    Box(Modifier.width(96.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(10.dp)).clickable(onClick = onPlay)) {
        if (e.type == HistoryType.MUSIC) ArtworkImage(e.artworkPath, Modifier.fillMaxSize(), shape = RoundedCornerShape(0.dp)) else VideoThumb(e, vm, Modifier.fillMaxSize())
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(70.dp).background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.75f)))))
        Column(Modifier.align(Alignment.BottomStart).padding(start = 6.dp, end = 6.dp, bottom = 6.dp)) {
            Text(e.title.ifBlank { "(tanpa judul)" }, maxLines = 2, overflow = TextOverflow.Ellipsis, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Medium, lineHeight = 13.sp)
            val sub = if (e.type == HistoryType.MUSIC) e.subtitle?.takeIf { it.isNotBlank() } else if (e.playCount > 0) "${e.playCount} x diputar" else null
            if (sub != null) Text(sub, maxLines = 1, overflow = TextOverflow.Ellipsis, color = Color.White.copy(alpha = 0.85f), fontSize = 9.sp, modifier = Modifier.padding(top = 1.dp))
        }
        EntryMenu(onPlay, onDelete, Modifier.align(Alignment.TopEnd), tint = Color.White, compact = true)
    }
}

/** Aksi putar ulang bersama (halaman History dan pratinjau Settings): lagu lewat pemutar musik, video/Shorts sebagai video biasa. */
@Composable
fun rememberHistoryPlayer(vm: HistoryViewModel, videoVm: VideoPlayerViewModel): (HistoryEntry) -> Unit {
    val context = LocalContext.current
    return remember(vm, videoVm) {
        { e: HistoryEntry ->
            val missing = { Toast.makeText(context, "Media tidak ditemukan", Toast.LENGTH_SHORT).show() }
            when {
                e.missing -> missing()
                e.type == HistoryType.MUSIC -> vm.playMusic(e, missing)
                // Shorts dari History diputar sebagai video biasa (layar Sedang Diputar): penampil Shorts milik Media Feed, sehingga sesi Shorts tidak dibuka dari sini.
                else -> videoVm.play(listOf(e.mediaId), e.mediaId)
            }
        }
    }
}

/**
 * Pratinjau di Settings (gaya "Histori >" YouTube): judul yang membuka halaman History + baris kartu yang bisa digeser, maksimal [PREVIEW_MAX] terbaru.
 * Lihat selebihnya hanya lewat halaman History.
 */
@Composable
fun HistoryPreview(onOpen: () -> Unit, vm: HistoryViewModel = hiltViewModel(), videoVm: VideoPlayerViewModel = hiltViewModel()) {
    val recent by vm.recent.collectAsStateWithLifecycle()
    val onPlay = rememberHistoryPlayer(vm, videoVm)
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(Modifier.fillMaxWidth().padding(bottom = Spacing.sm)) {
        Row(Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(horizontal = Spacing.md, vertical = Spacing.md), verticalAlignment = Alignment.CenterVertically) {
            Text("History", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Buka History", modifier = Modifier.padding(start = Spacing.xs))
        }
        if (recent.isEmpty()) {
            Text("Belum ada History", Modifier.padding(horizontal = Spacing.md), style = MaterialTheme.typography.bodyMedium, color = muted)
        } else LazyRow(contentPadding = PaddingValues(horizontal = Spacing.md), horizontalArrangement = Arrangement.spacedBy(Spacing.sm + Spacing.xs)) {
            items(recent, key = { it.id }) { e ->
                Column(Modifier.width(142.dp).clickable { onPlay(e) }) {
                    Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(12.dp))) {
                        if (e.type == HistoryType.MUSIC) ArtworkImage(e.artworkPath, Modifier.fillMaxSize(), shape = RoundedCornerShape(0.dp))
                        else VideoThumb(e, vm, Modifier.fillMaxSize())
                        if (e.isShorts) Text(
                            "Shorts", Modifier.align(Alignment.BottomEnd).padding(8.dp).background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(50)).padding(horizontal = 8.dp, vertical = 3.dp),
                            color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Medium
                        )
                    }
                    Row(Modifier.fillMaxWidth().padding(top = Spacing.sm), verticalAlignment = Alignment.Top) {
                        Column(Modifier.weight(1f)) {
                            Text(e.title.ifBlank { "(tanpa judul)" }, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            val sub = if (e.type == HistoryType.MUSIC) e.subtitle?.takeIf { it.isNotBlank() } ?: "Musik" else if (e.isShorts) "Shorts" else "Video"
                            Text(sub, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = muted, modifier = Modifier.padding(top = 2.dp))
                        }
                        EntryMenu({ onPlay(e) }, { vm.delete(e) })
                    }
                }
            }
        }
    }
}

const val PREVIEW_MAX = 20
