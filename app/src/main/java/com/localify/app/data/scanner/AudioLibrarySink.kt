package com.localify.app.data.scanner

import android.content.Context
import androidx.room.withTransaction
import com.localify.app.data.local.LocalifyDatabase
import com.localify.app.data.local.dao.AlbumDao
import com.localify.app.data.local.dao.ArtistDao
import com.localify.app.data.local.dao.LyricsDao
import com.localify.app.data.local.dao.SongDao
import com.localify.app.data.local.dao.VideoSongLinkDao
import com.localify.app.data.local.entity.Album
import com.localify.app.data.local.entity.Artist
import com.localify.app.data.local.entity.Lyrics
import com.localify.app.data.local.entity.Song
import com.localify.app.domain.lyrics.LrcParser
import com.localify.app.domain.lyrics.LyricsOrigin
import com.localify.app.domain.model.ScanResult
import com.localify.app.domain.scanner.CanonicalKey
import com.localify.app.domain.scanner.FolderRuleMatcher
import com.localify.app.domain.scanner.MediaKind
import com.localify.app.data.local.dao.FolderRuleDao
import com.localify.app.data.local.entity.toRule
import com.localify.app.domain.scanner.KnownFile
import com.localify.app.domain.scanner.KnownLocation
import com.localify.app.domain.scanner.KnownSong
import com.localify.app.domain.scanner.LocationRefresh
import com.localify.app.domain.scanner.MoveCandidate
import com.localify.app.domain.scanner.MoveMatcher
import com.localify.app.domain.scanner.MediaStoreMergePlanner
import com.localify.app.domain.scanner.ScanPlanner
import com.localify.app.domain.scanner.StoreItem
import android.net.Uri
import com.localify.app.domain.scanner.SeenFile
import com.localify.app.domain.scanner.SourceFlags
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import javax.inject.Inject

/**
 * Penerima hasil sumber untuk Library Musik: membandingkan dengan database, mengekstrak metadata item baru atau
 * berubah, menulis lagu/artis/album/artwork, mencocokkan `.lrc`, dan menandai yang hilang (tanpa menghapus).
 * Logikanya dipindah dari `LocalScanRepository` tanpa mengubah perilaku, kecuali satu hal: baris yang tidak terlihat
 * ditandai hilang SEBELUM baris baru diperiksa duplikatnya, sehingga file yang dipindah tidak lenyap sementara.
 */
