package com.localify.app.feature.files

import android.content.IntentSender
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.unit.dp
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import com.localify.app.core.window.ImmersiveAlertDialog
import androidx.room.withTransaction
import com.localify.app.data.files.MediaRenamer
import com.localify.app.data.files.MediaTrashManager
import com.localify.app.data.files.RenameRoute
import com.localify.app.domain.files.FileNameRules
import com.localify.app.data.files.TrashedFile
import com.localify.app.data.local.dao.SettingsDao
import com.localify.app.data.local.dao.SongDao
import com.localify.app.data.local.entity.AppSetting
import com.localify.app.domain.files.TrashRecord
import com.localify.app.domain.files.TrashRecords
import com.localify.app.data.local.dao.StoreIdRow
import com.localify.app.data.local.dao.VideoDao
import com.localify.app.domain.files.MediaFileKind
import com.localify.app.domain.files.TrashCandidate
import com.localify.app.domain.files.TrashPlan
import com.localify.app.domain.files.TrashRules
import com.localify.app.domain.repository.LibraryScanner
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class FileActionsViewModel @Inject constructor(
    private val songDao: SongDao,
    private val videoDao: VideoDao,
    private val settingsDao: SettingsDao,
    private val db: com.localify.app.data.local.LocalifyDatabase,
    private val subtitleDao: com.localify.app.data.local.dao.SubtitleDao,
    private val bookmarkDao: com.localify.app.data.local.dao.VideoBookmarkDao,
    private val linkDao: com.localify.app.data.local.dao.VideoSongLinkDao,
    private val migrator: com.localify.app.data.scanner.VideoKeyMigrator,
    private val renamer: MediaRenamer,
    private val playback: com.localify.app.domain.repository.PlaybackController,
    val trash: MediaTrashManager,
    private val scanner: LibraryScanner
) : ViewModel() {
    /** [goneIds] = baris yang berkasnya sudah tidak ada di MediaStore (dihapus dari luar aplikasi): tidak dikirim ke permintaan Sampah sistem. */
    class Target(val plan: TrashPlan, val firstName: String?, val records: List<TrashRecord>, val goneIds: List<String> = emptyList())

    suspend fun target(kind: MediaFileKind, ids: List<String>): Target {
        val rows: List<StoreIdRow> = ids.chunked(500).flatMap { if (kind == MediaFileKind.AUDIO) songDao.storeIdsOf(it) else videoDao.storeIdsOf(it) }
        // Baris dari folder SAF tanpa id MediaStore: cari barisnya di MediaStore lewat lokasi berkas.
        val resolvedAll = rows.map { it to (it.mediaStoreId ?: trash.findMediaStoreId(kind, it.uri)) }
        // Id MediaStore yang tersimpan bisa basi (berkas dihapus lewat aplikasi lain): MediaStore.createTrashRequest melempar "Invalid Uri" untuk id yang sudah tidak ada.
        val goneIds = resolvedAll.filter { (_, msId) -> msId != null && !trash.exists(kind, msId) }.map { it.first.id }
        val resolved = resolvedAll.filter { it.first.id !in goneIds }
        val plan = TrashRules.plan(resolved.map { TrashCandidate(it.first.id, it.second) })
        val expires = System.currentTimeMillis() / 1000 + TrashRecords.RETENTION_SEC
        val records = resolved.mapNotNull { (row, msId) ->
            msId?.let { TrashRecord(kind, it, row.sizeBytes, expires, com.localify.app.domain.scanner.CanonicalKey.locationFromSafUri(row.uri)?.displayName ?: row.title) }
        }
        return Target(plan, rows.firstOrNull()?.title, records, goneIds)
    }

    /** Baris yang berkasnya sudah tidak ada ditandai hilang (baris, playlist, favorit, riwayat tetap; tidak dihapus). */
    suspend fun markGone(kind: MediaFileKind, ids: List<String>) {
        ids.chunked(500).forEach { if (kind == MediaFileKind.AUDIO) songDao.markMissing(it) else videoDao.markMissing(it) }
    }

    /** Permintaan sistem tidak bisa dibuat (mis. berkas hilang di antara dialog dan ketukan): segarkan status library dari MediaStore. */
    fun refreshLibrary() = scanner.scanDeviceMedia()

    /**
     * Setelah sistem menyetujui: catat di Sampah aplikasi lalu tandai hilang seketika (data pengguna tetap).
     * Tanpa pemindaian penuh: baris yang dibuang sudah ditandai per id. Pindai penuh hanya bila ada baris yang
     * tidak bisa ditandai (tidak punya id MediaStore), karena keadaannya di penyimpanan tidak pasti.
     */
    suspend fun onTrashed(kind: MediaFileKind, target: Target) {
        saveRecords(TrashRecords.add(records(), target.records, System.currentTimeMillis() / 1000))
        target.plan.ids.chunked(500).forEach { if (kind == MediaFileKind.AUDIO) songDao.markMissing(it) else videoDao.markMissing(it) }
        if (target.plan.unsupportedCount > 0) scanner.rescanAll()
    }

    /** Catatan Sampah aplikasi (yang masih berlaku). */
    suspend fun records(): List<TrashRecord> = TrashRecords.decode(settingsDao.get(RECORDS_KEY))

    private suspend fun saveRecords(list: List<TrashRecord>) = settingsDao.put(AppSetting(RECORDS_KEY, TrashRecords.encode(list)))

    /**
     * Setelah dipulihkan atau dihapus permanen dari Sampah: buang catatannya. Dipulihkan -> pindai ulang (folder SAF ikut)
     * agar barisnya hidup lagi. Dihapus permanen -> baris sudah ditandai hilang sejak dibuang, tidak perlu pindai.
     */
    suspend fun onTrashChanged(file: TrashedFile, deleted: Boolean) {
        saveRecords(TrashRecords.remove(records(), file.kind, file.mediaStoreId))
        if (!deleted) scanner.rescanAll()
    }

    // ---- Ganti nama ----

    class RenameInfo(val kind: MediaFileKind, val id: String, val uri: String, val mediaUri: String?, val currentName: String, val title: String, val canonicalKey: String?, val route: RenameRoute, val path: String? = null)

    /** Data untuk dialog ganti nama; null bila baris tidak ada. Bila berkas sedang diputar, [playingBlock] true (tidak boleh diganti saat dipakai pemutar). */
    suspend fun renameInfo(kind: MediaFileKind, id: String): RenameInfo? {
        val (uri, title, key) = if (kind == MediaFileKind.AUDIO) songDao.getById(id)?.let { Triple(it.uri, it.title, it.canonicalKey) } ?: return null
        else videoDao.getById(id)?.let { Triple(it.uri, it.title, it.canonicalKey) } ?: return null
        val name = renamer.displayNameOf(uri)
            ?: com.localify.app.domain.scanner.CanonicalKey.locationFromSafUri(uri)?.displayName
            ?: return null
        // Folder SAF hanya diberi izin baca: ganti nama lewat baris MediaStore berkas itu dengan persetujuan tulis sistem.
        val mediaUri = if (uri.startsWith("content://media/")) uri else trash.findMediaStoreId(kind, uri)?.let { trash.uriOf(kind, it).toString() }
        // Dengan izin akses semua berkas, ganti nama langsung di sistem berkas tanpa dialog persetujuan.
        val path = if (com.localify.app.data.files.StorageAccess.hasAllFiles()) renamer.pathOf(uri) else null
        val route = when {
            path != null -> RenameRoute.DIRECT
            mediaUri != null && renamer.mediaStoreSupported -> RenameRoute.MEDIASTORE
            else -> RenameRoute.UNSUPPORTED
        }
        return RenameInfo(kind, id, uri, mediaUri, name, title, key, route, path)
    }

    /** True bila berkas ini sedang dimuat di pemutar. */
    fun isInPlayer(kind: MediaFileKind, id: String): Boolean {
        val cur = playback.state.value.current?.id ?: return false
        return if (kind == MediaFileKind.VIDEO) cur == com.localify.app.domain.video.VideoMediaIds.mediaIdOf(id) else cur == id
    }

    /** Ganti nama di penyimpanan lewat jalur SAF; mengembalikan URI baru atau melempar. */
    suspend fun renameSaf(info: RenameInfo, newName: String): String = renamer.renameSaf(info.uri, newName)

    fun mediaStoreWriteRequest(info: RenameInfo) = info.mediaUri?.let { renamer.writeRequest(it) }

    suspend fun renameDirect(info: RenameInfo, newName: String) = renamer.renameDirect(info.path!!, newName)

    /** URI baru berkas setelah ganti nama: URI MediaStore tetap; URI dokumen SAF berubah mengikuti nama. */
    fun newUriAfterRename(info: RenameInfo, newName: String): String = when {
        info.uri.startsWith("file://") -> android.net.Uri.fromFile(java.io.File(java.io.File(info.path ?: android.net.Uri.parse(info.uri).path.orEmpty()).parentFile, newName)).toString() // berkas jalur file: URI mengikuti nama
        !info.uri.contains("/document/") -> info.uri
        else -> renamer.newSafUri(info.uri, newName)
    }
    suspend fun applyMediaStoreName(info: RenameInfo, newName: String) = info.mediaUri?.let { renamer.applyMediaStoreName(it, newName) } ?: false

    /**
     * Berkas sudah diganti namanya: perbarui baris di tempat (id tetap, jadi riwayat, favorit, playlist, antrean, heat, pengaturan per-video tetap menempel)
     * dan pindahkan kunci berbasis lokasi (subtitle, bookmark, tautan video-lagu) ke kunci kanonik baru.
     */
    suspend fun commitRename(info: RenameInfo, newName: String, newUri: String) {
        val oldKey = info.canonicalKey ?: info.id
        // MediaStore (audio dan video): lokasi NYATA berkas sekarang (bisa sudah dipindah di luar aplikasi) dari MediaStore, bukan dari kunci lama; kunci baru dibangun dari lokasi itu.
        val real = if (newUri.startsWith("content://media/")) renamer.mediaStoreLocationOf(newUri) else null
        val newCanonical = real?.let { com.localify.app.domain.scanner.CanonicalKey.build(it.first, it.second, newName) } ?: FileNameRules.newCanonicalKey(info.canonicalKey, newName)
        val newKey = newCanonical ?: info.id
        val newTitle = if (info.title == com.localify.app.data.scanner.titleFromFileName(info.currentName)) com.localify.app.data.scanner.titleFromFileName(newName) else info.title
        db.withTransaction {
            if (info.kind == MediaFileKind.AUDIO) {
                if (real != null) songDao.applyRenameWithLocation(info.id, newUri, newCanonical, newTitle, com.localify.app.domain.scanner.CanonicalKey.normalizeVolume(real.first), com.localify.app.domain.scanner.CanonicalKey.normalizePath(real.second))
                else songDao.applyRename(info.id, newUri, newCanonical, newTitle)
                if (oldKey != newKey) linkDao.rekeySong(oldKey, newKey)
            } else {
                if (real != null) videoDao.applyRenameWithLocation(info.id, newUri, newCanonical, newTitle, com.localify.app.domain.scanner.CanonicalKey.normalizeVolume(real.first), com.localify.app.domain.scanner.CanonicalKey.normalizePath(real.second))
                else videoDao.applyRename(info.id, newUri, newCanonical, newTitle)
                if (oldKey != newKey) migrator.rekey(oldKey, newKey)
            }
        }
        // Tanpa pemindaian penuh: baris sudah diubah di tempat. Pindai penuh hanya bila hasilnya tidak sesuai harapan
        // (baris tidak ditemukan atau URI tidak berubah menjadi URI baru).
        val uriNow = if (info.kind == MediaFileKind.AUDIO) songDao.getById(info.id)?.uri else videoDao.getById(info.id)?.uri
        if (uriNow != newUri) scanner.rescanAll()
    }
}

