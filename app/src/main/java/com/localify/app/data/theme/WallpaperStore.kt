package com.localify.app.data.theme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import com.localify.app.domain.theme.WallpaperLogic
import com.localify.app.domain.theme.WallpaperMeta
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** Hasil impor wallpaper. Tidak pernah melempar: setiap kegagalan menjadi hasil bertipe dengan pesan untuk pengguna. */
sealed interface WallpaperImportResult {
    data class Success(val meta: WallpaperMeta) : WallpaperImportResult
    object TooMany : WallpaperImportResult
    object NotImage : WallpaperImportResult
    object Corrupt : WallpaperImportResult
    data class Failed(val reason: String) : WallpaperImportResult
}

/** Pesan untuk pengguna dari hasil impor (dipakai Theme Studio dan Gallery). */
fun WallpaperImportResult.userMessage(): String = when (this) {
    is WallpaperImportResult.Success -> "Ditambahkan: ${meta.name}"
    WallpaperImportResult.TooMany -> "Maksimal ${WallpaperLogic.MAX_WALLPAPERS} wallpaper. Hapus salah satu dulu, lalu coba lagi."
    WallpaperImportResult.NotImage -> "Berkas itu bukan gambar."
    WallpaperImportResult.Corrupt -> "Gambar rusak atau formatnya tidak didukung."
    is WallpaperImportResult.Failed -> reason
}

/**
 * Penyimpanan berkas wallpaper di `filesDir/wallpapers/` (privat aplikasi). Impor SELALU membaca sumber (URI Photo Picker/SAF) sekali, memperkecil
 * (sisi terpanjang <= 2048 px, decode berskala tanpa memuat resolusi penuh), menyimpan salinan WebP + thumbnail, lalu selesai: aplikasi tidak lagi bergantung
 * pada URI/izin sumber, dan berkas asli pengguna tidak pernah diubah, dipindah, atau dihapus. Indeks metadata ada di [ThemeRepository] (DataStore).
 */
@Singleton
class WallpaperStore internal constructor(private val context: Context, private val repository: ThemeRepository, private val root: File) {
    @Inject constructor(@ApplicationContext context: Context, repository: ThemeRepository) : this(context, repository, File(context.filesDir, "wallpapers"))

    private val dir: File get() = root.also { it.mkdirs() }

    companion object {
        /** Lokasi berkas untuk pembaca UI (layer latar, Gallery) tanpa memegang store. */
        fun rootDir(context: Context) = File(context.filesDir, "wallpapers")
        fun imageFile(context: Context, id: String) = File(rootDir(context), "$id.webp")
        fun thumbFile(context: Context, id: String) = File(rootDir(context), "$id.t.webp")

        /** Berkas wallpaper dapat dipakai: ada, tidak kosong, dan ukuran gambarnya terbaca (hanya header, tanpa decode piksel). Hasilnya tidak mengubah data apa pun. */
        fun isUsable(context: Context, id: String): Boolean = runCatching {
            val f = imageFile(context, id)
            if (!f.isFile || f.length() <= 0L) return false
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(f.path, o)
            o.outWidth > 0 && o.outHeight > 0
        }.getOrDefault(false)
    }

    fun imageFile(id: String) = File(dir, "$id.webp")
    fun thumbFile(id: String) = File(dir, "$id.t.webp")

