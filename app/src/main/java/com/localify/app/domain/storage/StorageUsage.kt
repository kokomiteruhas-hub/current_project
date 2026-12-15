package com.localify.app.domain.storage

/**
 * Rincian pemakaian penyimpanan Localify (byte). [videoThumbs] dan [cacheOther] ada di cacheDir (aman dihapus, dibuat ulang); [songArtwork], [wallpapers],
 * [filesOther] (sampul playlist, cadangan tag, dll.) ada di filesDir dan dirujuk database/pengaturan, jadi HANYA dilihat. [database] = berkas basis data.
 * "Lainnya" di layar = [cacheOther] + [filesOther] + [database].
 */
data class StorageUsage(
    val videoThumbs: Long = 0L, val songArtwork: Long = 0L, val wallpapers: Long = 0L,
    val cacheOther: Long = 0L, val filesOther: Long = 0L, val database: Long = 0L
) {
    val other: Long get() = cacheOther + filesOther + database
    val total: Long get() = videoThumbs + songArtwork + wallpapers + other

    /** Bagian [bytes] terhadap total (0..1); total 0 = 0. */
    fun fraction(bytes: Long): Float = if (total <= 0L) 0f else (bytes.toFloat() / total).coerceIn(0f, 1f)
}

object StorageFormat {
    /** "0 KB", "12 KB", "128 MB", "1,2 GB": satuan terbesar yang membuat angka >= 1; koma desimal hanya untuk GB. */
    fun bytes(b: Long): String {
        val v = b.coerceAtLeast(0L)
        return when {
            v >= 1_073_741_824L -> String.format(java.util.Locale("id", "ID"), "%.1f GB", v / 1_073_741_824.0)
            v >= 1_048_576L -> String.format(java.util.Locale("id", "ID"), "%.0f MB", v / 1_048_576.0)
            else -> String.format(java.util.Locale("id", "ID"), "%.0f KB", v / 1024.0)
        }
    }
}
