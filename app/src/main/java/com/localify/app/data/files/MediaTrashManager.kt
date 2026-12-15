package com.localify.app.data.files

import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.content.IntentSender
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import com.localify.app.domain.files.MediaFileKind
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** Satu berkas di Sampah sistem. [expiresAtSec] = detik epoch saat sistem menghapusnya permanen (0 bila tidak diketahui). */
class TrashedFile(val kind: MediaFileKind, val mediaStoreId: Long, val name: String, val sizeBytes: Long, val expiresAtSec: Long, val uri: Uri)

/**
 * Sampah sistem Android (MediaStore, API 30+): memindah, memulihkan, dan menghapus permanen. Setiap perubahan memakai permintaan sistem
 * (createTrashRequest / createDeleteRequest) yang menampilkan dialog persetujuan pengguna; tidak butuh izin tambahan. Hanya membuat IntentSender:
 * pemanggil yang meluncurkannya dan memproses hasilnya.
 */
@Singleton
class MediaTrashManager @Inject constructor(@ApplicationContext private val context: Context) {
    private val resolver: ContentResolver get() = context.contentResolver

    val supported: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

    fun uriOf(kind: MediaFileKind, mediaStoreId: Long): Uri = ContentUris.withAppendedId(collection(kind), mediaStoreId)

    /**
     * Permintaan pindah ke ([trash] true) atau pulihkan dari ([trash] false) Sampah; null bila tidak didukung atau MediaStore menolak
     * (mis. baris MediaStore-nya sudah tidak ada: IllegalArgumentException "Invalid Uri"). Tidak pernah melempar ke pemanggil.
     */
    fun trashRequest(kind: MediaFileKind, mediaStoreIds: List<Long>, trash: Boolean): IntentSender? {
        if (!supported || mediaStoreIds.isEmpty()) return null
        return runCatching { MediaStore.createTrashRequest(resolver, mediaStoreIds.map { uriOf(kind, it) }, trash).intentSender }
            .onFailure { android.util.Log.w("MediaTrashManager", "permintaan Sampah ditolak", it) }.getOrNull()
    }

    /** Permintaan hapus permanen; null bila tidak didukung atau ditolak MediaStore (tidak pernah melempar). */
    fun deleteRequest(kind: MediaFileKind, mediaStoreIds: List<Long>): IntentSender? {
        if (!supported || mediaStoreIds.isEmpty()) return null
        return runCatching { MediaStore.createDeleteRequest(resolver, mediaStoreIds.map { uriOf(kind, it) }).intentSender }
            .onFailure { android.util.Log.w("MediaTrashManager", "permintaan hapus ditolak", it) }.getOrNull()
    }

