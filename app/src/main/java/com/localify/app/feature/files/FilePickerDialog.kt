package com.localify.app.feature.files

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.storage.StorageManager
import android.provider.DocumentsContract
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import com.localify.app.core.design.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.localify.app.core.design.Spacing
import com.localify.app.domain.files.PickItem
import com.localify.app.domain.files.PickerFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Sumber jelajah pemilih: penyimpanan langsung (internal dan kartu SD, butuh izin "akses semua berkas") atau folder yang diberi akses lewat SAF.
 * [rootId] = id dokumen akar (SAF) atau path mutlak (penyimpanan langsung).
 */
private sealed interface PickRoot {
    val label: String
    val rootId: String

    data class Saf(val treeUri: Uri, override val rootId: String, override val label: String) : PickRoot
    data class Fs(val dir: File, override val label: String, val volume: String = "primary") : PickRoot { override val rootId: String get() = dir.absolutePath }
}

private data class Crumb(val id: String, val name: String)

/**
 * Pemilih berkas dalam aplikasi: hanya menampilkan berkas dengan ekstensi yang dibutuhkan ([extensions]) sehingga pencarian tidak tercampur.
 * - Dengan izin "akses semua berkas" (Android 11+): menjelajah seluruh penyimpanan internal dan kartu SD, termasuk Download.
 * - Tanpa izin itu: menjelajah folder yang sudah diberi akses (SAF tersimpan) dan folder baru bisa ditambahkan; "Pemilih sistem" tersedia
 *   sebagai jalan keluar (dengan petunjuk MIME). Izin hanya diminta lewat tombol di dalam dialog ini, tidak otomatis.
 */
