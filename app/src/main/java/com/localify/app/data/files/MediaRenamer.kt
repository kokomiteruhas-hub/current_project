package com.localify.app.data.files

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.content.IntentSender
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** Cara berkas diganti namanya, menurut asal URI-nya. */
enum class RenameRoute { SAF, MEDIASTORE, DIRECT, UNSUPPORTED }

/**
 * Mengganti nama berkas di penyimpanan. Berkas dari folder SAF (URI dokumen) diganti lewat DocumentsContract memakai izin folder yang sudah
 * ada; berkas MediaStore murni butuh persetujuan tulis sistem (createWriteRequest, Android 11+) lalu mengubah DISPLAY_NAME.
 */
@Singleton
class MediaRenamer @Inject constructor(@ApplicationContext private val context: Context) {
    private val resolver: ContentResolver get() = context.contentResolver

    fun routeOf(uri: String): RenameRoute = when {
        isDocumentUri(uri) -> RenameRoute.SAF
        uri.startsWith("content://media/") && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> RenameRoute.MEDIASTORE
        else -> RenameRoute.UNSUPPORTED
    }

    val mediaStoreSupported: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

    private fun isDocumentUri(uri: String) = uri.startsWith("content://") && uri.contains("/document/")

    /** Ganti nama dokumen SAF; mengembalikan URI baru (bentuk pohon bila URI lama berbentuk pohon) atau melempar. */
    suspend fun renameSaf(uri: String, newName: String): String = withContext(Dispatchers.IO) {
        val old = Uri.parse(uri)
        val result = DocumentsContract.renameDocument(resolver, old, newName) ?: error("Penyedia berkas menolak ganti nama")
        if (uri.contains("/tree/") && !result.toString().contains("/tree/")) {
            DocumentsContract.buildDocumentUriUsingTree(old, DocumentsContract.getDocumentId(result)).toString()
        } else result.toString()
    }

    /** Lokasi nyata berkas MediaStore sekarang (volume, path relatif) dari MediaStore, atau null bila tak terbaca (Android < 10). */
    suspend fun mediaStoreLocationOf(uri: String): Pair<String?, String?>? = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return@withContext null
        runCatching {
            resolver.query(Uri.parse(uri), arrayOf(MediaStore.MediaColumns.VOLUME_NAME, MediaStore.MediaColumns.RELATIVE_PATH), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) to c.getString(1) else null
            }
        }.getOrNull()
    }

    /** Nama berkas sekarang (DISPLAY_NAME), atau null bila tak terbaca. */
    suspend fun displayNameOf(uri: String): String? = withContext(Dispatchers.IO) {
        runCatching { resolver.query(Uri.parse(uri), arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null } }.getOrNull()
    }

    /** URI dokumen SAF (bentuk pohon) setelah berkas diganti namanya di penyimpanan. */
    fun newSafUri(oldUri: String, newName: String): String {
        val old = Uri.parse(oldUri)
        val newDocId = com.localify.app.domain.files.FileNameRules.renamedDocumentId(DocumentsContract.getDocumentId(old), newName)
        return DocumentsContract.buildDocumentUriUsingTree(old, newDocId).toString()
    }

    /** Path berkas bila bisa ditentukan: dari document ID SAF, atau kolom DATA MediaStore. */
    suspend fun pathOf(uri: String): String? = withContext(Dispatchers.IO) {
        if (uri.startsWith("file://")) return@withContext Uri.parse(uri).path // folder jalur file (Akses semua berkas): URI sudah memuat jalur
        if (isDocumentUri(uri)) return@withContext runCatching { com.localify.app.domain.files.StoragePaths.fromDocumentId(DocumentsContract.getDocumentId(Uri.parse(uri))) }.getOrNull()
        runCatching { resolver.query(Uri.parse(uri), arrayOf(MediaStore.MediaColumns.DATA), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null } }.getOrNull()
    }

    /** Ganti nama langsung di sistem berkas (butuh akses semua berkas), lalu minta MediaStore memindai nama lama dan baru. Melempar bila gagal. */
    suspend fun renameDirect(path: String, newName: String) = withContext(Dispatchers.IO) {
        val src = java.io.File(path)
        val dst = java.io.File(src.parentFile, newName)
        check(src.isFile) { "berkas sumber tidak ada" }
        check(!dst.exists() || dst.absolutePath.equals(src.absolutePath, ignoreCase = true) && dst.name != src.name) { "nama sudah dipakai" }
        check(src.renameTo(dst)) { "renameTo gagal" }
        android.media.MediaScannerConnection.scanFile(context, arrayOf(src.absolutePath, dst.absolutePath), null, null)
    }

    /** Permintaan persetujuan tulis sistem untuk berkas MediaStore. */
    fun writeRequest(uri: String): IntentSender? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) MediaStore.createWriteRequest(resolver, listOf(Uri.parse(uri))).intentSender else null

    /** Setelah disetujui: ubah nama tampilan baris MediaStore (URI tetap sama). */
    suspend fun applyMediaStoreName(uri: String, newName: String): Boolean = withContext(Dispatchers.IO) {
        runCatching { resolver.update(Uri.parse(uri), ContentValues().apply { put(MediaStore.MediaColumns.DISPLAY_NAME, newName) }, null, null) > 0 }.getOrDefault(false)
    }
}
