package com.localify.app.data.theme

import com.localify.app.domain.theme.WallpaperLogic
import java.io.File

/**
 * Pembersihan berkas wallpaper yatim yang AMAN (bugfix perlindungan data). Hanya menghapus berkas yang [WallpaperLogic.safeOrphans] izinkan: tidak ada penghapusan bila
 * indeks tidak tepercaya atau kosong padahal folder berisi gambar. Semua kegagalan I/O ditelan per berkas dan tidak pernah memperluas penghapusan.
 */
internal object WallpaperMaintenance {
    /** Kembalian = nama berkas yang benar-benar terhapus. [delete] dapat diganti di tes. */
    fun cleanOrphans(dir: File, indexIds: Set<String>, trusted: Boolean, delete: (File) -> Boolean = { it.delete() }): List<String> {
        val names = runCatching { dir.list()?.toList() }.getOrNull().orEmpty()
        val targets = WallpaperLogic.safeOrphans(names, indexIds, trusted)
        val removed = ArrayList<String>()
        for (n in targets) if (runCatching { delete(File(dir, n)) }.getOrDefault(false)) removed += n
        // sisa berkas sementara tidak pernah dipakai (aman dibuang walau indeks tidak tepercaya)
        names.filter { it.endsWith(".tmp") }.forEach { runCatching { delete(File(dir, it)) } }
        return removed
    }

    /**
     * Rekonsiliasi penuh: pangkas entri indeks yang berkasnya hilang, lalu hapus berkas yatim. Lewati SEMUANYA bila indeks tidak tepercaya ([ThemeRepository.indexTrusted] false:
     * pembacaan gagal atau korup). Kegagalan di tengah jalan ditelan tanpa memperluas penghapusan.
     */
    suspend fun reconcile(repository: ThemeRepository, dir: File): List<String> {
        if (!repository.indexTrusted.value) return emptyList()
        runCatching { repository.pruneMissingWallpapers { id -> File(dir, "$id.webp").isFile } }
        // Indeks yang dipakai untuk menentukan yatim dibaca ulang dari penyimpanan terkini (bukan tangkapan lama), dan harus tetap tepercaya.
        val ids = repository.wallpapers.value.mapTo(HashSet()) { it.id }
        return cleanOrphans(dir, ids, repository.indexTrusted.value)
    }
}
