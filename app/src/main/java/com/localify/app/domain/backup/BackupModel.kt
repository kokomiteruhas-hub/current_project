package com.localify.app.domain.backup

/**
 * Model Backup & Restore JSON sederhana (Phase 10.6). Murni (tanpa Android) supaya dapat dites JVM.
 * Cakupan: Playlist, Favorit, Riwayat, Statistik, Bookmark Video, Pengaturan aplikasi. Lirik, subtitle, Folder Rules, tema, wallpaper,
 * file media, dan model AI TIDAK termasuk.
 */
const val BACKUP_FORMAT = "localify-backup"
const val BACKUP_VERSION = 1

/**
 * Rujukan ke lagu/video yang tidak bergantung pada id internal (id berbeda tiap instalasi). Dicocokkan lewat [key] (canonicalKey) lebih dulu,
 * lalu [uri] persis sama. Kecocokan nama file saja TIDAK pernah dipakai sebagai bukti file yang sama.
 */
data class MediaRef(val key: String?, val uri: String?) {
    val valid: Boolean get() = !key.isNullOrEmpty() || !uri.isNullOrEmpty()
}

data class BackupFavorite(val ref: MediaRef, val addedAt: Long)
data class BackupHistoryEntry(val ref: MediaRef, val playedAt: Long)
/** Satu baris History (halaman History): [type] MUSIC/VIDEO, [day] = epoch day lokal saat diputar. Tanpa id internal dan tanpa jalur gambar. */
data class BackupWatchEntry(
    val type: String, val ref: MediaRef, val isShorts: Boolean, val day: Long, val playedAt: Long, val title: String, val subtitle: String?,
    /** Jumlah putar pada [day]; opsional di JSON (backup lama = 1). */
    val plays: Int = 1
)
data class BackupPlaylist(val name: String, val createdAt: Long, val items: List<MediaRef>)
data class BackupVideoPlaylist(
    val name: String, val systemKey: String?, val createdAt: Long, val sortMode: String?,
    val sessionsStarted: Int, val sessionsCompleted: Int, val items: List<MediaRef>
)
/** Statistik per video (jumlah putar, terakhir diputar, posisi lanjut). */
data class BackupVideoStat(val ref: MediaRef, val playCount: Int, val lastPlayedAt: Long, val lastPositionMs: Long)
/** [videoKey] = identitas bookmark yang sudah dipakai Localify (canonicalKey video, atau id bila tidak ada). Tidak bergantung pada FK. */
data class BackupBookmark(val videoKey: String, val positionMs: Long, val name: String, val createdAt: Long)

data class BackupData(
    val createdAt: Long,
    val songFavorites: List<BackupFavorite> = emptyList(),
    val playlists: List<BackupPlaylist> = emptyList(),
    val songHistory: List<BackupHistoryEntry> = emptyList(),
    val videoFavorites: List<BackupFavorite> = emptyList(),
    val videoPlaylists: List<BackupVideoPlaylist> = emptyList(),
    val videoHistory: List<BackupHistoryEntry> = emptyList(),
    val videoStats: List<BackupVideoStat> = emptyList(),
    val bookmarks: List<BackupBookmark> = emptyList(),
    val settings: Map<String, String> = emptyMap(),
    /** Opsional (tambahan setelah format 1 awal; backup lama tanpa bagian ini tetap valid). */
    val watchHistory: List<BackupWatchEntry> = emptyList(),
    /** Jumlah pengaturan di file yang diabaikan karena di luar cakupan (hanya informasi saat decode). */
    val ignoredSettings: Int = 0
)

/** Ringkasan hasil Restore (Merge): yang ditambahkan, dilewati, dan yang tidak dapat dipetakan. */
data class RestoreSummary(
    val songFavorites: Int, val playlists: Int, val playlistItems: Int, val songHistory: Int,
    val videoFavorites: Int, val videoPlaylists: Int, val videoPlaylistItems: Int, val videoHistory: Int,
    val videoStats: Int, val bookmarks: Int, val settings: Int,
    /** Item musik/video yang medianya tidak ditemukan di perangkat ini (dilewati; tetap ada di file backup). */
    val missingMedia: Int,
    /** Entri yang sudah ada sehingga tidak ditambahkan lagi. */
    val duplicates: Int,
    /** Bookmark yang dipulihkan tetapi videonya belum ditemukan (tidak tersedia sampai videonya muncul; tidak dihapus). */
    val unavailableBookmarks: Int,
    /** Baris History baru (satu per jenis/media/hari). */
    val watchHistory: Int = 0
)

/** Pengaturan aplikasi mana yang boleh masuk backup (tabel app_settings memuat juga preferensi lirik/subtitle/AI yang dikecualikan). */
object BackupSettings {
    private val excludedPrefixes = listOf("lyrics_", "ai_", "subtitle_", "video_subtitle_", "karaoke_", "backup_")
    private val excludedKeys = setOf(
        "reco_notif_used_songs", "reco_notif_used_videos", "vpl_active_session", "home_featured_history", "featured_blocked_folders"
    )
    const val MAX_KEY = 128
    const val MAX_VALUE = 16_384

    /** Kunci per-media (memuat ':' dan id internal), keadaan sementara, dan preferensi lirik/subtitle/AI dikecualikan. */
    fun isAllowed(key: String): Boolean =
        key.isNotEmpty() && key.length <= MAX_KEY && ':' !in key && key !in excludedKeys && excludedPrefixes.none { key.startsWith(it) }
}