    suspend fun import(uri: Uri): WallpaperImportResult = withContext(Dispatchers.IO) {
        try {
            val index = repository.wallpapers.value
            if (!WallpaperLogic.canAdd(index.size)) return@withContext WallpaperImportResult.TooMany
            val cr = context.contentResolver
            val mime = runCatching { cr.getType(uri) }.getOrNull()
            if (mime != null && !mime.startsWith("image/")) return@withContext WallpaperImportResult.NotImage
            // 1) hanya ukuran (tanpa decode piksel)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            // decodeStream mengembalikan null pada mode inJustDecodeBounds (hanya mengisi ukuran), jadi keberhasilan dibuka diperiksa terpisah.
            val opened = cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds); true } ?: false
            if (!opened) return@withContext WallpaperImportResult.Failed("Berkas tidak bisa dibuka.")
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext if (mime == null) WallpaperImportResult.NotImage else WallpaperImportResult.Corrupt
            // 2) decode berskala (sampleSize) lalu skala halus ke batas 2048
            val opts = BitmapFactory.Options().apply { inSampleSize = WallpaperLogic.sampleSize(bounds.outWidth, bounds.outHeight, WallpaperLogic.MAX_SIDE) }
            var bmp = cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return@withContext WallpaperImportResult.Corrupt
            bmp = applyExifOrientation(uri, bmp)
            val (tw, th) = WallpaperLogic.scaledSize(bmp.width, bmp.height)
            if (tw != bmp.width || th != bmp.height) bmp = Bitmap.createScaledBitmap(bmp, tw, th, true).also { /* bitmap lama dilepas GC */ }
            val id = WallpaperLogic.newId(System.currentTimeMillis(), kotlin.random.Random.nextInt())
            val thumbDims = WallpaperLogic.scaledSize(bmp.width, bmp.height, WallpaperLogic.THUMB_SIDE)
            val thumb = Bitmap.createScaledBitmap(bmp, thumbDims.first, thumbDims.second, true)
            val luma = averageLuma(bmp)
            // 3) tulis ke berkas sementara lalu ganti nama (tidak ada berkas setengah jadi)
            val img = imageFile(id); val tmb = thumbFile(id)
            if (!writeWebp(bmp, img, 90) || !writeWebp(thumb, tmb, 80)) { img.delete(); tmb.delete(); return@withContext WallpaperImportResult.Failed("Penyimpanan penuh atau tidak bisa ditulis.") }
            val meta = WallpaperMeta(id, WallpaperLogic.displayName(queryName(uri), index.size + 1), bmp.width, bmp.height, img.length() + tmb.length(), luma, System.currentTimeMillis())
            if (!repository.addWallpaper(meta)) { img.delete(); tmb.delete(); return@withContext WallpaperImportResult.TooMany } // balapan: batas tercapai di antara
            WallpaperImportResult.Success(meta)
        } catch (e: OutOfMemoryError) {
            WallpaperImportResult.Failed("Gambar terlalu besar untuk diproses.")
        } catch (e: SecurityException) {
            WallpaperImportResult.Failed("Tidak ada izin membaca gambar itu.")
        } catch (e: Exception) {
            WallpaperImportResult.Failed("Gagal mengimpor gambar.")
        }
    }

    /** Hapus wallpaper: referensi dilepas dan indeks diperbarui dulu (atomik), baru berkas dihapus. Kembalian = pemakai yang dilepas. */
    suspend fun delete(id: String): List<String> = withContext(Dispatchers.IO) {
        val affected = repository.removeWallpaper(id)
        imageFile(id).delete(); thumbFile(id).delete(); File(dir, "$id.b.webp").delete()
        affected
    }

    /**
     * Rekonsiliasi (dipanggil sekali setelah konfigurasi dimuat): (1) pangkas entri indeks yang berkasnya hilang, (2) hapus berkas yatim. Keduanya DILEWATI bila indeks tidak
     * tepercaya (pembacaan gagal/korup), dan pembersihan berkas juga dilewati bila indeks kosong padahal folder berisi gambar. Tidak pernah menghapus berkas yang masih ada di indeks.
     */
    suspend fun cleanOrphans() = withContext(Dispatchers.IO) {
        WallpaperMaintenance.reconcile(repository, dir)
    }

    private fun queryName(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst() && !c.isNull(0)) c.getString(0) else null }
    }.getOrNull() ?: uri.lastPathSegment

    private fun applyExifOrientation(uri: Uri, bmp: Bitmap): Bitmap {
        val degrees = runCatching {
            context.contentResolver.openInputStream(uri)?.use { s ->
                when (android.media.ExifInterface(s).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, android.media.ExifInterface.ORIENTATION_NORMAL)) {
                    android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90f; android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180f; android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270f; else -> 0f
                }
            }
        }.getOrNull() ?: 0f
        if (degrees == 0f) return bmp
        val m = android.graphics.Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
    }

    private fun averageLuma(bmp: Bitmap): Float {
        val s = Bitmap.createScaledBitmap(bmp, 16, 16, true)
        var sum = 0.0
        for (x in 0 until 16) for (y in 0 until 16) sum += com.localify.app.domain.theme.ThemeColorLogic.luminance(s.getPixel(x, y) or (0xFF shl 24))
        return (sum / 256.0).toFloat().coerceIn(0f, 1f)
    }

    @Suppress("DEPRECATION")
    private fun writeWebp(bmp: Bitmap, file: File, quality: Int): Boolean = runCatching {
        file.outputStream().use { out ->
            val fmt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP
            bmp.compress(fmt, quality, out)
        }
    }.getOrDefault(false)
}
