package com.localify.app.data.tags

import android.content.ContentResolver
import android.content.Context
import android.content.IntentSender
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.MediaStore
import com.localify.app.data.files.MediaRenamer
import com.localify.app.data.files.RenameRoute
import com.localify.app.data.local.dao.AlbumDao
import com.localify.app.data.local.dao.ArtistDao
import com.localify.app.data.local.dao.SongDao
import com.localify.app.data.local.dao.TagOverrideDao
import com.localify.app.data.local.entity.TagOverrideEntity
import com.localify.app.data.scanner.AudioLibrarySink
import com.localify.app.domain.tags.CoverEdit
import com.localify.app.domain.tags.SafeTagWriter
import com.localify.app.domain.tags.TagEdit
import com.localify.app.domain.tags.TagField
import com.localify.app.domain.tags.TagFormats
import com.localify.app.domain.tags.TagTarget
import com.localify.app.domain.tags.UnsupportedTagFileException
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import javax.inject.Inject
import javax.inject.Singleton

/** Keadaan lagu yang dimuat untuk editor. [fileFields] = tag DI DALAM FILE (null bila file tidak dapat diedit; alasannya di [fileMessage]). */
class TagSong(
    val id: String, val uri: String, val canonicalKey: String?, val displayFields: Map<TagField, String>,
    val fileFields: Map<TagField, String>?, val fileFormat: String?, val fileMessage: String?,
    val fileCover: ByteArray?, val albumArtworkPath: String?, val durationMs: Long, val route: RenameRoute
)

/** URI (SAF dokumen atau MediaStore) sebagai [TagTarget]. Menulis memakai mode "wt" (potong lalu tulis); keamanan dijamin oleh [SafeTagWriter], bukan oleh provider. */
private class UriTarget(private val resolver: ContentResolver, private val uri: Uri) : TagTarget {
    override fun openRead(): InputStream = resolver.openInputStream(uri) ?: throw IOException("tidak dapat dibuka")
    override fun openWrite(): OutputStream = resolver.openOutputStream(uri, "wt") ?: throw IOException("tidak dapat dibuka untuk menulis")
    /** Mode "rw" tidak memotong berkas; hanya menguji izin tulis. */
    override fun canWrite(): Boolean = try { resolver.openFileDescriptor(uri, "rw")?.use { true } ?: false } catch (e: Exception) { false }
}

