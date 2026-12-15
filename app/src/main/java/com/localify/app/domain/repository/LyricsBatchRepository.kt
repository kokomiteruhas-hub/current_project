package com.localify.app.domain.repository

import com.localify.app.domain.scanner.BatchMatch

/** Hasil pratinjau impor .lrc massal. [alreadyHaveLyrics] = pasangan yang akan dilewati karena lagunya sudah punya lirik. */
data class BatchPlan(val match: BatchMatch, val alreadyHaveLyrics: Int, val uris: List<String>)

data class BatchResult(val imported: Int, val skippedHasLyrics: Int, val invalid: Int)

/** Pelengkap lirik untuk lagu hasil "Temukan media otomatis" (SCANNER_DESIGN 4.4-B dan 4.4-C). */
interface LyricsBatchRepository {
    /** Folder berisi lagu otomatis yang belum punya akses SAF, untuk panduan "Beri akses lirik". */
    suspend fun foldersNeedingAccess(): List<KnownDir>

    /** Mencocokkan berkas .lrc pilihan pengguna ke lagu. Tidak menyimpan apa pun. */
    suspend fun plan(uris: List<String>): BatchPlan

    /** Menyimpan pasangan yang cocok. Lagu yang sudah punya lirik tidak ditimpa. */
    suspend fun apply(plan: BatchPlan): BatchResult
}
