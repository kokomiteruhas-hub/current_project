package com.localify.app.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Satu putaran video (Room v6), untuk Statistik mendengarkan. Tanpa FK ke videos (sama seperti tabel videos yang tidak
 * punya FK): riwayat tetap ada bila video dipindai ulang atau sementara hilang. Judul diambil lewat join saat dibaca.
 */
@Entity(tableName = "video_play_history", indices = [Index("videoId"), Index("playedAt")])
data class VideoPlayHistory(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val videoId: String,
    val playedAt: Long = System.currentTimeMillis()
)
