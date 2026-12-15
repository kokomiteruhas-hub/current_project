package com.localify.app.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey

@Entity(
    tableName = "favorites",
    foreignKeys = [ForeignKey(Song::class, ["id"], ["songId"], onDelete = ForeignKey.CASCADE)]
)
data class Favorite(
    @PrimaryKey val songId: String,
    val addedAt: Long = System.currentTimeMillis()
)
