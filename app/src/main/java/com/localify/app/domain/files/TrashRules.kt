package com.localify.app.domain.files

/** Jenis media yang bisa dibuang ke Sampah. */
enum class MediaFileKind { AUDIO, VIDEO }

/** Item library yang akan dibuang: [mediaStoreId] null berarti item hanya dikenal lewat folder SAF (tidak punya baris MediaStore). */
class TrashCandidate(val id: String, val mediaStoreId: Long?)

/** Hasil pemilahan: yang bisa dibuang lewat Sampah sistem dan jumlah yang tidak bisa. */
class TrashPlan(val trashable: List<TrashCandidate>, val unsupportedCount: Int) {
    val ids: List<String> get() = trashable.map { it.id }
    val mediaStoreIds: List<Long> get() = trashable.map { it.mediaStoreId!! }
}

/** Aturan murni Sampah (tanpa Android) agar bisa diuji di JVM. */
object TrashRules {
    /** Sampah sistem lewat MediaStore.createTrashRequest butuh Android 11 (API 30). */
    const val MIN_SDK = 30

    fun isSupported(sdk: Int): Boolean = sdk >= MIN_SDK

    fun plan(items: List<TrashCandidate>): TrashPlan {
        val distinct = items.distinctBy { it.id }
        val (ok, bad) = distinct.partition { it.mediaStoreId != null }
        return TrashPlan(ok.distinctBy { it.mediaStoreId }, bad.size)
    }

    /** Teks konfirmasi sebelum dialog sistem. */
    fun confirmText(count: Int, firstName: String?): String =
        if (count == 1 && firstName != null) "Pindahkan \"$firstName\" ke Sampah? Berkas bisa dipulihkan dari layar Sampah selama masih tersimpan di sistem (sekitar 30 hari)."
        else "Pindahkan $count berkas ke Sampah? Berkas bisa dipulihkan dari layar Sampah selama masih tersimpan di sistem (sekitar 30 hari)."

    /** Pesan untuk berkas yang sudah tidak ada di penyimpanan (dihapus lewat aplikasi lain): ditandai tidak tersedia, tidak dikirim ke Sampah sistem. */
    fun goneText(count: Int): String =
        if (count == 1) "Berkas sudah tidak ada di penyimpanan (dihapus dari luar Localify). Ditandai tidak tersedia." else "$count berkas sudah tidak ada di penyimpanan (dihapus dari luar Localify). Ditandai tidak tersedia."

    /** Pesan hasil. */
    fun resultText(movedCount: Int, unsupportedCount: Int): String = when {
        movedCount == 0 && unsupportedCount > 0 -> "Tidak bisa dipindahkan: berkas berasal dari folder yang diberi akses (bukan penyimpanan bersama), jadi tidak punya Sampah."
        unsupportedCount > 0 -> "$movedCount berkas dipindahkan ke Sampah; $unsupportedCount dilewati karena berasal dari folder yang diberi akses."
        movedCount == 1 -> "1 berkas dipindahkan ke Sampah."
        else -> "$movedCount berkas dipindahkan ke Sampah."
    }
}