@Singleton
class TagEditorRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val songDao: SongDao,
    private val artistDao: ArtistDao,
    private val albumDao: AlbumDao,
    private val overrideDao: TagOverrideDao,
    private val sink: AudioLibrarySink,
    private val renamer: MediaRenamer
) {
    private val writer by lazy { SafeTagWriter(File(context.cacheDir, "tag_work"), File(context.filesDir, "tag_backups")) }

    sealed interface SaveResult {
        class Saved(val message: String) : SaveResult
        class Failed(val message: String) : SaveResult
        /** MediaStore butuh persetujuan tulis sistem; ulangi simpan setelah disetujui. */
        class NeedsWriteGrant(val sender: IntentSender) : SaveResult
    }

    suspend fun load(songId: String): TagSong? = withContext(Dispatchers.IO) {
        val s = songDao.getById(songId) ?: return@withContext null
        val artist = s.artistId?.let { artistDao.getById(it)?.name }
        val album = s.albumId?.let { albumDao.getById(it) }
        val albumArtist = album?.albumArtistId?.let { artistDao.getById(it)?.name }
        val display = LinkedHashMap<TagField, String>().apply {
            put(TagField.TITLE, s.title)
            artist?.let { put(TagField.ARTIST, it) }; album?.let { put(TagField.ALBUM, it.title) }; albumArtist?.let { put(TagField.ALBUM_ARTIST, it) }
            s.genre?.takeIf { it.isNotBlank() }?.let { put(TagField.GENRE, it) }
            s.year?.let { put(TagField.YEAR, it.toString()) }; s.trackNumber?.let { put(TagField.TRACK, it.toString()) }
        }
        val route = renamer.routeOf(s.uri)
        var fileFields: Map<TagField, String>? = null; var fmt: String? = null; var msg: String? = null; var cover: ByteArray? = null
        if (route == RenameRoute.UNSUPPORTED || route == RenameRoute.DIRECT) {
            msg = "Lokasi berkas ini tidak mendukung penulisan tag."
        } else try {
            val head = ByteArray(16)
            val n = context.contentResolver.openInputStream(Uri.parse(s.uri))?.use { it.read(head) } ?: -1
            val codec = if (n > 0) TagFormats.detect(head, n) else null
            if (codec == null) msg = "Format berkas ini belum didukung untuk Simpan ke File (hanya MP3 dan FLAC)."
            else {
                val r = context.contentResolver.openInputStream(Uri.parse(s.uri))!!.buffered().use { codec.read(it) }
                fileFields = r.fields; fmt = codec.format.label; cover = r.cover
            }
        } catch (e: UnsupportedTagFileException) { msg = e.message } catch (e: Exception) { msg = "Berkas tidak dapat dibaca." }
        TagSong(s.id, s.uri, s.canonicalKey, display, fileFields, fmt, msg, cover, album?.artworkPath, s.durationMs, route)
    }

    /** Menulis [edit] ke file asli lewat [SafeTagWriter], lalu menyelaraskan database. Tidak melaporkan berhasil sebelum hasil terbaca ulang dari file. */
    suspend fun saveToFile(song: TagSong, edit: TagEdit): SaveResult = withContext(Dispatchers.IO) {
        val uri = Uri.parse(song.uri)
        val target = UriTarget(context.contentResolver, uri)
        if (!target.canWrite()) {
            val sender = if (song.route == RenameRoute.MEDIASTORE) renamer.writeRequest(song.uri) else null
            return@withContext if (sender != null) SaveResult.NeedsWriteGrant(sender)
            else SaveResult.Failed("Tidak ada izin menulis ke berkas ini. Beri izin folder (Pengaturan → izin folder) lalu coba lagi.")
        }
        val outcome = writer.write(target, edit) { file -> validatePlayable(file, song.durationMs) }
        when (outcome) {
            is SafeTagWriter.Outcome.Saved -> {
                val (size, modified) = fileStat(uri, song.route)
                val removeCover = edit.cover is CoverEdit.Remove
                val newCover = (edit.cover as? CoverEdit.Replace)?.image?.bytes
                val synced = runCatching {
                    sink.applyEditedTags(song.id, outcome.fields, newCover, removeCover, size ?: outcome.sizeBytes, modified)
                    song.canonicalKey?.let { overrideDao.delete(it) }   // file kini sumber kebenaran; override lokal lama dilepas
                }.isSuccess
                SaveResult.Saved(if (synced) "Tag tersimpan ke file (${outcome.format.label})." else "Tag tersimpan ke file, tetapi tampilan belum diperbarui; pindai ulang pustaka.")
            }
            is SafeTagWriter.Outcome.Rejected -> SaveResult.Failed(outcome.reason)
            is SafeTagWriter.Outcome.FailedRestored -> SaveResult.Failed(outcome.reason)
            is SafeTagWriter.Outcome.FailedNotRestored -> SaveResult.Failed("${outcome.reason} Salinan asli aman di: ${outcome.backup.absolutePath}")
        }
    }

    /** Simpan Lokal: hanya override di database Localify (file TIDAK diubah). [changes] = field yang berbeda; "" = kosongkan. */
    suspend fun saveLocally(song: TagSong, changes: Map<TagField, String>, allFields: Map<TagField, String>, cover: CoverEdit = CoverEdit.Keep): SaveResult = withContext(Dispatchers.IO) {
        val newCover = (cover as? CoverEdit.Replace)?.image?.bytes
        if (cover is CoverEdit.Remove) return@withContext SaveResult.Failed("Hapus sampul hanya tersedia lewat Simpan ke File.")
        if (changes.isEmpty() && newCover == null) return@withContext SaveResult.Failed("Tidak ada perubahan.")
        // Sampul lokal = sampul ALBUM di database Localify (file musik tidak disentuh); tanpa album tidak ada tempat menyimpannya.
        if (newCover != null && allFields[TagField.ALBUM].isNullOrBlank()) return@withContext SaveResult.Failed("Isi kolom Album dulu: sampul disimpan sebagai sampul album.")
        val key = song.canonicalKey
        if (changes.isNotEmpty() && key == null) return@withContext SaveResult.Failed("Identitas lagu tidak tersedia; tidak dapat menyimpan lokal.")
        val synced = try { sink.applyEditedTags(song.id, allFields, newCover, false, null, null) } catch (e: Exception) { false }
        if (!synced) return@withContext SaveResult.Failed("Gagal memperbarui database; tidak ada yang tersimpan.")
        if (changes.isNotEmpty() && key != null) saveOverride(key, changes)
        SaveResult.Saved(if (newCover != null) "Tersimpan di Localify; sampul berlaku untuk seluruh album (file asli tidak diubah)." else "Tersimpan di Localify (file asli tidak diubah).")
    }

    private suspend fun saveOverride(key: String, changes: Map<TagField, String>) {
        val old = overrideDao.get(key)
        fun s(f: TagField, o: String?) = if (changes.containsKey(f)) changes.getValue(f) else o
        fun i(f: TagField, o: Int?) = if (changes.containsKey(f)) (changes.getValue(f).toIntOrNull() ?: 0) else o
        overrideDao.put(
            TagOverrideEntity(
                key, s(TagField.TITLE, old?.title), s(TagField.ARTIST, old?.artist), s(TagField.ALBUM, old?.album), s(TagField.ALBUM_ARTIST, old?.albumArtist),
                s(TagField.GENRE, old?.genre), i(TagField.YEAR, old?.year), i(TagField.TRACK, old?.trackNumber), System.currentTimeMillis()
            )
        )
    }

    private fun validatePlayable(file: File, expectedMs: Long): String? {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(file.absolutePath)
            val d = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                ?: return "Pemutar tidak dapat membaca hasil penulisan; berkas asli tidak diubah."
            if (expectedMs > 0 && Math.abs(d - expectedMs) > maxOf(3_000L, expectedMs / 25)) "Durasi hasil berbeda dari aslinya; berkas asli tidak diubah." else null
        } catch (e: Exception) { "Pemutar tidak dapat membuka hasil penulisan; berkas asli tidak diubah." } finally { runCatching { r.release() } }
    }

    private fun fileStat(uri: Uri, route: RenameRoute): Pair<Long?, Long?> = try {
        val proj = if (route == RenameRoute.SAF) arrayOf(DocumentsContract.Document.COLUMN_SIZE, DocumentsContract.Document.COLUMN_LAST_MODIFIED)
        else arrayOf(MediaStore.MediaColumns.SIZE, MediaStore.MediaColumns.DATE_MODIFIED)
        context.contentResolver.query(uri, proj, null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val size = if (c.isNull(0)) null else c.getLong(0)
                val raw = if (c.isNull(1)) null else c.getLong(1)
                size to (if (route == RenameRoute.SAF) raw else raw?.times(1000))
            } else null to null
        } ?: (null to null)
    } catch (e: Exception) { null to null }
}