class AudioLibrarySink @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: LocalifyDatabase,
    private val songDao: SongDao,
    private val artistDao: ArtistDao,
    private val albumDao: AlbumDao,
    private val lyricsDao: LyricsDao,
    private val ruleDao: FolderRuleDao,
    private val extractor: MetadataExtractor,
    private val artworkStore: ArtworkStore,
    private val linkDao: VideoSongLinkDao,
    private val overrideDao: com.localify.app.data.local.dao.TagOverrideDao
) {
    private class Prepared(val file: AudioFile, val old: Song?, val metadata: ExtractedMetadata, val moved: Boolean = false)

    suspend fun sync(folderId: Long, walk: WalkResult, onProgress: (Int, Int) -> Unit): ScanResult {
        val files = walk.audio
        val existing = songDao.getByFolder(folderId).associateBy { it.uri }
        val plan = ScanPlanner.plan(
            files.map { SeenFile(it.uri.toString(), it.sizeBytes, it.lastModified) },
            existing.values.map { KnownFile(it.uri, it.sizeBytes, it.lastModified, it.isMissing) }
        )
        val toProcess = plan.toProcess.mapTo(HashSet()) { it.uri }

        // File hilang: hanya ditandai isMissing; baris, playlist, dan favorit tidak dihapus. Dilakukan lebih dulu
        // supaya baris lama yang sudah tidak ada tidak dihitung sebagai pasangan duplikat file yang dipindah.
        val missingIds = plan.missing.mapNotNull { existing[it]?.id }
        missingIds.chunked(MISSING_CHUNK).forEach { songDao.markMissing(it) }

        // Berkas dipindah di dalam pohon SAF: pasangkan baris hilang dengan berkas baru HANYA bila (ukuran, waktu ubah) unik di kedua sisi; baris yang sama dialihkan (id dan data pengguna tetap).
        val gone = (missingIds.mapNotNull { id -> existing.values.firstOrNull { it.id == id } }.map { MoveCandidate(it.id, it.sizeBytes, it.lastModified) } + songDao.getMissingSafRows().map { MoveCandidate(it.id, it.sizeBytes, it.lastModified) }).distinctBy { it.ref }
        val fresh = files.filter { existing[it.uri.toString()] == null }.map { MoveCandidate(it.uri.toString(), it.sizeBytes, it.lastModified) }
        val movedTo: Map<String, String> = MoveMatcher.match(gone, fresh).associate { (id, uri) -> uri to id }
        var relocated = 0
        var added = 0
        var updated = 0
        var duplicates = 0
        var unreadable = 0
        var processed = 0
        var excludedByRules = 0
        val rules = ruleDao.getAll().map { it.toRule() }
        val mergedIds = HashMap<String, String>()
        val now = System.currentTimeMillis()
        onProgress(0, files.size)

        for (chunk in files.chunked(CHUNK_SIZE)) {
            currentCoroutineContext().ensureActive()
            val prepared = ArrayList<Prepared>()
            for (file in chunk) {
                val uriString = file.uri.toString()
                // Incremental: file tidak berubah -> lewati ekstraksi metadata.
                if (uriString !in toProcess) continue
                if (existing[uriString] == null) {
                    // Aturan folder: file BARU di folder yang dikecualikan tidak dimasukkan (hemat ekstraksi metadata).
                    // Baris yang sudah ada dievaluasi ulang oleh FolderRuleApplier setelah pindai.
                    if (rules.isNotEmpty()) {
                        val loc = CanonicalKey.locationFromSafUri(uriString)
                        if (loc != null && FolderRuleMatcher.isExcluded(rules, loc.volume, loc.relativePath, MediaKind.AUDIO)) {
                            excludedByRules++
                            continue
                        }
                    }
                    val movedFromId = movedTo[uriString]
                    if (movedFromId != null) {
                        val oldRow = songDao.getById(movedFromId)
                        if (oldRow != null) {
                            prepared += Prepared(file, oldRow, extractor.extract(file.uri), moved = true)
                            continue
                        }
                    }
                    // Lokasi sama dengan baris yang sudah ada (mis. dari MediaStore)? Satu lagu logis, tanpa ekstraksi ulang.
                    val twin = findTwin(uriString)
                    if (twin != null) {
                        if (twin.merge) mergedIds[uriString] = twin.id else duplicates++
                        continue
                    }
                }
                prepared += Prepared(file, existing[uriString], extractor.extract(file.uri))
            }
            if (prepared.isNotEmpty()) {
                db.withTransaction {
                    for (p in prepared) {
                        val uriString = p.file.uri.toString()
                        val location = CanonicalKey.locationFromSafUri(uriString)
                        val md = TagOverrides.apply(p.metadata, location?.key?.let { overrideDao.get(it) }) // override lokal Tag Editor (D-R18) tidak tertimpa pindai ulang
                        if (!md.readable) unreadable++
                        val id = p.old?.id ?: stableSongId(uriString)
                        val title = md.title ?: titleFromFileName(p.file.displayName)
                        if (p.old == null && songDao.countDuplicates(id, title, md.durationMs, p.file.sizeBytes) > 0) {
                            duplicates++
                            continue
                        }
                        val artistId = md.artist?.let { resolveArtist(it) }
                        val albumArtistId = (md.albumArtist ?: md.artist)?.let { resolveArtist(it) }
                        val albumId = md.album?.let { resolveAlbum(it, albumArtistId, md) }
                        // Upsert menulis SEMUA kolom: nilai lama kolom v3 disalin agar pindai ulang tidak menimpa
                        // isExcluded/mediaStoreId/sourceFlags (risiko R-2); lokasi kanonik dihitung ulang dari URI.
                        songDao.upsert(
                            Song(
                                canonicalKey = location?.key,
                                volumeName = location?.volume,
                                relativePath = location?.relativePath,
                                isExcluded = p.old?.isExcluded ?: false,
                                mediaStoreId = p.old?.mediaStoreId,
                                sourceFlags = (p.old?.sourceFlags ?: 0) or SourceFlags.SAF,
                                id = id,
                                title = title,
                                artistId = artistId,
                                albumId = albumId,
                                folderId = folderId,
                                uri = uriString,
                                mimeType = p.file.mimeType,
                                durationMs = md.durationMs,
                                trackNumber = md.trackNumber,
                                year = md.year,
                                genre = md.genre,
                                sizeBytes = p.file.sizeBytes,
                                lastModified = p.file.lastModified,
                                dateAdded = p.old?.dateAdded ?: now,
                                isMissing = false
                            )
                        )
                        if (p.moved) {
                            val oldKey = p.old?.canonicalKey
                            val newKey = location?.key
                            if (oldKey != null && newKey != null && oldKey != newKey) linkDao.rekeySong(oldKey, newKey)
                            relocated++
                        }
                        if (p.old == null) added++ else updated++
                    }
                }
            }
            processed += chunk.size
            onProgress(processed, files.size)
        }

        val lyricsImported = syncLyrics(files, walk.lyrics, mergedIds)

        return ScanResult(
            filesFound = files.size,
            added = added,
            updated = updated,
            markedMissing = missingIds.size,
            duplicatesSkipped = duplicates,
            unreadableMetadata = unreadable,
            lyricsImported = lyricsImported,
            skippedNoMedia = walk.skippedNoMedia,
            excludedByRules = excludedByRules
        )
    }

    /**
     * Mencocokkan file .lrc (folder & nama dasar sama dengan file audio) lalu menyimpannya.
     * Lirik dari sumber lain (mis. impor manual) tidak ditimpa.
     */
    private suspend fun syncLyrics(files: List<AudioFile>, lrcFiles: List<LrcFile>, mergedIds: Map<String, String>): Int {
        if (lrcFiles.isEmpty()) return 0
        val byKey = lrcFiles.associateBy { it.parentId + "/" + it.baseName }
        var imported = 0
        for (file in files) {
            val lrc = byKey[file.parentId + "/" + titleFromFileName(file.displayName).lowercase()] ?: continue
            // Baris hasil gabungan (lagu yang juga dikenal MediaStore) memakai id barisnya, bukan sha1 URI SAF.
            val songId = mergedIds[file.uri.toString()] ?: stableSongId(file.uri.toString())
            if (songDao.countById(songId) == 0) continue
            val lrcUri = lrc.uri.toString()
            val existing = lyricsDao.get(songId)
            val shouldImport = when {
                existing == null -> true
                existing.sourceUri != lrcUri -> false
                else -> lrc.lastModified > existing.updatedAt
            }
            if (!shouldImport || existing?.origin == "USER_EDITED") continue
            val text = readLrcText(context, lrc.uri) ?: continue
            if (LrcParser.parse(text).lines.isEmpty()) continue
            lyricsDao.upsert(Lyrics(songId, text, lrcUri, origin = "FILE", createdAt = existing?.createdAt?.takeIf { it > 0 } ?: System.currentTimeMillis(), backupLrcText = existing?.takeIf { it.origin == LyricsOrigin.AI_GENERATED }?.lrcText))
            imported++
        }
        return imported
    }

    private class Twin(val id: String, val merge: Boolean)

    /**
     * File SAF baru yang lokasinya (kunci kanonik) sama dengan baris lain:
     * - baris itu belum dikenal SAF (khusus-MediaStore): GABUNG; bit SAF ditambahkan, id dan uri baris tidak berubah;
     * - baris itu sudah dikenal SAF dan belum hilang (akar SAF lain / tumpang tindih): duplikat, dilewati;
     * - baris itu hilang: bukan kembaran (file ditemukan sebagai baris baru seperti biasa).
     */
    private suspend fun findTwin(safUri: String): Twin? {
        val key = CanonicalKey.locationFromSafUri(safUri)?.key ?: return null
        val match = songDao.findByCanonicalKey(key) ?: return null
        if (match.uri == safUri) return null
        if (!SourceFlags.has(match.sourceFlags, SourceFlags.SAF)) {
            songDao.markSeenBySaf(match.id)
            return Twin(match.id, merge = true)
        }
        return if (match.isMissing) null else Twin(match.id, merge = false)
    }

    /**
     * Pindai perangkat lewat MediaStore (SCANNER_DESIGN 4.2). Baris SAF yang cocok hanya diberi mediaStoreId dan flag;
     * lagu yang hanya ada di MediaStore ditambahkan (id = sha1("ck:" + kunci kanonik), folderId kosong).
     * Bila [complete] false tidak ada yang ditandai hilang.
     */
    suspend fun syncMediaStore(items: List<com.localify.app.domain.scanner.DiscoveredMedia>, complete: Boolean, onProgress: (Int, Int) -> Unit): ScanResult {
        val known = songDao.getMergeRows().map { KnownSong(it.id, it.uri, it.canonicalKey, it.mediaStoreId, it.sourceFlags, it.isMissing) }
        val plan = MediaStoreMergePlanner.plan(items.map { StoreItem(it.mediaStoreId ?: -1L, it.uri, it.canonicalKey) }, known, complete)
        val byUri = items.associateBy { it.uri }

        db.withTransaction {
            for (l in plan.link) songDao.linkMediaStore(l.songId, l.mediaStoreId, l.newFlags, l.restore)
            for (d in plan.dropVisibility) songDao.setSourceFlags(d.songId, d.newFlags)
        }
        plan.markMissing.chunked(MISSING_CHUNK).forEach { songDao.markMissing(it) }
        // Rekonsiliasi lokasi: baris yang cocok dengan MediaStore tetapi lokasi/nama/ukurannya berubah (dipindah atau diganti nama oleh aplikasi lain) diperbarui di tempat;
        // id, uri, dan data pengguna tidak berubah; kunci lokasi baru memindahkan data berkunci lokasi. Kunci yang sudah dipakai baris lain dilewati.
        var relocated = 0
        val rowsById = plan.matched.map { it.first }.chunked(MISSING_CHUNK).flatMap { songDao.getLocationRows(it) }.associateBy { it.id }
        for ((rowId, itemUri) in plan.matched) {
            currentCoroutineContext().ensureActive()
            val item = byUri[itemUri] ?: continue
            val row = rowsById[rowId] ?: continue
            val change = LocationRefresh.diff(KnownLocation(row.id, row.volumeName, row.relativePath, row.canonicalKey, row.title, row.sizeBytes, row.lastModified), item) ?: continue
            if (change.newKey != null && songDao.findByCanonicalKey(change.newKey)?.let { it.id != rowId } == true) continue
            db.withTransaction {
                songDao.refreshFromStore(change.id, change.volume, change.relativePath, change.newKey, change.title, change.sizeBytes, change.lastModified)
                if (change.newKey != null && change.oldKey != null) linkDao.rekeySong(change.oldKey, change.newKey)
            }
            relocated++
        }

        val rules = ruleDao.getAll().map { it.toRule() }
        val allToAdd = plan.toAdd
        val toAdd = allToAdd.filter { si ->
            val m = byUri[si.uri]
            m == null || rules.isEmpty() || !FolderRuleMatcher.isExcluded(rules, m)
        }
        val excludedNew = allToAdd.size - toAdd.size
        var added = 0
        var duplicates = 0
        var unreadable = 0
        var processed = 0
        val now = System.currentTimeMillis()
        onProgress(0, toAdd.size)
        for (chunk in toAdd.chunked(CHUNK_SIZE)) {
            currentCoroutineContext().ensureActive()
            val prepared = chunk.mapNotNull { si -> byUri[si.uri]?.let { it to extractor.extract(Uri.parse(it.uri)) } }
            db.withTransaction {
                for ((media, md0) in prepared) {
                    val md = TagOverrides.apply(md0, media.canonicalKey?.let { overrideDao.get(it) })
                    if (!md.readable) unreadable++
                    val id = media.canonicalKey?.let { sha1Hex("ck:$it") } ?: stableSongId(media.uri)
                    val title = md.title ?: titleFromFileName(media.displayName)
                    val duration = if (md.durationMs > 0) md.durationMs else (media.durationMs ?: 0L)
                    if (songDao.countDuplicates(id, title, duration, media.sizeBytes) > 0) {
                        duplicates++
                        continue
                    }
                    val artistId = md.artist?.let { resolveArtist(it) }
                    val albumArtistId = (md.albumArtist ?: md.artist)?.let { resolveArtist(it) }
                    val albumId = md.album?.let { resolveAlbum(it, albumArtistId, md) }
                    songDao.upsert(
                        Song(
                            id = id, title = title, artistId = artistId, albumId = albumId, folderId = null,
                            uri = media.uri, mimeType = media.mimeType, durationMs = duration,
                            trackNumber = md.trackNumber, year = md.year, genre = md.genre,
                            sizeBytes = media.sizeBytes, lastModified = media.modifiedMs, dateAdded = now, isMissing = false,
                            canonicalKey = media.canonicalKey, mediaStoreId = media.mediaStoreId,
                            volumeName = media.volume, relativePath = media.relativePath,
                            sourceFlags = SourceFlags.MEDIASTORE
                        )
                    )
                    added++
                }
            }
            processed += chunk.size
            onProgress(processed, toAdd.size)
        }
        return ScanResult(
            filesFound = items.size,
            added = added,
            markedMissing = plan.markMissing.size,
            duplicatesSkipped = duplicates,
            unreadableMetadata = unreadable,
            excludedByRules = excludedNew,
            updated = relocated,
            restoredIds = plan.link.filter { it.restore }.map { it.songId }
        )
    }

    /**
     * Tag Editor: menyelaraskan baris lagu dengan tag yang baru disimpan (ke file atau lokal), memakai resolveArtist/resolveAlbum yang sama dengan scanner.
     * [fields] = seluruh tag lagu sesudah disimpan. [cover] != null mengganti sampul album; [removeCover] mengosongkannya. Mengembalikan false bila lagu tidak ada.
     */
    suspend fun applyEditedTags(songId: String, fields: Map<com.localify.app.domain.tags.TagField, String>, cover: ByteArray?, removeCover: Boolean, sizeBytes: Long?, lastModified: Long?): Boolean {
        val old = songDao.getById(songId) ?: return false
        db.withTransaction {
            val artist = fields[com.localify.app.domain.tags.TagField.ARTIST]
            val albumArtist = fields[com.localify.app.domain.tags.TagField.ALBUM_ARTIST]
            val artistId = artist?.let { resolveArtist(it) }
            val albumArtistId = (albumArtist ?: artist)?.let { resolveArtist(it) }
            val md = ExtractedMetadata(year = fields[com.localify.app.domain.tags.TagField.YEAR]?.toIntOrNull(), artwork = null)
            val albumId = fields[com.localify.app.domain.tags.TagField.ALBUM]?.let { resolveAlbum(it, albumArtistId, md) }
            if (albumId != null && (cover != null || removeCover)) {
                albumDao.getById(albumId)?.let { album ->
                    val path = cover?.let { artworkStore.save(sha1Hex("${album.title}|${album.albumArtistId}|${sha1Hex(String(cover, Charsets.ISO_8859_1))}"), it, overwrite = true) }
                    albumDao.update(album.copy(artworkPath = path))
                }
            }
            songDao.upsert(
                old.copy(
                    title = fields[com.localify.app.domain.tags.TagField.TITLE] ?: old.title, artistId = artistId, albumId = albumId,
                    trackNumber = fields[com.localify.app.domain.tags.TagField.TRACK]?.toIntOrNull(), year = fields[com.localify.app.domain.tags.TagField.YEAR]?.toIntOrNull(), genre = fields[com.localify.app.domain.tags.TagField.GENRE],
                    sizeBytes = sizeBytes ?: old.sizeBytes, lastModified = lastModified ?: old.lastModified
                )
            )
        }
        return true
    }

    private suspend fun resolveArtist(name: String): Long {
        val normalized = normalizeName(name)
        artistDao.findByNormalizedName(normalized)?.let { return it.id }
        val id = artistDao.insert(Artist(name = name.trim(), normalizedName = normalized))
        return if (id != -1L) id else requireNotNull(artistDao.findByNormalizedName(normalized)).id
    }

    private suspend fun resolveAlbum(title: String, artistId: Long?, md: ExtractedMetadata): Long {
        val clean = title.trim()
        val existing = albumDao.find(clean, artistId)
        if (existing != null && existing.artworkPath != null) return existing.id
        val artworkPath = md.artwork?.let { artworkStore.save(sha1Hex("$clean|$artistId"), it) }
        if (existing == null) {
            return albumDao.insert(Album(title = clean, albumArtistId = artistId, year = md.year, artworkPath = artworkPath))
        }
        if (artworkPath != null) albumDao.update(existing.copy(artworkPath = artworkPath))
        return existing.id
    }

    private companion object {
        const val CHUNK_SIZE = 50
        const val MISSING_CHUNK = 500
    }
}
