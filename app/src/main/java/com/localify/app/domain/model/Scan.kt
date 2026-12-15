package com.localify.app.domain.model

data class MusicFolder(
    val id: Long,
    val displayName: String,
    val lastScannedAt: Long?,
    val trackCount: Int = 0
)

data class ScanResult(
    val filesFound: Int = 0,
    val added: Int = 0,
    val updated: Int = 0,
    val markedMissing: Int = 0,
    val duplicatesSkipped: Int = 0,
    val unreadableMetadata: Int = 0,
    val lyricsImported: Int = 0,
    /** Folder yang dilewati karena berisi `.nomedia` (laporan transparansi, SCANNER_DESIGN 6.1). */
    val skippedNoMedia: Int = 0,
    /** File baru yang tidak dimasukkan karena cocok aturan folder. */
    val excludedByRules: Int = 0,
    /** Video (Phase 9.1): ditemukan, baru, dan tidak tersedia. */
    val videosFound: Int = 0,
    val videosAdded: Int = 0,
    val videosMissing: Int = 0,
    /** Id baris yang dipulihkan pindai MediaStore (diperiksa lebih dulu oleh validasi fisik); tidak ditampilkan. */
    val restoredIds: List<String> = emptyList()
) {
    operator fun plus(o: ScanResult) = ScanResult(
        filesFound + o.filesFound, added + o.added, updated + o.updated,
        markedMissing + o.markedMissing, duplicatesSkipped + o.duplicatesSkipped,
        unreadableMetadata + o.unreadableMetadata, lyricsImported + o.lyricsImported,
        skippedNoMedia + o.skippedNoMedia, excludedByRules + o.excludedByRules,
        videosFound + o.videosFound, videosAdded + o.videosAdded, videosMissing + o.videosMissing,
        restoredIds + o.restoredIds
    )
}

sealed interface ScanState {
    data object Idle : ScanState
    data class Scanning(val scanned: Int, val total: Int) : ScanState
    data class Finished(val result: ScanResult) : ScanState
    data class Failed(val message: String) : ScanState
}
