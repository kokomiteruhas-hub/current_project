package com.localify.app.data.local.dao

data class AlbumRow(
    val id: Long,
    val title: String,
    val artistName: String?,
    val year: Int?,
    val artworkPath: String?,
    val trackCount: Int
)

data class ArtistRow(
    val id: Long,
    val name: String,
    val trackCount: Int,
    val albumCount: Int,
    val artworkPath: String?
)

data class GenreRow(val name: String, val trackCount: Int)

data class FolderRow(
    val id: Long,
    val displayName: String,
    val lastScannedAt: Long?,
    val trackCount: Int
)

data class RadioCandidateRow(
    val id: String,
    val artistId: Long?,
    val albumId: Long?,
    val genre: String?,
    val year: Int?
)

data class PlayCountRow(val name: String, val plays: Int)

data class PlayStatRow(val songId: String, val plays: Int, val lastPlayedAt: Long)
