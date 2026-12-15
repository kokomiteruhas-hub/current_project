package com.localify.app.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "play_history",
    foreignKeys = [ForeignKey(Song::class, ["id"], ["songId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("songId"), Index("playedAt")]
)
data class PlayHistory(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val songId: String,
    val playedAt: Long = System.currentTimeMillis()
)