/** Pintu masuk fitur berkas dari layar mana pun. */
class FileActions(
    val trash: (MediaFileKind, List<String>) -> Unit,
    val rename: (MediaFileKind, String) -> Unit,
    /** Meluncurkan permintaan sistem; [onResult] true bila pengguna menyetujui. */
    val launch: (IntentSender, (Boolean) -> Unit) -> Unit
)

val LocalFileActions = staticCompositionLocalOf<FileActions> { FileActions({ _, _ -> }, { _, _ -> }, { _, cb -> cb(false) }) }

private const val RECORDS_KEY = "trash_records"

private class PendingTrash(val kind: MediaFileKind, val target: FileActionsViewModel.Target)

/** Memasang [LocalFileActions] dan dialog konfirmasi Sampah; letakkan sekali di akar aplikasi. */
@Composable
fun ProvideFileActions(viewModel: FileActionsViewModel = hiltViewModel(), content: @Composable () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var callback by remember { mutableStateOf<((Boolean) -> Unit)?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        val cb = callback; callback = null
        cb?.invoke(r.resultCode == android.app.Activity.RESULT_OK)
    }
    var pending by remember { mutableStateOf<PendingTrash?>(null) }
    var renaming by remember { mutableStateOf<FileActionsViewModel.RenameInfo?>(null) }

    val actions = remember(viewModel) {
        FileActions(
            trash = { kind, ids ->
                scope.launch {
                    if (!viewModel.trash.supported) {
                        Toast.makeText(context, "Sampah butuh Android 11 atau lebih baru.", Toast.LENGTH_LONG).show(); return@launch
                    }
                    try {
                        val t = viewModel.target(kind, ids)
                        if (t.goneIds.isNotEmpty()) {
                            viewModel.markGone(kind, t.goneIds)
                            Toast.makeText(context, TrashRules.goneText(t.goneIds.size), Toast.LENGTH_LONG).show()
                        }
                        if (t.plan.trashable.isEmpty()) { if (t.goneIds.isEmpty()) Toast.makeText(context, TrashRules.resultText(0, t.plan.unsupportedCount), Toast.LENGTH_LONG).show() }
                        else pending = PendingTrash(kind, t)
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        android.util.Log.w("FileActions", "menyiapkan Sampah gagal", e)
                        Toast.makeText(context, "Tidak bisa menyiapkan penghapusan. Coba lagi.", Toast.LENGTH_LONG).show()
                    }
                }
            },
            rename = { kind, id ->
                scope.launch {
                    if (viewModel.isInPlayer(kind, id)) {
                        Toast.makeText(context, "Berkas sedang dipakai pemutar. Hentikan atau pindah ke item lain dulu.", Toast.LENGTH_LONG).show(); return@launch
                    }
                    val info = viewModel.renameInfo(kind, id)
                    if (info == null) Toast.makeText(context, "Nama berkas tidak terbaca.", Toast.LENGTH_LONG).show() else renaming = info
                }
            },
            launch = { sender, onResult ->
                callback = onResult
                runCatching { launcher.launch(IntentSenderRequest.Builder(sender).build()) }.onFailure { callback = null; onResult(false) }
            }
        )
    }

    CompositionLocalProvider(LocalFileActions provides actions) { content() }

    renaming?.let { r -> RenameDialog(r, viewModel, actions) { renaming = null } }

    pending?.let { p ->
        val count = p.target.plan.trashable.size
        ImmersiveAlertDialog(
            onDismissRequest = { pending = null },
            title = { Text("Pindahkan ke Sampah") },
            text = { Text(TrashRules.confirmText(count, p.target.firstName)) },
            confirmButton = {
                TextButton(onClick = {
                    pending = null
                    val sender = viewModel.trash.trashRequest(p.kind, p.target.plan.mediaStoreIds, true)
                    if (sender == null) {
                        Toast.makeText(context, "Tidak bisa memindahkan ke Sampah; berkas mungkin sudah tidak ada. Status library disegarkan.", Toast.LENGTH_LONG).show()
                        viewModel.refreshLibrary()
                        return@TextButton
                    }
                    actions.launch(sender) { ok ->
                        if (ok) scope.launch {
                            viewModel.onTrashed(p.kind, p.target)
                            Toast.makeText(context, TrashRules.resultText(count, p.target.plan.unsupportedCount), Toast.LENGTH_LONG).show()
                        }
                    }
                }) { Text("Pindahkan") }
            },
            dismissButton = { TextButton(onClick = { pending = null }) { Text("Batal") } }
        )
    }
}

