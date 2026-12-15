package com.localify.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Playlist Video (Room v11), TERPISAH dari playlists/playlist_songs milik Music Library. [systemKey] != null = playlist bawaan
 * (identitas tetap; tidak bisa dihapus/diganti nama). [coverMode]/[coverPath] = cover khusus (null = ikut gaya global).
 * [sortMode] disimpan per playlist. Sesi: jumlah sesi dimulai dan selesai (persisten).
 */
@Entity(tableName = "video_playlists", indices = [Index(value = ["systemKey"], unique = true)])
data class VideoPlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val systemKey: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val coverMode: String? = null,
    val coverPath: String? = null,
    val sortMode: String? = null,
    @ColumnInfo(defaultValue = "0") val sessionsStarted: Int = 0,
    @ColumnInfo(defaultValue = "0") val sessionsCompleted: Int = 0
)

/**
 * Anggota playlist manual. Mengacu id video permanen sebagai teks (tanpa FK ke videos, sama seperti tabel data pengguna video lain):
 * baris tetap menempel walau video sementara hilang atau dipindah. Satu video boleh ada di banyak playlist; satu kali per playlist.
 */
@Entity(
    tableName = "video_playlist_items",
    primaryKeys = ["playlistId", "videoId"],
    foreignKeys = [ForeignKey(VideoPlaylistEntity::class, ["id"], ["playlistId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["playlistId", "position"]), Index("videoId")]
)
data class VideoPlaylistItemEntity(
    val playlistId: Long,
    val videoId: String,
    val position: Int,
    val addedAt: Long = System.currentTimeMillis()
)

/** Favorit video (satu-satunya sumber untuk playlist Favorit). Tanpa FK: sama seperti riwayat putar video. */
@Entity(tableName = "video_favorites")
data class VideoFavoriteEntity(
    @PrimaryKey val videoId: String,
    val addedAt: Long = System.currentTimeMillis()
)
