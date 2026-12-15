package com.localify.app.feature.files

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.storage.StorageManager
import android.provider.DocumentsContract
import android.provider.MediaStore
import com.localify.app.domain.files.FolderRef

/**
 * Menentukan folder awal pemilih berkas: folder tempat media yang sedang diputar berada ([of]), atau folder terakhir dibuka per tujuan
 * ([last]/[remember]) untuk berkas non-media (model AI, kamus, folder lirik). Folder terakhir disimpan di SharedPreferences UI.
 */
object MediaFolders {
    private const val PREFS = "localify_ui"

    /** Folder yang memuat media [uri] (file, MediaStore, atau dokumen SAF); null bila tidak dapat ditentukan. */
    fun of(context: Context, uri: String?): FolderRef? {
        if (uri.isNullOrBlank()) return null
        return runCatching {
            val u = Uri.parse(uri)
            when {
                u.scheme == "file" -> u.path?.let { FolderRef.parentOfFilePath(it, volumeRoots(context)) }
                u.scheme == "content" && u.authority == MediaStore.AUTHORITY -> fromMediaStore(context, u)
                u.scheme == "content" && DocumentsContract.isDocumentUri(context, u) -> FolderRef.parentOfDocumentId(DocumentsContract.getDocumentId(u))
                else -> null
            }
        }.getOrNull()
    }

    private fun fromMediaStore(context: Context, u: Uri): FolderRef? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val cols = arrayOf(MediaStore.MediaColumns.RELATIVE_PATH, MediaStore.MediaColumns.VOLUME_NAME)
            context.contentResolver.query(u, cols, null, null, null)?.use { c ->
                if (c.moveToFirst()) FolderRef.fromMediaStore(c.getString(1), c.getString(0))?.let { return it }
            }
        }
        @Suppress("DEPRECATION")
        context.contentResolver.query(u, arrayOf(MediaStore.MediaColumns.DATA), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0)?.let { return FolderRef.parentOfFilePath(it, volumeRoots(context)) }
        }
        return null
    }

    /** id volume ("primary" atau uuid huruf kecil) ke path akar. */
    fun volumeRoots(context: Context): Map<String, String> {
        val out = HashMap<String, String>()
        runCatching {
            val sm = context.getSystemService(Context.STORAGE_SERVICE) as StorageManager
            for (v in sm.storageVolumes) {
                val dir = (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) v.directory else null) ?: continue
                out[volumeId(v.isPrimary, v.uuid)] = dir.absolutePath
            }
        }
        if (out["primary"] == null) @Suppress("DEPRECATION") out["primary"] = Environment.getExternalStorageDirectory().absolutePath
        return out
    }

    fun volumeId(isPrimary: Boolean, uuid: String?): String = if (isPrimary) "primary" else (uuid?.lowercase() ?: "sd")

    fun last(context: Context, key: String): FolderRef? =
        FolderRef.decode(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("picker_last_$key", null))

    fun remember(context: Context, key: String, ref: FolderRef) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("picker_last_$key", ref.encode()).apply()
    }
}
