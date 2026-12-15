package com.localify.app.data.feed

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import com.localify.app.data.files.StorageAccess
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** Indeks ringan satu foto: hanya id dan lokasi (untuk aturan folder); isi foto tidak dibaca di sini. */
data class FeedPhotoRow(val id: Long, val volume: String?, val relativePath: String?, val dateAdded: Long, val width: Int = 0, val height: Int = 0)

/**
 * Sumber foto Community Post lewat MediaStore (tanpa database dan pemindai kedua). MediaStore sendiri tidak menyertakan folder ber-.nomedia.
 * Hanya id dan lokasi yang dibaca; foto yang terlalu kecil (ikon, thumbnail) dilewati. Foto tidak pernah diunggah.
 */
@Singleton
class FeedPhotoSource @Inject constructor(@ApplicationContext private val context: Context) {
    /** Izin baca foto: READ_MEDIA_IMAGES (Android 13+), READ_EXTERNAL_STORAGE (lebih lama), atau akses semua berkas. */
    fun hasPermission(): Boolean {
        if (StorageAccess.hasAllFiles()) return true
        val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.READ_MEDIA_IMAGES else Manifest.permission.READ_EXTERNAL_STORAGE
        return ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
    }

    suspend fun index(): List<FeedPhotoRow> = withContext(Dispatchers.IO) {
        if (!hasPermission()) return@withContext emptyList()
        val out = ArrayList<FeedPhotoRow>()
        val q29 = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
        val projection = buildList {
            add(MediaStore.Images.Media._ID); add(MediaStore.Images.Media.DATE_ADDED)
            add(MediaStore.Images.Media.WIDTH); add(MediaStore.Images.Media.HEIGHT); add(MediaStore.Images.Media.ORIENTATION)
            if (q29) { add(MediaStore.Images.Media.RELATIVE_PATH); add(MediaStore.Images.Media.VOLUME_NAME) }
        }.toTypedArray()
        val sel = "${MediaStore.Images.Media.WIDTH} >= ? AND ${MediaStore.Images.Media.HEIGHT} >= ?"
        runCatching {
            context.contentResolver.query(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, projection, sel, arrayOf(MIN_SIDE.toString(), MIN_SIDE.toString()), "${MediaStore.Images.Media.DATE_ADDED} DESC")?.use { c ->
                val iId = c.getColumnIndexOrThrow(MediaStore.Images.Media._ID); val iDate = c.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
                val iW = c.getColumnIndexOrThrow(MediaStore.Images.Media.WIDTH); val iH = c.getColumnIndexOrThrow(MediaStore.Images.Media.HEIGHT)
                val iOri = c.getColumnIndexOrThrow(MediaStore.Images.Media.ORIENTATION)
                val iPath = if (q29) c.getColumnIndexOrThrow(MediaStore.Images.Media.RELATIVE_PATH) else -1
                val iVol = if (q29) c.getColumnIndexOrThrow(MediaStore.Images.Media.VOLUME_NAME) else -1
                while (c.moveToNext() && out.size < MAX_INDEX) {
                    // Orientasi EXIF 90/270: sisi ditukar supaya rasio tampil sesuai foto yang dilihat pengguna.
                    val swap = c.getInt(iOri).let { it == 90 || it == 270 }
                    val w = c.getInt(iW); val h = c.getInt(iH)
                    out += FeedPhotoRow(c.getLong(iId), if (iVol >= 0) c.getString(iVol) else null, if (iPath >= 0) c.getString(iPath) else null, c.getLong(iDate), if (swap) h else w, if (swap) w else h)
                }
            }
        }
        out
    }

    fun uriOf(id: Long): Uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)

    /**
     * Folder yang berisi foto yang didukung (sama dengan syarat indeks: sisi >= [MIN_SIDE]) beserta jumlahnya, untuk layar izin folder foto.
     * MediaStore sudah mengecualikan folder ber-.nomedia. Hanya (volume, path, jumlah); tanpa memuat berkas.
     */
    suspend fun knownDirs(): List<com.localify.app.domain.repository.KnownDir> = withContext(Dispatchers.IO) {
        if (!hasPermission() || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return@withContext emptyList()
        val counts = LinkedHashMap<String, Int>()
        val vols = HashMap<String, String>()
        runCatching {
            context.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI, arrayOf(MediaStore.Images.Media.VOLUME_NAME, MediaStore.Images.Media.RELATIVE_PATH),
                "${MediaStore.Images.Media.WIDTH} >= ? AND ${MediaStore.Images.Media.HEIGHT} >= ?", arrayOf(MIN_SIDE.toString(), MIN_SIDE.toString()), null
            )?.use { c ->
                val iV = c.getColumnIndexOrThrow(MediaStore.Images.Media.VOLUME_NAME); val iP = c.getColumnIndexOrThrow(MediaStore.Images.Media.RELATIVE_PATH)
                while (c.moveToNext()) {
                    val path = c.getString(iP)?.trim('/') ?: continue
                    val vol = com.localify.app.domain.scanner.CanonicalKey.normalizeVolume(c.getString(iV)) ?: continue
                    val k = "$vol|$path"
                    counts[k] = (counts[k] ?: 0) + 1; vols[k] = vol
                }
            }
        }
        counts.map { (k, n) -> com.localify.app.domain.repository.KnownDir(vols.getValue(k), k.substringAfter('|'), n) }
    }

    private companion object {
        const val MIN_SIDE = 480
        const val MAX_INDEX = 20_000
    }
}