@Composable
fun FilePickerDialog(
    title: String,
    extensions: List<String>,
    multiple: Boolean = false,
    mimeHints: Array<String> = arrayOf("*/*"),
    /** Folder tempat pemilih dibuka pertama kali (mis. folder media yang sedang diputar); null = bawaan atau folder terakhir bila [rememberKey] diisi. */
    startFolder: com.localify.app.domain.files.FolderRef? = null,
    /** Berkas non-media (model AI, kamus, folder lirik): ingat folder terakhir dibuka per tujuan ini; null = tidak mengingat. */
    rememberKey: String? = null,
    onResult: (List<Uri>) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var allFiles by remember { mutableStateOf(hasAllFilesAccess()) }
    // Setelah kembali dari layar izin sistem, periksa lagi dan muat ulang daftar akar.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) allFiles = hasAllFilesAccess() }
        lifecycle.addObserver(o)
        onDispose { lifecycle.removeObserver(o) }
    }
    var safVersion by remember { mutableIntStateOf(0) }
    val roots = remember(allFiles, safVersion) { (if (allFiles) loadFsRoots(context) else emptyList()) + loadSafRoots(context) }
    var rootIndex by remember { mutableIntStateOf(0) }
    val crumbs = remember { mutableStateListOf<Crumb>() }
    var items by remember { mutableStateOf<List<PickItem>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    val selected = remember { mutableStateListOf<Uri>() }
    var searched by remember { mutableStateOf<List<PickItem>?>(null) }
    // Urutan daftar (File Manager): disimpan di preferensi UI yang sama dengan folder terakhir.
    val uiPrefs = remember { context.getSharedPreferences("localify_ui", Context.MODE_PRIVATE) }
    var sort by remember { mutableStateOf(com.localify.app.domain.files.PickerSort.fromStored(uiPrefs.getString("picker_sort", null))) }
    var sortMenu by remember { mutableStateOf(false) }

    val root = roots.getOrNull(rootIndex.coerceIn(0, (roots.size - 1).coerceAtLeast(0)))
    val currentId = crumbs.lastOrNull()?.id ?: root?.rootId

    // Folder awal: folder media yang sedang diputar (startFolder) atau folder terakhir dibuka untuk tujuan ini (rememberKey, berkas non-media).
    val startRef = remember { startFolder ?: rememberKey?.let { MediaFolders.last(context, it) } }
    var startApplied by remember { mutableStateOf(startRef == null) }
    LaunchedEffect(roots) {
        if (startApplied || roots.isEmpty()) return@LaunchedEffect
        startApplied = true
        val ref = startRef ?: return@LaunchedEffect
        for ((i, r) in roots.withIndex()) {
            val cs = crumbsOf(r, ref) ?: continue
            rootIndex = i; crumbs.clear(); crumbs.addAll(cs)
            break
        }
    }

    // Daftar isi folder saat ini.
    LaunchedEffect(root, currentId) {
        if (rememberKey != null && startApplied && root != null && currentId != null) refOf(root, currentId)?.let { MediaFolders.remember(context, rememberKey, it) }
        searched = null
        if (root == null || currentId == null) { items = emptyList(); return@LaunchedEffect }
        loading = true
        items = withContext(Dispatchers.IO) { root.list(context, currentId) }
        loading = false
    }
    // Pencarian rekursif di folder saat ini (minimal 2 huruf), dibatasi agar tidak membebani.
    LaunchedEffect(query, root, currentId) {
        val q = query.trim()
        if (q.length < 2 || root == null || currentId == null) { searched = null; return@LaunchedEffect }
        loading = true
        searched = withContext(Dispatchers.IO) { searchRecursive(context, root, currentId, q, extensions) }
        loading = false
    }

    val addFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            safVersion++
            crumbs.clear()
        }
    }
    val askAllFiles = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { allFiles = hasAllFilesAccess() }
    val systemSingle = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) onResult(listOf(uri)) }
    val systemMulti = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris -> if (uris.isNotEmpty()) onResult(uris) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        com.localify.app.core.window.ImmersiveWindowEffect()
        Surface(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 32.dp), shape = MaterialTheme.shapes.extraLarge, color = com.localify.app.core.window.windowContainer(MaterialTheme.colorScheme.surfaceContainerLow), tonalElevation = 0.dp) {
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().padding(start = Spacing.md), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(title, style = MaterialTheme.typography.titleMedium)
                        Text(PickerFilter.hint(extensions), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Box {
                        IconButton(onClick = { sortMenu = true }) { Icon(Icons.Default.Sort, contentDescription = "Urutkan: ${sort.label}") }
                        DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) { com.localify.app.core.window.ImmersivePopupEffect()
                            com.localify.app.domain.files.PickerSort.entries.forEach { s ->
                                DropdownMenuItem(
                                    text = { Text(s.label) },
                                    leadingIcon = { RadioButton(selected = s == sort, onClick = null) },
                                    onClick = { sort = s; uiPrefs.edit().putString("picker_sort", s.name).apply(); sortMenu = false }
                                )
                            }
                        }
                    }
                    IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, contentDescription = "Tutup") }
                }
                // Izin akses semua berkas: opsional, hanya ditawarkan di sini (Android 11+).
                if (!allFiles && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.md, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Izinkan akses semua berkas agar bisa menjelajah seluruh penyimpanan (termasuk Download). Hanya membaca berkas yang kamu pilih.",
                            Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(onClick = { askAllFiles.launch(allFilesAccessIntent(context)) }) { Text("Izinkan") }
                    }
                }
                if (roots.isNotEmpty()) {
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = Spacing.md), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        roots.forEachIndexed { i, r ->
                            FilterChip(selected = i == rootIndex, onClick = { rootIndex = i; crumbs.clear(); query = "" }, label = { Text(r.label, maxLines = 1) })
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { if (crumbs.isNotEmpty()) { crumbs.removeAt(crumbs.lastIndex); query = "" } }, enabled = crumbs.isNotEmpty()) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Naik satu folder")
                        }
                        Text(
                            "/" + crumbs.joinToString("/") { it.name },
                            Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    OutlinedTextField(
                        value = query, onValueChange = { query = it }, singleLine = true,
                        label = { Text("Cari berkas (termasuk subfolder)", maxLines = 1) },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.md)
                    )
                }

                Box(Modifier.weight(1f).fillMaxWidth()) {
                    val shown = remember(items, searched, extensions, query, sort) {
                        searched?.sortedWith(sort.comparator()) ?: PickerFilter.filter(items, extensions, if (query.trim().length < 2) query else "", sort)
                    }
                    when {
                        roots.isEmpty() -> EmptyNote(
                            "Belum ada penyimpanan yang bisa dijelajahi. Izinkan akses semua berkas, tambahkan folder (bukan Download atau akar " +
                                "penyimpanan, Android melarangnya tanpa izin itu), atau pakai Pemilih sistem."
                        )
                        loading && shown.isEmpty() -> EmptyNote("Memuat…")
                        shown.isEmpty() -> EmptyNote(
                            if (query.isNotBlank()) "Tidak ada berkas yang cocok." else "Tidak ada berkas yang sesuai di folder ini. ${PickerFilter.hint(extensions)}."
                        )
                        else -> LazyColumn(Modifier.fillMaxSize()) {
                            items(shown, key = { it.id }) { item ->
                                val uri = root?.takeIf { !item.isDir }?.uriOf(item.id)
                                // Baris kompak (lebih banyak item per layar): ikon 20 dp, padding vertikal kecil, nama + ukuran/tanggal tetap tampil.
                                Row(
                                    Modifier.fillMaxWidth().clickable {
                                        if (item.isDir) { crumbs += Crumb(item.id, item.name); query = "" }
                                        else if (uri != null) {
                                            if (multiple) { if (uri in selected) selected.remove(uri) else selected.add(uri) }
                                            else onResult(listOf(uri))
                                        }
                                    }.padding(horizontal = Spacing.md, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (multiple && uri != null) Checkbox(checked = uri in selected, onCheckedChange = null, modifier = Modifier.size(20.dp))
                                    else Icon(if (item.isDir) Icons.Default.Folder else Icons.AutoMirrored.Filled.InsertDriveFile, contentDescription = null, modifier = Modifier.size(20.dp))
                                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                        Text(item.name, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                                        val meta = listOfNotNull(
                                            if (!item.isDir && item.size > 0) formatBytes(item.size) else null,
                                            if (item.modified > 0) java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM).format(java.util.Date(item.modified)) else null
                                        ).joinToString(" · ")
                                        if (meta.isNotEmpty()) Text(meta, maxLines = 1, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }

                Row(Modifier.fillMaxWidth().padding(Spacing.sm), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    OutlinedButton(onClick = { addFolder.launch(null) }) { Text("Folder baru", maxLines = 1) }
                    TextButton(onClick = { if (multiple) systemMulti.launch(mimeHints) else systemSingle.launch(mimeHints) }) { Text("Pemilih sistem", maxLines = 1) }
                    Box(Modifier.weight(1f))
                    if (multiple) Button(onClick = { onResult(selected.toList()) }, enabled = selected.isNotEmpty()) { Text("Pilih (${selected.size})", maxLines = 1, softWrap = false) }
                }
            }
        }
    }
}

@Composable
private fun EmptyNote(text: String) {
    Box(Modifier.fillMaxSize().padding(Spacing.lg), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun formatBytes(b: Long): String = when {
    b >= 1_048_576 -> "%.1f MB".format(b / 1_048_576.0)
    b >= 1024 -> "%.0f KB".format(b / 1024.0)
    else -> "$b B"
}

private fun hasAllFilesAccess(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && Environment.isExternalStorageManager()

private fun allFilesAccessIntent(context: Context): Intent =
    Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:" + context.packageName))

/** Penyimpanan internal dan kartu SD yang terpasang (hanya dipakai bila izin akses semua berkas ada). */
private fun loadFsRoots(context: Context): List<PickRoot> {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return emptyList()
    val sm = context.getSystemService(Context.STORAGE_SERVICE) as StorageManager
    return sm.storageVolumes.mapNotNull { v ->
        val dir = v.directory ?: return@mapNotNull null
        if (!dir.canRead()) return@mapNotNull null
        val label = if (v.isPrimary) "Penyimpanan internal" else (v.getDescription(context) ?: "Kartu SD")
        PickRoot.Fs(dir, label, MediaFolders.volumeId(v.isPrimary, v.uuid))
    }
}

/** Folder-folder yang izinnya tersimpan (dapat dibaca) dan berupa pohon dokumen. */
private fun loadSafRoots(context: Context): List<PickRoot> =
    context.contentResolver.persistedUriPermissions
        .filter { it.isReadPermission && DocumentsContract.isTreeUri(it.uri) }
        .mapNotNull { p ->
            runCatching {
                val docId = DocumentsContract.getTreeDocumentId(p.uri)
                val docUri = DocumentsContract.buildDocumentUriUsingTree(p.uri, docId)
                val name = context.contentResolver.query(docUri, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) c.getString(0) else null
                } ?: docId.substringAfterLast(':').ifEmpty { "Folder" }
                PickRoot.Saf(p.uri, docId, name)
            }.getOrNull()
        }
        .distinctBy { it.treeUri }
        .sortedBy { it.label.lowercase() }

private fun PickRoot.list(context: Context, id: String): List<PickItem> = when (this) {
    is PickRoot.Saf -> listSaf(context, treeUri, id)
    is PickRoot.Fs -> listFs(id)
}

private fun PickRoot.uriOf(id: String): Uri = when (this) {
    is PickRoot.Saf -> DocumentsContract.buildDocumentUriUsingTree(treeUri, id)
    is PickRoot.Fs -> Uri.fromFile(File(id))
}

private fun listFs(path: String): List<PickItem> {
    val files = runCatching { File(path).listFiles() }.getOrNull() ?: return emptyList()
    // Berkas dan folder tersembunyi (diawali titik, mis. .thumbnails) tidak ditampilkan.
    return files.filter { !it.name.startsWith(".") }.map { PickItem(it.absolutePath, it.name, it.isDirectory, if (it.isFile) it.length() else 0L, it.lastModified()) }
}

private val CHILD_COLUMNS = arrayOf(
    DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE,
    DocumentsContract.Document.COLUMN_SIZE, DocumentsContract.Document.COLUMN_LAST_MODIFIED
)

private fun listSaf(context: Context, tree: Uri, parentDocId: String): List<PickItem> {
    val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentDocId)
    val out = ArrayList<PickItem>()
    runCatching {
        context.contentResolver.query(children, CHILD_COLUMNS, null, null, null)?.use { c ->
            while (c.moveToNext()) {
                val isDir = c.getString(2) == DocumentsContract.Document.MIME_TYPE_DIR
                out += PickItem(c.getString(0), c.getString(1) ?: continue, isDir, if (c.isNull(3)) 0L else c.getLong(3), if (c.isNull(4)) 0L else c.getLong(4))
            }
        }
    }
    return out
}

/** Mencari berkas bernama [query] dengan ekstensi cocok di bawah [startId] (lebar dulu), dibatasi jumlah folder dan hasil. */
private fun searchRecursive(context: Context, root: PickRoot, startId: String, query: String, extensions: List<String>): List<PickItem> {
    val results = ArrayList<PickItem>()
    val queue = ArrayDeque<String>()
    queue.add(startId)
    var visited = 0
    while (queue.isNotEmpty() && visited < MAX_FOLDERS && results.size < MAX_RESULTS) {
        val dir = queue.removeFirst()
        visited++
        for (item in root.list(context, dir)) {
            if (item.isDir) queue.add(item.id)
            else if (PickerFilter.matches(item.name, extensions) && item.name.contains(query, ignoreCase = true)) results += item
        }
    }
    return PickerFilter.filter(results, extensions)
}

private const val MAX_FOLDERS = 2000
private const val MAX_RESULTS = 300

/** Potongan folder dari akar [root] menuju [ref] (untuk membuka pemilih langsung di folder itu); null bila [ref] tidak berada di akar ini. Folder yang sudah tidak ada dipangkas ke induk terdekat. */
private fun crumbsOf(root: PickRoot, ref: com.localify.app.domain.files.FolderRef): List<Crumb>? = when (root) {
    is PickRoot.Fs -> if (root.volume != ref.volume) null else {
        val all = ref.crumbsWithin("")?.map { (name, rel) -> Crumb(root.dir.absolutePath + "/" + rel, name) }.orEmpty()
        all.takeWhile { File(it.id).isDirectory }
    }
    is PickRoot.Saf -> {
        val i = root.rootId.indexOf(':')
        if (i <= 0 || root.rootId.substring(0, i).lowercase() != ref.volume) null
        else ref.crumbsWithin(root.rootId.substring(i + 1))?.map { (name, rel) -> Crumb(root.rootId.substring(0, i) + ":" + rel, name) }
    }
}

/** Lokasi folder netral untuk [currentId] di [root] (disimpan sebagai folder terakhir dibuka). */
private fun refOf(root: PickRoot, currentId: String): com.localify.app.domain.files.FolderRef? = when (root) {
    is PickRoot.Fs -> com.localify.app.domain.files.FolderRef(root.volume, currentId.removePrefix(root.dir.absolutePath).trim('/'))
    is PickRoot.Saf -> {
        val i = currentId.indexOf(':')
        if (i <= 0) null else com.localify.app.domain.files.FolderRef(currentId.substring(0, i).lowercase(), currentId.substring(i + 1).trim('/'))
    }
}
