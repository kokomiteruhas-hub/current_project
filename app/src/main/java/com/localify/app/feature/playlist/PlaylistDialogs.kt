package com.localify.app.feature.playlist

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Add
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.widget.Toast
import com.localify.app.core.design.Spacing
import com.localify.app.core.util.formatDuration
import com.localify.app.domain.playlist.CoverStyle
import com.localify.app.domain.playlist.PlaylistCardUi
import com.localify.app.domain.playlist.PlaylistInfo
import com.localify.app.domain.playlist.PlaylistKind
import com.localify.app.domain.repository.VideoItem

@Composable
fun PlaylistNameDialog(title: String, initial: String, confirm: String, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(initial) }
    com.localify.app.core.window.ImmersiveAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { OutlinedTextField(name, { name = it.take(80) }, singleLine = true, label = { Text("Nama playlist") }) },
        confirmButton = { TextButton(onClick = { onConfirm(name.trim()) }, enabled = name.isNotBlank()) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )
}

@Composable
fun PlaylistInfoDialog(card: PlaylistCardUi, onDismiss: () -> Unit) {
    com.localify.app.core.window.ImmersiveAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(card.name) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(if (card.kind.isSystem) "Playlist bawaan" else "Playlist buatan Anda")
                Text("Video tersedia: ${card.availableCount}")
                if (card.unavailableCount > 0) Text("Tidak tersedia: ${card.unavailableCount} (berkas hilang atau belum terbaca; tetap di playlist dan kembali bila berkasnya muncul lagi)")
                Text("Sesi dimulai: ${card.sessionsStarted}")
                Text("Sesi selesai: ${card.sessionsCompleted}")
                Text("Sesi selesai = semua video dalam sesi ditonton sampai habis.", style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Tutup") } }
    )
}

