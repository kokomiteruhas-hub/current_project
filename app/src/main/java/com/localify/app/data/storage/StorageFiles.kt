package com.localify.app.data.storage

import com.localify.app.domain.storage.StorageUsage
import java.io.File

/**
 * Mengukur dan membersihkan penyimpanan aplikasi (hanya java.io.File, tanpa Android: dites dengan folder sementara).
 *
 * ATURAN KEAMANAN: penghapusan HANYA terjadi di bawah [cacheDir]. [filesDir], [databasesDir], dan folder lain tidak pernah dihapus dari sini. Di cacheDir, folder `tag_work`
 * (kerja sementara penulis tag) dan berkas yang diubah dalam [MIN_AGE_MS] terakhir (mungkin sedang dipakai) tidak disentuh oleh pembersihan cache sementara.
 */
class StorageFiles(private val cacheDir: File, private val filesDir: File, private val databasesDir: File?) {

    fun measure(): StorageUsage {
        val thumbs = size(File(cacheDir, THUMB_DIR))
        val artwork = size(File(filesDir, ARTWORK_DIR))
        val wallpapers = size(File(filesDir, WALLPAPER_DIR))
        return StorageUsage(
            videoThumbs = thumbs, songArtwork = artwork, wallpapers = wallpapers,
            cacheOther = (size(cacheDir) - thumbs).coerceAtLeast(0L),
            filesOther = (size(filesDir) - artwork - wallpapers).coerceAtLeast(0L),
            database = databasesDir?.let { size(it) } ?: 0L
        )
    }

    /** Menghapus semua thumbnail video (dibuat ulang saat dibutuhkan). Mengembalikan byte yang dibebaskan. */
    fun clearVideoThumbs(): Long = deleteFilesIn(File(cacheDir, THUMB_DIR), skipRecent = false, nowMs = 0L)

    /** Menghapus cache sementara selain thumbnail dan `tag_work`, serta berkas yang baru diubah. Mengembalikan byte yang dibebaskan. */
    fun clearOtherCache(nowMs: Long): Long {
        var freed = 0L
        cacheDir.listFiles()?.forEach { child ->
            if (child.name == THUMB_DIR || child.name == TAG_WORK_DIR) return@forEach
            freed += if (child.isDirectory) deleteFilesIn(child, skipRecent = true, nowMs = nowMs) else deleteIfOld(child, nowMs)
        }
        return freed
    }

    private fun deleteIfOld(f: File, nowMs: Long): Long {
        if (nowMs - f.lastModified() < MIN_AGE_MS) return 0L
        val len = f.length()
        return if (f.delete()) len else 0L
    }

    private fun deleteFilesIn(dir: File, skipRecent: Boolean, nowMs: Long): Long {
        var freed = 0L
        dir.listFiles()?.forEach { f ->
            freed += if (f.isDirectory) deleteFilesIn(f, skipRecent, nowMs).also { f.delete() } // folder kosong ikut hilang bila bisa
            else if (skipRecent) deleteIfOld(f, nowMs) else f.length().let { len -> if (f.delete()) len else 0L }
        }
        return freed
    }

    private fun size(f: File): Long = when {
        !f.exists() -> 0L
        f.isFile -> f.length()
        else -> f.listFiles()?.sumOf { size(it) } ?: 0L
    }

    companion object {
        const val THUMB_DIR = "video_thumbs"
        const val ARTWORK_DIR = "artwork"
        const val WALLPAPER_DIR = "wallpapers"
        const val TAG_WORK_DIR = "tag_work"
        const val MIN_AGE_MS = 60_000L
    }
}
