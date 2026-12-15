package com.localify.app.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** Antrian pemutaran yang dipersist untuk restorasi playback (dipakai mulai Phase 3). */
@Entity(
    tableName = "queue_items",
    foreignKeys = [ForeignKey(Song::class, ["id"], ["songId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("songId"), Index("position")]
)
data class QueueItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val songId: String,
    val position: Int
)
