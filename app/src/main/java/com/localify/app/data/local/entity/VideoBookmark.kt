package com.localify.app.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Bookmark posisi dalam video (Room v9, Phase 9.6). Mengacu video lewat kunci kanonik (atau id bila belum ada), BUKAN FK ke videos
 * (D-R29): bookmark tetap ada bila video dipindai ulang atau dipindahkan. [name] kosong = tampilkan waktunya saja.
 */
@Entity(tableName = "video_bookmarks", indices = [Index("videoKey")])
data class VideoBookmarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val videoKey: String,
    val positionMs: Long,
    val name: String = "",
    val createdAt: Long = System.currentTimeMillis()
)
