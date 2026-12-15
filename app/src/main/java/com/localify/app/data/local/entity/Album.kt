package com.localify.app.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "albums",
    foreignKeys = [ForeignKey(Artist::class, ["id"], ["albumArtistId"], onDelete = ForeignKey.SET_NULL)],
    indices = [Index("albumArtistId"), Index("title")]
)
data class Album(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val albumArtistId: Long? = null,
    val year: Int? = null,
    /** Path cache artwork di penyimpanan internal app (bukan BLOB). Diisi mulai Phase 2. */
    val artworkPath: String? = null
)
