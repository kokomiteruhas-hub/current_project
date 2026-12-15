package com.localify.app.data.repository

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import com.localify.app.data.local.SettingKeys
import com.localify.app.data.local.dao.FolderDao
import com.localify.app.data.local.dao.SettingsDao
import com.localify.app.data.scanner.MediaStoreAccess
import com.localify.app.domain.scanner.MediaKind
import com.localify.app.data.scanner.MediaStoreSource
import com.localify.app.data.local.entity.Folder
import com.localify.app.data.scanner.AudioLibrarySink
import com.localify.app.data.scanner.MediaSource
import com.localify.app.data.scanner.SafTreeSource
import com.localify.app.data.local.entity.toRule
import com.localify.app.domain.model.MusicFolder
import com.localify.app.domain.model.ScanResult
import com.localify.app.domain.repository.ScanRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * Pintu masuk pemindaian folder SAF. Penelusuran dilakukan [SafTreeSource]; perbandingan dengan database,
 * ekstraksi metadata, dan penulisan dilakukan [AudioLibrarySink].
 */
class LocalScanRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val folderDao: FolderDao,
    safSource: SafTreeSource,
    private val fileSource: com.localify.app.data.scanner.FileTreeSource,
    private val ruleDao: com.localify.app.data.local.dao.FolderRuleDao,
    private val storeSource: MediaStoreSource,
    private val settingsDao: SettingsDao,
    private val sink: AudioLibrarySink,
    private val videoSink: com.localify.app.data.scanner.VideoLibrarySink,
    private val ruleApplier: com.localify.app.data.scanner.FolderRuleApplier,
    private val thumbnails: com.localify.app.data.scanner.VideoThumbnailStore,
    private val availability: com.localify.app.data.scanner.VideoAvailabilitySweep,
    private val dimensionCorrector: com.localify.app.data.scanner.VideoDimensionCorrector
) : ScanRepository {

    private val source: MediaSource = safSource

    override fun observeFolders(): Flow<List<MusicFolder>> =
        folderDao.observeAll().map { list -> list.map { MusicFolder(it.id, it.displayName, it.lastScannedAt) } }

    override suspend fun addFolder(treeUri: String): Long {
        val uri = Uri.parse(treeUri)
        // Izin persisten agar folder tetap bisa dibaca setelah app ditutup / perangkat restart.
        if (!isFileFolder(treeUri)) context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) // folder jalur file memakai izin "Akses semua berkas", bukan izin SAF
        val id = folderDao.insert(Folder(treeUri = treeUri, displayName = displayNameFor(uri)))
        return if (id != -1L) id else requireNotNull(folderDao.findByTreeUri(treeUri)).id
    }

    override suspend fun scanFolder(folderId: Long, onProgress: (Int, Int) -> Unit): ScanResult =
        withContext(Dispatchers.IO) {
            val folder = folderDao.getById(folderId) ?: error("Folder tidak ditemukan")
            // Jika walk gagal (mis. izin dicabut) exception naik dan TIDAK ada lagu yang ditandai hilang.
            // Saklar global "Sertakan Folder Tersembunyi dan .nomedia" dibaca per pemindaian: semua folder SAF memakai nilai yang sama.
            val includeHidden = settingsDao.get(SettingKeys.SCAN_INCLUDE_HIDDEN) == "1"
            val walk = if (isFileFolder(folder.treeUri)) {
                // Folder jalur file: tanpa izin "Akses semua berkas" pemindaian GAGAL (tidak ada yang ditandai hilang).
                if (!com.localify.app.data.files.StorageAccess.hasAllFiles()) error("Izin \"Akses semua berkas\" belum diberikan: folder ini tidak dapat dipindai")
                fileSource.enumerate(Uri.parse(folder.treeUri), includeHidden, ruleDao.getAll().map { it.toRule() })
            } else source.enumerate(Uri.parse(folder.treeUri), includeHidden)
            val audio = sink.sync(folderId, walk, onProgress)
            // Video dari folder yang sama (Phase 9.1): Library Video terpisah dari Library Musik.
            val video = videoSink.sync(folderId, walk.video)
            ruleApplier.reevaluate()
            thumbnails.prune()
            folderDao.markScanned(folderId, System.currentTimeMillis())
            audio.copy(
                videosFound = video.found, videosAdded = video.added, videosMissing = video.markedMissing,
                excludedByRules = audio.excludedByRules + video.excludedByRules
            )
        }

    override suspend fun validateVideoAvailability(thorough: Boolean): Int = availability.run(thorough) + availability.runAudio(thorough)

    override suspend fun scanDeviceMedia(onProgress: (Int, Int) -> Unit, thorough: Boolean): ScanResult =
        withContext(Dispatchers.IO) {
            val audioOn = settingsDao.get(SettingKeys.MEDIASTORE_ENABLED) == "1" && MediaStoreAccess.hasPermission(context)
            val videoOn = settingsDao.get(SettingKeys.MEDIASTORE_VIDEO_ENABLED) == "1" && MediaStoreAccess.hasAnyVideoPermission(context)
            var result = ScanResult()
            if (audioOn) {
                val found = storeSource.enumerate(MediaKind.AUDIO)
                val a = sink.syncMediaStore(found.items, found.complete, onProgress)
                result += a
                val goneAudio = availability.runAudio(thorough, a.restoredIds)
                if (goneAudio > 0) result += ScanResult(markedMissing = goneAudio)
            }
            if (videoOn) {
                val found = storeSource.enumerate(MediaKind.VIDEO)
                val v = videoSink.syncMediaStore(found.items, found.complete)
                result += ScanResult(
                    videosFound = v.found, videosAdded = v.added, videosMissing = v.markedMissing, excludedByRules = v.excludedByRules
                )
                // Ukuran tampil video (PAR/rotasi): tiap tahap punya penanganan galat sendiri supaya kegagalan satu tidak melewatkan yang lain.
                // Urutan: percobaan ulang berkas gagal-baca (scan lalu) -> pass awal sekali -> baris baru/dipulihkan.
                guardedDimFix("percobaan ulang") { dimensionCorrector.retryPending() }
                guardedDimFix("pass awal") { dimensionCorrector.runOnce() }
                guardedDimFix("video baru/dipulihkan") { dimensionCorrector.runFor(v.addedIds + v.restoredIds) }
                // Validasi fisik: entri MediaStore yang berkasnya sudah tidak ada (dihapus/dipindah tanpa memberi tahu MediaStore) ditandai hilang; yang baru dipulihkan diperiksa lebih dulu.
                val gone = availability.run(thorough, v.restoredIds)
                if (gone > 0) result += ScanResult(videosMissing = gone)
            }
            if (audioOn || videoOn) ruleApplier.reevaluate()
            if (videoOn) thumbnails.prune()
            result
        }

    private suspend fun guardedDimFix(stage: String, block: suspend () -> com.localify.app.data.scanner.DimFixStats) {
        try {
            val r = block()
            android.util.Log.i("VideoDimFix", "$stage: diperiksa=${r.checked} diperbarui=${r.updated} dilewati=${r.skipped} gagal-baca=${r.unreadable} dilepas=${r.gaveUp} passAwalSelesai=${r.initialPassDone}")
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.w("VideoDimFix", "$stage gagal; dilanjutkan pada scan berikutnya", e)
        }
    }

    private fun isFileFolder(treeUri: String) = treeUri.startsWith(com.localify.app.domain.scanner.CanonicalKey.FILE_SCHEME)

    private fun displayNameFor(uri: Uri): String {
        if (uri.scheme == "file") return fileFolderName(uri.path.orEmpty())
        val docId = runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull()
        return docId?.substringAfter(':', "")?.takeIf { it.isNotBlank() } ?: "Penyimpanan internal"
    }
}

/** Nama tampil folder jalur file: nama folder; akar volume = "Penyimpanan internal" atau "Kartu SD (<uuid>)". */
internal fun fileFolderName(path: String): String {
    val p = path.trimEnd('/')
    val loc = com.localify.app.domain.scanner.CanonicalKey.folderFromFileUri("file://$p")
    return when {
        loc != null && loc.second.isEmpty() -> if (loc.first == com.localify.app.domain.scanner.CanonicalKey.PRIMARY) "Penyimpanan internal" else "Kartu SD (${p.substringAfterLast('/')})"
        else -> p.substringAfterLast('/').ifBlank { p }
    }
}