@Composable
fun ConfirmDeletePlaylistDialog(name: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    com.localify.app.core.window.ImmersiveAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Hapus playlist?") },
        text = { Text("\"$name\" dihapus. Berkas video asli tidak dihapus.") },
        confirmButton = { TextButton(onClick = onConfirm) { Text("Hapus") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )
}

/** Edit playlist buatan: nama, cover (gaya + gambar pilihan), hapus. Gambar pilihan disalin kecil ke penyimpanan aplikasi dan tetap tersimpan saat gaya diganti. */
@Composable
fun EditPlaylistDialog(info: PlaylistInfo, vm: VideoPlaylistViewModel, onDelete: () -> Unit, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var name by rememberSaveable(info.id) { mutableStateOf(info.name) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.importCover(info.id, uri) { ok -> if (!ok) Toast.makeText(ctx, "Gambar tidak bisa dibaca.", Toast.LENGTH_SHORT).show() }
    }
    com.localify.app.core.window.ImmersiveAlertDialog(
        onDismissRequest = { if (name.isNotBlank() && name.trim() != info.name) vm.rename(info.id, name); onDismiss() },
        title = { Text("Edit playlist") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                OutlinedTextField(name, { name = it.take(80) }, singleLine = true, label = { Text("Nama playlist") })
                Text("Cover", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val current = info.coverMode
                    FilterChip(current == null, { vm.setCoverMode(info.id, null) }, { Text("Ikuti bawaan") })
                    FilterChip(current == CoverStyle.FIRST_THUMBNAIL, { vm.setCoverMode(info.id, CoverStyle.FIRST_THUMBNAIL) }, { Text("Video 1") })
                    FilterChip(current == CoverStyle.COLLAGE, { vm.setCoverMode(info.id, CoverStyle.COLLAGE) }, { Text("Kolase") })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    FilterChip(info.coverMode == CoverStyle.CUSTOM, {
                        if (info.coverPath != null && java.io.File(info.coverPath).exists()) vm.setCoverMode(info.id, CoverStyle.CUSTOM)
                        else picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }, { Text("Gambar saya") })
                    OutlinedButton(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { Text("Pilih gambar") }
                }
                TextButton(onClick = onDelete) { Text("Hapus playlist", color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = { TextButton(onClick = { if (name.isNotBlank() && name.trim() != info.name) vm.rename(info.id, name); onDismiss() }) { Text("Selesai") } }
    )
}

/** Pemilih banyak video untuk ditambahkan ke playlist: pencarian judul, centang, yang sudah ada diberi tanda dan tidak bisa dipilih. */
@Composable
fun AddVideosDialog(videos: List<VideoItem>, existing: Set<String>, onConfirm: (List<String>) -> Unit, onDismiss: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val picked: SnapshotStateList<String> = remember { mutableStateListOf() }
    val shown = remember(videos, query) {
        val q = query.trim().lowercase()
        videos.filter { !it.isMissing && (q.isEmpty() || it.title.lowercase().contains(q)) }.sortedBy { it.title.lowercase() }
    }
    com.localify.app.core.window.ImmersiveAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tambah video") },
        text = {
            Column {
                OutlinedTextField(query, { query = it }, singleLine = true, label = { Text("Cari judul") }, modifier = Modifier.fillMaxWidth())
                LazyColumn(Modifier.heightIn(max = 380.dp).padding(top = Spacing.sm)) {
                    items(shown, key = { it.id }) { v ->
                        val already = v.id in existing
                        Row(
                            Modifier.fillMaxWidth().clickable(enabled = !already) { if (v.id in picked) picked.remove(v.id) else picked.add(v.id) }.padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(already || v.id in picked, onCheckedChange = null, enabled = !already)
                            Column(Modifier.padding(start = Spacing.sm)) {
                                Text(v.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(if (already) "Sudah di playlist" else formatDuration(v.durationMs), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(picked.toList()) }, enabled = picked.isNotEmpty()) { Text("Tambah (${picked.size})") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )
}

/**
 * Bottom sheet "Simpan ke..." (referensi YouTube, gaya Localify): hanya playlist MANUAL (Tonton Nanti dan buatan pengguna; ditentukan dari [PlaylistKind.isManual],
 * bukan nama) dengan cover, nama, dan ikon bookmark di kanan. Ketuk = tambah/keluarkan langsung (tersimpan segera; tanpa duplikat). Terpilih = SEMUA [videoIds]
 * sudah di playlist itu. "Playlist baru" memakai alur pembuatan yang sama dan langsung menyimpan video ke playlist baru. Favorit TIDAK ada di sini (ikon hati).
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun AddToPlaylistDialog(videoIds: List<String>, vm: VideoPlaylistViewModel, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val videoVm: com.localify.app.feature.video.VideoLibraryViewModel = androidx.hilt.navigation.compose.hiltViewModel()
    val infos by vm.playlists.collectAsStateWithLifecycle()
    val items by vm.allItems.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val videos by videoVm.videos.collectAsStateWithLifecycle()
    var creating by remember { mutableStateOf(false) }
    val cards by androidx.compose.runtime.produceState<List<PlaylistCardUi>>(emptyList(), infos, items, videos, settings.coverStyle) {
        val i = infos?.filter { it.kind.isSaveTarget } ?: return@produceState
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            com.localify.app.domain.playlist.PlaylistSummaries.build(i, items, videos.orEmpty(), emptyMap(), settings.coverStyle) { java.io.File(it).exists() }
        }
    }
    if (creating) {
        PlaylistNameDialog("Playlist baru", "", "Buat", { n -> vm.create(n, videoIds) { Toast.makeText(ctx, "Disimpan ke \"$n\"", Toast.LENGTH_SHORT).show() }; creating = false }, { creating = false })
    }
    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true),
        scrimColor = com.localify.app.core.window.windowScrim(),
        containerColor = com.localify.app.core.window.windowContainer(androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerLow, com.localify.app.domain.ui.WindowRole.SHEET)
    ) {
        com.localify.app.core.window.ImmersiveWindowEffect()
        Column(Modifier.padding(horizontal = Spacing.md)) {
            Text("Simpan ke...", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(vertical = Spacing.sm))
            LazyColumn(Modifier.weight(1f, fill = false).heightIn(max = 420.dp)) {
                items(cards, key = { it.id }) { c ->
                    val have = items[c.id].orEmpty().mapTo(HashSet()) { it.videoId }
                    val selected = videoIds.isNotEmpty() && videoIds.all { it in have }
                    Row(
                        Modifier.fillMaxWidth().clickable {
                            if (selected) vm.removeVideos(c.id, videoIds) else vm.addVideos(c.id, videoIds)
                        }.padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PlaylistCover(c, videoVm, Modifier.width(96.dp).aspectRatio(16f / 9f))
                        Column(Modifier.weight(1f).padding(horizontal = Spacing.md)) {
                            Text(c.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(if (selected) "Tersimpan" else "${c.availableCount} video", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        androidx.compose.material3.Icon(
                            if (selected) androidx.compose.material.icons.Icons.Filled.Bookmark else androidx.compose.material.icons.Icons.Filled.BookmarkBorder,
                            contentDescription = if (selected) "Keluarkan dari ${c.name}" else "Simpan ke ${c.name}",
                            tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            androidx.compose.material3.FilledTonalButton(
                onClick = { creating = true }, modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.md)
            ) { androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Filled.Add, null); Text("Playlist baru", Modifier.padding(start = 8.dp)) }
        }
    }
}
