package com.localify.app.data.scanner

import androidx.room.withTransaction
import com.localify.app.data.local.LocalifyDatabase
import com.localify.app.data.local.dao.FolderRuleDao
import com.localify.app.data.local.dao.VideoDao
import com.localify.app.data.local.entity.Video
import com.localify.app.data.local.entity.toRule
import com.localify.app.domain.scanner.CanonicalKey
import com.localify.app.domain.scanner.DiscoveredMedia
import com.localify.app.domain.scanner.FolderRuleMatcher
import com.localify.app.domain.scanner.KnownFile
import com.localify.app.domain.scanner.KnownLocation
import com.localify.app.domain.scanner.LocationRefresh
import com.localify.app.domain.scanner.MoveCandidate
import com.localify.app.domain.scanner.MoveMatcher
import com.localify.app.domain.scanner.KnownSong
import com.localify.app.domain.scanner.MediaKind
import com.localify.app.domain.scanner.MediaStoreMergePlanner
import com.localify.app.domain.scanner.ScanPlanner
import com.localify.app.domain.scanner.SeenFile
import com.localify.app.domain.scanner.SourceFlags
import com.localify.app.domain.scanner.StoreItem
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import javax.inject.Inject

/** Hasil pindai video. */
data class VideoSyncResult(
    val found: Int = 0, val added: Int = 0, val updated: Int = 0, val markedMissing: Int = 0, val excludedByRules: Int = 0,
    /** Baris yang lokasinya diperbarui (dipindah/diganti nama di luar aplikasi) dan baris yang dipulihkan (diperiksa lebih dulu oleh validasi fisik). */
    val relocated: Int = 0, val restoredIds: List<String> = emptyList(),
    /** Id baris MediaStore yang baru disisipkan (untuk koreksi ukuran tampil). */
    val addedIds: List<String> = emptyList()
)

/**
 * Penerima hasil sumber untuk Library Video (Phase 9.1), terpisah dari Library Musik. Aturan sama dengan audio:
 * bandingkan dengan database, gabung sumber lewat kunci kanonik, tandai hilang tanpa menghapus. Pembaruan baris lama
 * memakai UPDATE parsial supaya lastPositionMs, isExcluded, dan sourceFlags tidak tertimpa (risiko R-2).
 */
