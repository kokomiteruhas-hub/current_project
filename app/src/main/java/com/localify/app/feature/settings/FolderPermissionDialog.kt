package com.localify.app.feature.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localify.app.core.design.Spacing
import com.localify.app.domain.scanner.FolderPermission
import com.localify.app.domain.scanner.RuleScope
import com.localify.app.domain.scanner.TriState

/**
 * File Manager izin folder (Audio+Video atau Foto): hierarki dari Root Penyimpanan Internal dan Root Penyimpanan Eksternal. Tiap folder mewarisi status
 * induknya dan boleh punya pilihan sendiri (tidak terkunci oleh induk); kotak centang tiga keadaan (dicentang / kosong / sebagian). Mengetuk kotak
 * mengubah folder itu saja; menu ⋮ "Pilih semua" menyamakan folder beserta seluruh isinya. Hanya mengubah aturan izin: tidak ada berkas, playlist,
 * favorit, riwayat, atau antrean yang dihapus.
 */
@Composable
fun FolderPermissionDialog(photo: Boolean, onDismiss: () -> Unit, vm: FolderPermissionViewModel = hiltViewModel()) {
    val scopeBit = if (photo) RuleScope.IMAGE else RuleScope.ALL
    val rules by vm.rules.collectAsStateWithLifecycle()
    val dirs by vm.dirs.collectAsStateWithLifecycle()
    val loading by vm.loading.collectAsStateWithLifecycle()
    LaunchedEffect(photo) { vm.load(photo) }
    val nodes = remember(dirs) { FolderPermissionViewModel.buildNodes(dirs) }
    // Volume yang tampil: internal ("primary") selalu ada sebagai akar; volume lain = penyimpanan eksternal (kartu SD) bila ada medianya.
    val volumes = remember(nodes) { (listOf("primary") + nodes.map { it.volume }.filter { it != "primary" }).distinct() }
    var volume by remember { mutableStateOf("primary") }
    var path by remember { mutableStateOf("") } // "" = akar volume
    val current = if (volume in volumes) volume else "primary"
    val children = remember(nodes, current, path) {
        val depth = path.count { it == '/' } + 1
        nodes.filter { it.volume == current && it.path.startsWith(path) && it.path != path && it.path.count { c -> c == '/' } == depth }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        com.localify.app.core.window.ImmersiveWindowEffect()
        Surface(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 32.dp), shape = MaterialTheme.shapes.extraLarge, color = com.localify.app.core.window.windowContainer(MaterialTheme.colorScheme.surfaceContainerLow)) {
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().padding(start = Spacing.md), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(if (photo) "Folder foto" else "Izin folder Audio dan Video", style = MaterialTheme.typography.titleMedium)
                        Text(
                            if (photo) "Hanya folder yang berisi foto. Memengaruhi rekomendasi foto di Media Feed; izin audio/video tidak berubah."
                            else "Folder yang dikecualikan tidak diindeks dan tidak direkomendasikan. Tidak ada berkas atau playlist yang dihapus.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, contentDescription = "Tutup") }
                }
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = Spacing.md), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    volumes.forEachIndexed { i, v ->
                        val label = if (v == "primary") "Root Penyimpanan Internal" else if (volumes.count { it != "primary" } > 1) "Root Penyimpanan Eksternal ${i}" else "Root Penyimpanan Eksternal"
                        FilterChip(selected = v == current, onClick = { volume = v; path = "" }, label = { Text(label, maxLines = 1) })
                    }
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { path = path.trimEnd('/').substringBeforeLast('/', "").let { if (it.isEmpty()) "" else "$it/" } }, enabled = path.isNotEmpty()) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Naik satu folder")
                    }
                    Text(
                        "/" + (if (path.isEmpty()) "" else nodes.filter { it.volume == current }.let { n ->
                            // Nama tampil (huruf asli) tiap potongan path dari daftar node.
                            var acc = ""; path.trim('/').split('/').joinToString("/") { seg -> acc += "$seg/"; n.firstOrNull { it.path == acc }?.name ?: seg }
                        }),
                        Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium
                    )
                }
                // Baris folder yang sedang dibuka (akar atau folder) dengan "Pilih semua".
                FolderRow(
                    name = if (path.isEmpty()) (if (current == "primary") "Root Penyimpanan Internal" else "Root Penyimpanan Eksternal") else "Folder ini",
                    count = null, state = FolderPermission.triState(rules, current, path, scopeBit),
                    explicit = FolderPermission.hasExplicit(rules, current, path, scopeBit), openable = false,
                    onToggle = { to -> vm.setFolder(current, path, scopeBit, to) }, onSelectAll = { to -> vm.setSubtree(current, path, scopeBit, to) }, onOpen = {}
                )
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    when {
                        loading -> Note("Memuat…")
                        children.isEmpty() -> Note(if (photo && nodes.isEmpty()) "Belum ada foto yang bisa dikenali. Izinkan akses foto di Media Feed." else "Tidak ada subfolder berisi media di sini.")
                        else -> LazyColumn(Modifier.fillMaxSize()) {
                            items(children, key = { it.volume + "|" + it.path }) { n ->
                                FolderRow(
                                    name = n.name, count = n.count, state = FolderPermission.triState(rules, n.volume, n.path, scopeBit),
                                    explicit = FolderPermission.hasExplicit(rules, n.volume, n.path, scopeBit), openable = nodes.any { it.volume == n.volume && it.path.startsWith(n.path) && it.path != n.path },
                                    onToggle = { to -> vm.setFolder(n.volume, n.path, scopeBit, to) }, onSelectAll = { to -> vm.setSubtree(n.volume, n.path, scopeBit, to) }, onOpen = { path = n.path }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FolderRow(
    name: String, count: Int?, state: TriState, explicit: Boolean, openable: Boolean,
    onToggle: (Boolean) -> Unit, onSelectAll: (Boolean) -> Unit, onOpen: () -> Unit
) {
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().clickable(enabled = openable, onClick = onOpen).padding(horizontal = Spacing.sm, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        TriStateCheckbox(
            state = when (state) { TriState.CHECKED -> ToggleableState.On; TriState.UNCHECKED -> ToggleableState.Off; TriState.INDETERMINATE -> ToggleableState.Indeterminate },
            // Sebagian -> "pilih semua" mengizinkan seluruhnya; selain itu membalik status folder ini saja (anak tidak terkunci oleh induk).
            onClick = { if (state == TriState.INDETERMINATE) onSelectAll(true) else onToggle(state != TriState.CHECKED) }
        )
        Icon(Icons.Default.Folder, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
        Column(Modifier.weight(1f)) {
            Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
            val meta = listOfNotNull(count?.let { "$it media" }, if (explicit) "diatur langsung" else "mengikuti induk").joinToString(" · ")
            Text(meta, maxLines = 1, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, contentDescription = "Pilih semua") }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) { com.localify.app.core.window.ImmersivePopupEffect()
                DropdownMenuItem(text = { Text("Izinkan semua isi") }, onClick = { menu = false; onSelectAll(true) })
                DropdownMenuItem(text = { Text("Kecualikan semua isi") }, onClick = { menu = false; onSelectAll(false) })
            }
        }
    }
}

@Composable
private fun Note(text: String) {
    Box(Modifier.fillMaxSize().padding(Spacing.lg), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
