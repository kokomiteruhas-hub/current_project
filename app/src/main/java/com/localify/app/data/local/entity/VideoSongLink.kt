package com.localify.app.data.local.entity

import androidx.room.Entity

/**
 * Tautan video dengan lagu (Room v8, Phase 9.5), dipakai agar lirik lagu tampil sebagai subtitle video. Mengacu lewat kunci
 * kanonik (atau id bila belum ada), BUKAN FK (sama seperti subtitle, D-R29). [status] "linked" = dikonfirmasi pengguna,
 * "rejected" = usulan ditolak (tidak diusulkan lagi). Satu video punya paling banyak satu "linked".
 */
@Entity(tableName = "video_song_links", primaryKeys = ["videoKey", "songKey"])
data class VideoSongLink(
    val videoKey: String,
    val songKey: String,
    val status: String,
    val createdAt: Long = System.currentTimeMillis()
)