/** Dialog ganti nama: bagian dasar nama bisa diubah, ekstensi tetap. Dipanggil dari [ProvideFileActions]. */
@Composable
internal fun RenameDialog(
    info: FileActionsViewModel.RenameInfo,
    viewModel: FileActionsViewModel,
    actions: FileActions,
    onDone: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val (base, ext) = remember(info) { FileNameRules.split(info.currentName) }
    var input by remember(info) { mutableStateOf(base) }
    var error by remember(info) { mutableStateOf<String?>(null) }
    var busy by remember(info) { mutableStateOf(false) }

    fun finish(newName: String, newUri: String) {
        scope.launch {
            runCatching { viewModel.commitRename(info, newName, newUri) }
                .onSuccess { Toast.makeText(context, "Nama diganti.", Toast.LENGTH_SHORT).show(); onDone() }
                .onFailure { error = "Berkas sudah diganti, tetapi pembaruan library gagal. Pindai ulang folder."; busy = false }
        }
    }

    ImmersiveAlertDialog(
        onDismissRequest = { if (!busy) onDone() },
        title = { Text("Ganti nama") },
        text = {
            androidx.compose.foundation.layout.Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                androidx.compose.material3.OutlinedTextField(
                    value = input, onValueChange = { input = it; error = null }, singleLine = false, maxLines = 4,
                    suffix = { if (ext.isNotEmpty()) Text(ext) }, isError = error != null, enabled = !busy
                )
                error?.let { Text(it, color = androidx.compose.material3.MaterialTheme.colorScheme.error, style = androidx.compose.material3.MaterialTheme.typography.bodySmall) }
                Text("Riwayat, favorit, playlist, bookmark, dan subtitle tetap ikut berkas.", style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            TextButton(enabled = !busy, onClick = {
                when (val check = FileNameRules.validate(info.currentName, input)) {
                    is com.localify.app.domain.files.RenameCheck.Error -> error = check.message
                    is com.localify.app.domain.files.RenameCheck.Ok -> {
                        busy = true
                        when (info.route) {
                            RenameRoute.SAF -> { error = "Tidak didukung."; busy = false }
                            RenameRoute.DIRECT -> scope.launch {
                                runCatching { viewModel.renameDirect(info, check.fullName) }
                                    .onSuccess { finish(check.fullName, viewModel.newUriAfterRename(info, check.fullName)) }
                                    .onFailure { error = if (it.message?.contains("sudah dipakai") == true) "Sudah ada berkas dengan nama itu di folder ini." else "Gagal mengganti nama."; busy = false }
                            }
                            RenameRoute.MEDIASTORE -> {
                                val sender = viewModel.mediaStoreWriteRequest(info)
                                if (sender == null) { error = "Tidak didukung di versi Android ini."; busy = false }
                                else actions.launch(sender) { ok ->
                                    if (!ok) busy = false
                                    else scope.launch { if (viewModel.applyMediaStoreName(info, check.fullName)) finish(check.fullName, viewModel.newUriAfterRename(info, check.fullName)) else { error = "Gagal mengganti nama."; busy = false } }
                                }
                            }
                            RenameRoute.UNSUPPORTED -> { error = "Berkas ini tidak terindeks MediaStore, jadi tidak bisa diganti namanya dari aplikasi."; busy = false }
                        }
                    }
                }
            }) { Text("Ganti") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDone) { Text("Batal") } }
    )
}