class VideoLibrarySink @Inject constructor(
    private val db: LocalifyDatabase,
    private val videoDao: VideoDao,
    private val ruleDao: FolderRuleDao,
    private val extractor: VideoMetadataExtractor,
    private val migrator: VideoKeyMigrator
) {
    private fun idFor(key: String?, uri: String) = sha1Hex("v:" + (key ?: uri))
    private fun titleOf(name: String) = titleFromFileName(name)

    suspend fun sync(folderId: Long, files: List<AudioFile>, onProgress: (Int, Int) -> Unit = { _, _ -> }): VideoSyncResult {
        val existing = videoDao.getByFolder(folderId).associateBy { it.uri }
        val plan = ScanPlanner.plan(
            files.map { SeenFile(it.uri.toString(), it.sizeBytes, it.lastModified) },
            existing.values.map { KnownFile(it.uri, it.sizeBytes, it.lastModified, it.isMissing) }
        )
        val toProcess = plan.toProcess.mapTo(HashSet()) { it.uri }
        val missingIds = plan.missing.mapNotNull { existing[it]?.id }
        missingIds.chunked(MISSING_CHUNK).forEach { videoDao.markMissing(it) }
        // Berkas dipindah di dalam pohon SAF: pasangkan baris hilang dengan berkas baru HANYA bila (ukuran, waktu ubah) unik di kedua sisi; baris yang sama dialihkan (id dan data pengguna tetap).
        val gone = (plan.missing.mapNotNull { existing[it] }.map { MoveCandidate(it.id, it.sizeBytes, it.lastModified) } + videoDao.getMissingSafRows().map { MoveCandidate(it.id, it.sizeBytes, it.lastModified) }).distinctBy { it.ref }
        val fresh = files.filter { existing[it.uri.toString()] == null }.map { MoveCandidate(it.uri.toString(), it.sizeBytes, it.lastModified) }
        val movedTo: Map<String, String> = MoveMatcher.match(gone, fresh).associate { (id, uri) -> uri to id } // uriBaru -> idLama
        var relocated = 0

        val rules = ruleDao.getAll().map { it.toRule() }
        var added = 0
        var updated = 0
        var excluded = 0
        var processed = 0
        val now = System.currentTimeMillis()
        onProgress(0, files.size)
        for (chunk in files.chunked(CHUNK_SIZE)) {
            currentCoroutineContext().ensureActive()
            for (file in chunk) {
                val uriString = file.uri.toString()
                if (uriString !in toProcess) continue
                val old = existing[uriString]
                val loc = CanonicalKey.locationFromSafUri(uriString)
                if (old == null) {
                    if (loc != null && rules.isNotEmpty() && FolderRuleMatcher.isExcluded(rules, loc.volume, loc.relativePath, MediaKind.VIDEO)) {
                        excluded++
                        continue
                    }
                    val oldIdMoved = movedTo[uriString]
                    if (oldIdMoved != null) {
                        val oldId = oldIdMoved
                        val oldKey = videoDao.getById(oldId)?.canonicalKey
                        val m3 = extractor.extract(file.uri)
                        db.withTransaction {
                            videoDao.relinkMoved(oldId, uriString, folderId)
                            videoDao.updateScanned(oldId, titleOf(file.displayName), file.mimeType, m3.durationMs, m3.width, m3.height, file.sizeBytes, file.lastModified, loc?.key, loc?.volume, loc?.relativePath)
                            if (oldKey != null && loc?.key != null) migrator.rekey(oldKey, loc.key)
                        }
                        relocated++
                        continue
                    }
                    // Lokasi sama dengan baris lain (mis. dari MediaStore): satu video logis.
                    val twin = loc?.let { videoDao.findByCanonicalKey(it.key) }
                    if (twin != null && twin.uri != uriString) {
                        when {
                            // Baris khusus-MediaStore: gabung (bit SAF ditambah, id dan uri tetap).
                            !SourceFlags.has(twin.sourceFlags, SourceFlags.SAF) -> { videoDao.markSeenBySaf(twin.id); continue }
                            // Sudah dikenal SAF lewat akar lain dan belum hilang: duplikat.
                            !twin.isMissing -> continue
                            // Akar SAF lama sudah hilang: baris yang sama dialihkan ke lokasi SAF baru.
                            else -> {
                                val m2 = extractor.extract(file.uri)
                                db.withTransaction {
                                    videoDao.relinkToSaf(twin.id, uriString, folderId)
                                    videoDao.updateScanned(twin.id, titleOf(file.displayName), file.mimeType, m2.durationMs, m2.width, m2.height, file.sizeBytes, file.lastModified, loc?.key, loc?.volume, loc?.relativePath)
                                }
                                updated++
                                continue
                            }
                        }
                    }
                }
                val meta = extractor.extract(file.uri)
                db.withTransaction {
                    if (old == null) {
                        val inserted = videoDao.insert(
                            Video(
                                id = idFor(loc?.key, uriString), uri = uriString, title = titleOf(file.displayName),
                                mimeType = file.mimeType, durationMs = meta.durationMs, width = meta.width, height = meta.height,
                                sizeBytes = file.sizeBytes, lastModified = file.lastModified, dateAdded = now,
                                sourceFlags = SourceFlags.SAF, canonicalKey = loc?.key, volumeName = loc?.volume,
                                relativePath = loc?.relativePath, folderId = folderId
                            )
                        )
                        if (inserted != -1L) added++
                    } else {
                        videoDao.updateScanned(
                            old.id, titleOf(file.displayName), file.mimeType, meta.durationMs, meta.width, meta.height,
                            file.sizeBytes, file.lastModified, loc?.key, loc?.volume, loc?.relativePath
                        )
                        updated++
                    }
                }
            }
            processed += chunk.size
            onProgress(processed, files.size)
        }
        return VideoSyncResult(files.size, added, updated, missingIds.size, excluded, relocated)
    }

    suspend fun syncMediaStore(items: List<DiscoveredMedia>, complete: Boolean): VideoSyncResult {
        val known = videoDao.getMergeRows().map { KnownSong(it.id, it.uri, it.canonicalKey, it.mediaStoreId, it.sourceFlags, it.isMissing) }
        val plan = MediaStoreMergePlanner.plan(items.map { StoreItem(it.mediaStoreId ?: -1L, it.uri, it.canonicalKey) }, known, complete)
        val byUri = items.associateBy { it.uri }
        db.withTransaction {
            for (l in plan.link) videoDao.linkMediaStore(l.songId, l.mediaStoreId, l.newFlags, l.restore)
            for (d in plan.dropVisibility) videoDao.setSourceFlags(d.songId, d.newFlags)
        }
        plan.markMissing.chunked(MISSING_CHUNK).forEach { videoDao.markMissing(it) }
        // Rekonsiliasi lokasi: baris yang cocok dengan MediaStore tetapi lokasi/nama/ukurannya berubah (dipindah atau diganti nama oleh aplikasi lain) diperbarui di tempat;
        // id, uri, dan data pengguna tidak berubah; kunci lokasi baru memindahkan data berkunci lokasi. Kunci yang sudah dipakai baris lain dilewati (tidak menggabung otomatis).
        var relocated = 0
        val rowsById = plan.matched.map { it.first }.chunked(MISSING_CHUNK).flatMap { videoDao.getLocationRows(it) }.associateBy { it.id }
        for ((rowId, itemUri) in plan.matched) {
            currentCoroutineContext().ensureActive()
            val item = byUri[itemUri] ?: continue
            val row = rowsById[rowId] ?: continue
            val change = LocationRefresh.diff(KnownLocation(row.id, row.volumeName, row.relativePath, row.canonicalKey, row.title, row.sizeBytes, row.lastModified), item) ?: continue
            if (change.newKey != null && videoDao.findByCanonicalKey(change.newKey)?.let { it.id != rowId } == true) continue
            db.withTransaction {
                videoDao.refreshFromStore(change.id, change.volume, change.relativePath, change.newKey, change.title, change.sizeBytes, change.lastModified, change.contentChanged)
                if (change.newKey != null && change.oldKey != null) migrator.rekey(change.oldKey, change.newKey)
            }
            relocated++
        }

        val rules = ruleDao.getAll().map { it.toRule() }
        var added = 0
        var excluded = 0
        val addedIds = ArrayList<String>()
        val now = System.currentTimeMillis()
        for (chunk in plan.toAdd.chunked(CHUNK_SIZE)) {
            currentCoroutineContext().ensureActive()
            db.withTransaction {
                for (si in chunk) {
                    val m = byUri[si.uri] ?: continue
                    if (rules.isNotEmpty() && FolderRuleMatcher.isExcluded(rules, m)) { excluded++; continue }
                    val newId = idFor(m.canonicalKey, m.uri)
                    val inserted = videoDao.insert(
                        Video(
                            id = newId, uri = m.uri, title = titleOf(m.displayName), mimeType = m.mimeType,
                            durationMs = m.durationMs ?: 0L, width = m.width ?: 0, height = m.height ?: 0,
                            sizeBytes = m.sizeBytes, lastModified = m.modifiedMs, dateAdded = now, sourceFlags = SourceFlags.MEDIASTORE,
                            canonicalKey = m.canonicalKey, mediaStoreId = m.mediaStoreId, volumeName = m.volume, relativePath = m.relativePath
                        )
                    )
                    if (inserted != -1L) { added++; addedIds += newId }
                }
            }
        }
        return VideoSyncResult(items.size, added, 0, plan.markMissing.size, excluded, relocated, plan.link.filter { it.restore }.map { it.songId }, addedIds)
    }

    private companion object {
        const val CHUNK_SIZE = 50
        const val MISSING_CHUNK = 500
    }
}
