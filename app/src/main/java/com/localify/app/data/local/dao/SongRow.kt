package com.localify.app.data.local.dao

/** Proyeksi hasil JOIN songs + artists + albums. */
data class SongRow(
    val id: String,
    val title: String,
    val artistName: String?,
    val albumTitle: String?,
    val uri: String,
    val durationMs: Long,
    val isMissing: Boolean,
    val dateAdded: Long,
    val artworkPath: String?,
    val albumId: Long?,
    val artistId: Long?,
    val folderId: Long? = null,
    val sizeBytes: Long = 0L,
    val year: Int? = null,
    val lastModified: Long = 0L,
    val mimeType: String? = null,
    val volumeName: String? = null,
    val relativePath: String? = null
)

/** Baris ringan kolam lagu header Home: hanya yang dibutuhkan untuk menyaring (bukan seluruh kolom lagu). */
data class FeaturedSongRow(val id: String, val artworkPath: String, val folderId: Long?)

/** Baris indeks ringan Media Feed untuk lagu. */
data class FeedSongRow(val id: String, val hasAlbum: Boolean, val dateAdded: Long, val folderId: Long?)
