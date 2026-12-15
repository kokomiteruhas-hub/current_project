package com.localify.app.feature.settings

import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.storage.StorageManager
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localify.app.core.design.Spacing
import com.localify.app.data.files.StorageAccess
import com.localify.app.domain.scanner.CanonicalKey
import com.localify.app.domain.scanner.FolderCheck
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private class FsVolume(val id: String, val label: String, val dir: File)

private class FsEntry(val dir: File, val rel: String, val hasNoMedia: Boolean, val selectable: Boolean)

private fun loadVolumes(context: Context): List<FsVolume> {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return emptyList()
    val sm = context.getSystemService(Context.STORAGE_SERVICE) as StorageManager
    return sm.storageVolumes.mapNotNull { v ->
        val dir = v.directory ?: return@mapNotNull null
        if (!dir.canRead()) return@mapNotNull null
        FsVolume(
            CanonicalKey.normalizeVolume(if (v.isPrimary) CanonicalKey.PRIMARY else v.uuid ?: "sd") ?: return@mapNotNull null,
            if (v.isPrimary) "Penyimpanan internal" else (v.getDescription(context) ?: "Kartu SD"), dir
        )
    }
}

private fun isSpecial(dir: File): Boolean = dir.name.startsWith(".") || File(dir, ".nomedia").exists()

private fun isHiddenArea(volume: FsVolume, dir: File): Boolean {
    var d: File? = dir
    while (d != null && d.absolutePath != volume.dir.absolutePath) { if (isSpecial(d)) return true; d = d.parentFile }
    return false
}

private fun isBlocked(dir: File): Boolean { val p = dir.absolutePath.lowercase().replace('\\', '/'); return p.endsWith("/android/data") || p.endsWith("/android/obb") }

private fun subDirs(dir: File): List<File> = (runCatching { dir.listFiles() }.getOrNull() ?: emptyArray()).filter { it.isDirectory && !isBlocked(it) }

private val mediaCache = java.util.concurrent.ConcurrentHashMap<String, Boolean>()
private val hiddenCache = java.util.concurrent.ConcurrentHashMap<String, Boolean>()
private const val MAX_DEPTH = 12

/** Ada berkas musik/video di [dir] atau subfoldernya (berhenti pada yang pertama). */
private fun hasMedia(dir: File, depth: Int = 0): Boolean = mediaCache.getOrPut(dir.absolutePath) {
    val items = runCatching { dir.listFiles() }.getOrNull() ?: emptyArray()
    items.any { f ->
        f.isFile && com.localify.app.data.scanner.fileExtension(f.name).let { ext ->
            val mime = android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
            com.localify.app.data.scanner.isSupportedAudio(f.name, mime) || com.localify.app.data.scanner.isSupportedVideo(f.name, mime)
        }
    } || (depth < MAX_DEPTH && items.any { it.isDirectory && !isBlocked(it) && hasMedia(it, depth + 1) })
}

/** Ada folder tersembunyi/.nomedia yang berisi musik atau video di bawah [dir] (dipakai agar folder biasa hanya muncul sebagai jalan menuju ke sana). */
private fun hasHiddenWithMedia(dir: File, depth: Int = 0): Boolean = hiddenCache.getOrPut(dir.absolutePath) {
    depth < MAX_DEPTH && subDirs(dir).any { c -> if (isSpecial(c)) hasMedia(c) else hasHiddenWithMedia(c, depth + 1) }
}

private fun relOf(volume: FsVolume, dir: File): String = CanonicalKey.normalizePath(dir.relativeTo(volume.dir).path.replace('\\', '/')) ?: ""

/** Hanya folder tersembunyi / ber-.nomedia yang memuat musik atau video; folder biasa hanya jika di bawahnya ada yang seperti itu. */
private fun listChildren(volume: FsVolume, dir: File, insideHidden: Boolean): List<FsEntry> =
    subDirs(dir)
        .mapNotNull { c ->
            val special = insideHidden || isSpecial(c)
            when {
                special -> if (hasMedia(c)) FsEntry(c, relOf(volume, c), File(c, ".nomedia").exists(), true) else null
                hasHiddenWithMedia(c) -> FsEntry(c, relOf(volume, c), false, false)
                else -> null
            }
        }
        .sortedWith(compareBy({ !it.dir.name.startsWith(".") }, { it.dir.name.lowercase() }))

/**
 * Penjelajah folder seperti MX Player: dari akar penyimpanan internal dan kartu SD, setiap folder (termasuk yang bertitik) punya kotak centang yang
 * menentukan apakah isinya muncul di perpustakaan. Perlu izin "Akses semua berkas". Folder bertitik / ber-.nomedia tidak dicentang secara bawaan.
 */