    /**
     * Apakah baris MediaStore [mediaStoreId] masih ada ([includeTrashed] true = berkas di Sampah dihitung ada). Bila pemeriksaan gagal
     * (izin, penyedia), dianggap ada: keputusan menghapus baris library tidak boleh bersandar pada galat sementara.
     */
    suspend fun exists(kind: MediaFileKind, mediaStoreId: Long, includeTrashed: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        if (!supported) return@withContext true
        runCatching {
            val args = Bundle().apply {
                putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, if (includeTrashed) MediaStore.MATCH_INCLUDE else MediaStore.MATCH_EXCLUDE)
                putString(ContentResolver.QUERY_ARG_SQL_SELECTION, "${MediaStore.MediaColumns._ID} = ?")
                putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, arrayOf(mediaStoreId.toString()))
            }
            resolver.query(collection(kind), arrayOf(MediaStore.MediaColumns._ID), args, null)?.use { it.moveToFirst() }
        }.onFailure { android.util.Log.w("MediaTrashManager", "pemeriksaan keberadaan gagal", it) }.getOrNull() ?: true
    }

    /** Daftar berkas yang sedang ada di Sampah (hanya milik MediaStore yang bisa dibaca aplikasi). */
    suspend fun listTrashed(kind: MediaFileKind): List<TrashedFile> = withContext(Dispatchers.IO) {
        if (!supported) return@withContext emptyList()
        runCatching {
            val args = Bundle().apply {
                putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_ONLY)
                putString(ContentResolver.QUERY_ARG_SQL_SORT_ORDER, "${MediaStore.MediaColumns.DATE_EXPIRES} ASC")
            }
            val projection = arrayOf(
                MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.SIZE, MediaStore.MediaColumns.DATE_EXPIRES
            )
            val out = ArrayList<TrashedFile>()
            resolver.query(collection(kind), projection, args, null)?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getLong(0)
                    out += TrashedFile(kind, id, c.getString(1) ?: "?", c.getLong(2), c.getLong(3), uriOf(kind, id))
                }
            }
            out
        }.getOrElse { android.util.Log.w("MediaTrashManager", "gagal membaca Sampah", it); emptyList() }
    }

    /**
     * Item yang ditemukan lewat folder SAF tidak membawa id MediaStore, padahal berkasnya di penyimpanan bersama dan biasanya ikut terindeks MediaStore.
     * Cari barisnya lewat volume, folder, dan nama berkas (tanpa membedakan huruf besar-kecil); null bila bukan lokasi penyimpanan bersama atau tidak terindeks.
     */
    private suspend fun findIndexedId(kind: MediaFileKind, uri: String): Long? = withContext(Dispatchers.IO) {
        if (!supported) return@withContext null
        val loc = com.localify.app.domain.scanner.CanonicalKey.locationFromSafUri(uri)
        if (loc == null) return@withContext null
        // Android 12+: sistem sendiri memetakan dokumen SAF penyimpanan eksternal ke URI MediaStore, memakai izin folder yang sudah diberikan
        // (tidak butuh izin baca media). Hasil null = berkas belum terindeks MediaStore.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val viaSaf = runCatching {
                val docUri = Uri.parse(uri) // bentuk pohon (tree/.../document/...): izin folder yang diberikan berlaku untuk bentuk ini
                MediaStore.getMediaUri(context, docUri)?.let { ContentUris.parseId(it) }
            }.getOrNull()
            if (viaSaf != null) return@withContext viaSaf
        }
        runCatching {
            val volume = if (loc.volume == com.localify.app.domain.scanner.CanonicalKey.PRIMARY) MediaStore.VOLUME_EXTERNAL_PRIMARY else loc.volume
            val base = when (kind) {
                MediaFileKind.AUDIO -> MediaStore.Audio.Media.getContentUri(volume)
                MediaFileKind.VIDEO -> MediaStore.Video.Media.getContentUri(volume)
            }
            val args = Bundle().apply {
                putString(ContentResolver.QUERY_ARG_SQL_SELECTION, "LOWER(${MediaStore.MediaColumns.RELATIVE_PATH}) = ? AND LOWER(${MediaStore.MediaColumns.DISPLAY_NAME}) = ?")
                putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, arrayOf(loc.relativePath, loc.displayName.lowercase()))
            }
            resolver.query(base, arrayOf(MediaStore.MediaColumns._ID), args, null)?.use { c -> if (c.moveToFirst()) c.getLong(0) else null }
        }.onFailure { android.util.Log.w("MediaTrashManager", "pencarian id MediaStore gagal", it) }.getOrNull()
    }

    /** Seperti [findIndexedId], tetapi berkas yang belum terindeks MediaStore diminta dipindai dulu (mis. baru disalin), lalu id-nya dipakai. */
    suspend fun findMediaStoreId(kind: MediaFileKind, uri: String): Long? {
        findIndexedId(kind, uri)?.let { return it }
        val path = runCatching { com.localify.app.domain.files.StoragePaths.fromDocumentId(android.provider.DocumentsContract.getDocumentId(Uri.parse(uri))) }.getOrNull() ?: return null
        return withContext(Dispatchers.IO) {
            kotlinx.coroutines.withTimeoutOrNull(5_000) {
                kotlinx.coroutines.suspendCancellableCoroutine { cont ->
                    android.media.MediaScannerConnection.scanFile(context, arrayOf(path), null) { _, scanned ->
                        if (cont.isActive) cont.resumeWith(Result.success(scanned?.let { runCatching { ContentUris.parseId(it) }.getOrNull() }))
                    }
                }
            }
        }
    }

    private fun collection(kind: MediaFileKind): Uri = when (kind) {
        MediaFileKind.AUDIO -> MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        MediaFileKind.VIDEO -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
    }
}
