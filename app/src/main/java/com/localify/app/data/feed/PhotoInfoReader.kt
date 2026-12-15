package com.localify.app.data.feed

import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Informasi satu foto; kolom null = tidak tersedia (tidak dikarang). Tidak menyalin berkas. */
data class PhotoInfo(
    val name: String?, val mime: String?, val sizeBytes: Long?, val width: Int?, val height: Int?,
    val folder: String?, val takenMs: Long?, val modifiedMs: Long?,
    val cameraMake: String?, val cameraModel: String?, val iso: String?, val aperture: String?, val exposure: String?, val focal: String?
)

/** Membaca metadata foto dari MediaStore (nama, ukuran, resolusi, format, folder, tanggal) dan EXIF (kamera) bila ada. Hanya metadata; isi foto tidak diunggah/disalin. */
object PhotoInfoReader {
    suspend fun read(context: Context, uri: Uri): PhotoInfo = withContext(Dispatchers.IO) {
        var name: String? = null; var mime: String? = null; var size: Long? = null; var w: Int? = null; var h: Int? = null
        var folder: String? = null; var taken: Long? = null; var modified: Long? = null
        val q29 = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
        val proj = buildList {
            add(MediaStore.Images.Media.DISPLAY_NAME); add(MediaStore.Images.Media.MIME_TYPE); add(MediaStore.Images.Media.SIZE)
            add(MediaStore.Images.Media.WIDTH); add(MediaStore.Images.Media.HEIGHT); add(MediaStore.Images.Media.DATE_TAKEN); add(MediaStore.Images.Media.DATE_MODIFIED)
            if (q29) add(MediaStore.Images.Media.RELATIVE_PATH)
        }.toTypedArray()
        runCatching {
            context.contentResolver.query(uri, proj, null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    fun s(col: String) = c.getColumnIndex(col).takeIf { it >= 0 && !c.isNull(it) }?.let { c.getString(it) }
                    fun l(col: String) = c.getColumnIndex(col).takeIf { it >= 0 && !c.isNull(it) }?.let { c.getLong(it) }
                    name = s(MediaStore.Images.Media.DISPLAY_NAME); mime = s(MediaStore.Images.Media.MIME_TYPE); size = l(MediaStore.Images.Media.SIZE)
                    w = l(MediaStore.Images.Media.WIDTH)?.toInt()?.takeIf { it > 0 }; h = l(MediaStore.Images.Media.HEIGHT)?.toInt()?.takeIf { it > 0 }
                    taken = l(MediaStore.Images.Media.DATE_TAKEN)?.takeIf { it > 0 }; modified = l(MediaStore.Images.Media.DATE_MODIFIED)?.takeIf { it > 0 }?.times(1000)
                    folder = s(MediaStore.Images.Media.RELATIVE_PATH)
                }
            }
        }
        var make: String? = null; var model: String? = null; var iso: String? = null; var ap: String? = null; var exp: String? = null; var focal: String? = null
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val ex = android.media.ExifInterface(input)
                make = ex.getAttribute(android.media.ExifInterface.TAG_MAKE)?.trim()?.takeIf { it.isNotEmpty() }
                model = ex.getAttribute(android.media.ExifInterface.TAG_MODEL)?.trim()?.takeIf { it.isNotEmpty() }
                iso = ex.getAttribute(android.media.ExifInterface.TAG_ISO_SPEED_RATINGS)?.takeIf { it.isNotBlank() }
                ap = ex.getAttribute(android.media.ExifInterface.TAG_F_NUMBER)?.takeIf { it.isNotBlank() }
                exp = ex.getAttribute(android.media.ExifInterface.TAG_EXPOSURE_TIME)?.takeIf { it.isNotBlank() }
                focal = ex.getAttribute(android.media.ExifInterface.TAG_FOCAL_LENGTH)?.takeIf { it.isNotBlank() }
                if (w == null || h == null) {
                    val ew = ex.getAttributeInt(android.media.ExifInterface.TAG_IMAGE_WIDTH, 0); val eh = ex.getAttributeInt(android.media.ExifInterface.TAG_IMAGE_LENGTH, 0)
                    if (ew > 0 && eh > 0) { w = ew; h = eh }
                }
            }
        }
        PhotoInfo(name, mime, size, w, h, folder, taken, modified, make, model, iso, ap, exp, focal)
    }

    /** Baris (label, nilai) yang benar-benar tersedia, urut tampil. Murni: dipakai UI dan dites. */
    fun rows(info: PhotoInfo, formatSize: (Long) -> String, formatDate: (Long) -> String): List<Pair<String, String>> = buildList {
        info.name?.let { add("Nama file" to it) }
        if (info.width != null && info.height != null) add("Resolusi" to "${info.width} × ${info.height} px")
        info.mime?.let { add("Format" to it.substringAfter('/').uppercase()) }
        info.sizeBytes?.takeIf { it > 0 }?.let { add("Ukuran" to formatSize(it)) }
        info.folder?.let { add("Folder" to "/" + it.trim('/')) }
        (info.takenMs ?: info.modifiedMs)?.let { add((if (info.takenMs != null) "Tanggal foto" else "Tanggal diubah") to formatDate(it)) }
        val cam = listOfNotNull(info.cameraMake, info.cameraModel).distinct().joinToString(" ")
        if (cam.isNotEmpty()) add("Kamera" to cam)
        info.iso?.let { add("ISO" to it) }
        info.aperture?.let { add("Bukaan" to "f/$it") }
        info.exposure?.let { add("Rana" to "$it dtk") }
        info.focal?.let { add("Panjang fokus" to "$it mm") }
    }
}