@Composable
fun FileFolderDialog(onDismiss: () -> Unit, viewModel: FileFolderViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var hasAll by remember { mutableStateOf(StorageAccess.hasAllFiles()) }
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) hasAll = StorageAccess.hasAllFiles() }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    // State dibaca DI DALAM isi dialog (lambda Dialog tidak dikomposisi ulang oleh pembacaan di luarnya): nilai centang dihitung ulang saat akar/aturan/saklar berubah.
    val rootsState = viewModel.roots.collectAsStateWithLifecycle()
    val rulesState = viewModel.rules.collectAsStateWithLifecycle()
    val hiddenState = viewModel.includeHidden.collectAsStateWithLifecycle()
    val checkOf = { vol: String, rel: String, nomedia: Boolean -> com.localify.app.domain.scanner.FileFolderChoice.check(rootsState.value, rulesState.value, hiddenState.value, vol, rel, nomedia) }

    val volumes = remember(hasAll) { if (hasAll) loadVolumes(context) else emptyList() }
    var volume by remember { mutableStateOf<FsVolume?>(null) }
    var current by remember { mutableStateOf<File?>(null) }
    val close = { viewModel.finish(); onDismiss() }

    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxWidth(0.92f).fillMaxHeight(0.78f), shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxSize()) {
                Column(Modifier.fillMaxWidth().padding(start = Spacing.lg, end = Spacing.lg, top = Spacing.lg, bottom = Spacing.sm)) {
                    Text("Pilih folder", style = MaterialTheme.typography.titleLarge)
                    Text(current?.absolutePath ?: volume?.dir?.absolutePath ?: "Penyimpanan", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (!hasAll) {
                    Column(Modifier.fillMaxWidth().weight(1f).padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                        Text("Penjelajah ini perlu izin \"Akses semua berkas\" agar bisa membaca folder tersembunyi, termasuk di kartu SD.", style = MaterialTheme.typography.bodyMedium)
                        Button(onClick = { runCatching { context.startActivity(StorageAccess.allFilesIntent(context)) } }) { Text("Beri izin") }
                    }
                } else if (volume == null) {
                    LazyColumn(Modifier.weight(1f)) {
                        items(volumes, key = { it.id }) { v ->
                            Row(Modifier.fillMaxWidth().clickable { volume = v; current = v.dir }.padding(horizontal = Spacing.lg, vertical = Spacing.md), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Folder, null)
                                Column(Modifier.padding(start = Spacing.md)) { Text(v.label); Text(v.dir.absolutePath, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                            }
                        }
                    }
                } else {
                    val vol = volume!!
                    val dir = current ?: vol.dir
                    val insideHidden = remember(dir) { isHiddenArea(vol, dir) }
                    val children by produceState<List<FsEntry>?>(null, dir) { value = null; value = withContext(Dispatchers.IO) { listChildren(vol, dir, insideHidden) } }
                    val ownRel = relOf(vol, dir)
                    val ownNoMedia = remember(dir) { File(dir, ".nomedia").exists() }
                    LazyColumn(Modifier.weight(1f)) {
                        item(key = "up") {
                            Row(Modifier.fillMaxWidth().clickable {
                                if (dir.absolutePath == vol.dir.absolutePath) { volume = null; current = null } else current = dir.parentFile
                            }.padding(horizontal = Spacing.lg, vertical = Spacing.md), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.AutoMirrored.Filled.Undo, null, tint = MaterialTheme.colorScheme.primary)
                                Text("(Folder indukan)", Modifier.padding(start = Spacing.md))
                            }
                        }
                        if (insideHidden) item(key = "self") { FolderRow("Folder ini: ${dir.name}", checkOf(vol.id, ownRel, ownNoMedia), onOpen = null) { viewModel.toggle(dir, vol.id, ownRel, ownNoMedia, it) } }
                        val list = children
                        if (list == null) item(key = "loading") { Text("Memuat…", Modifier.padding(Spacing.lg), color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        else {
                            if (list.isEmpty()) item(key = "empty") { Text("Tidak ada folder tersembunyi atau ber-.nomedia yang berisi musik atau video di sini.", Modifier.padding(Spacing.lg), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                            items(list, key = { it.dir.absolutePath }) { e ->
                                if (e.selectable) FolderRow(e.dir.name, checkOf(vol.id, e.rel, e.hasNoMedia), onOpen = { current = e.dir }) { viewModel.toggle(e.dir, vol.id, e.rel, e.hasNoMedia, it) }
                                else FolderRow(e.dir.name, null, onOpen = { current = e.dir }) {}
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.md, vertical = Spacing.sm), horizontalArrangement = Arrangement.End) { TextButton(onClick = close) { Text("OKE") } }
            }
        }
    }
}

@Composable
private fun FolderRow(name: String, state: FolderCheck?, onOpen: (() -> Unit)?, onToggle: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
        if (state != null) TriStateCheckbox(
            state = when (state) { FolderCheck.CHECKED -> ToggleableState.On; FolderCheck.UNCHECKED -> ToggleableState.Off; FolderCheck.PARTIAL -> ToggleableState.Indeterminate },
            onClick = { onToggle(state != FolderCheck.CHECKED) }
        ) else Spacer(Modifier.width(Spacing.md))
        Row(Modifier.weight(1f).clickable(enabled = onOpen != null) { onOpen?.invoke() }.padding(vertical = Spacing.md), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Folder, null)
            Text(name, Modifier.padding(start = Spacing.sm), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
