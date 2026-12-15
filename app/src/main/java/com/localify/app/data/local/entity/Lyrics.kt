package com.localify.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey

// Versi 2: kolom baru di bawah updatedAt. Semua kolom baru punya default,
// jadi kode lama (Lyrics(songId, text, uri)) tetap bisa dikompilasi.
@Entity(
    tableName = "lyrics",
    foreignKeys = [
        ForeignKey(Song::class, ["id"], ["songId"], onDelete = ForeignKey.CASCADE)
    ]
)
data class Lyrics(
    @PrimaryKey val songId: String,
    val lrcText: String,
    val sourceUri: String? = null,
    val updatedAt: Long = System.currentTimeMillis(),

    @ColumnInfo(defaultValue = "'FILE'") val origin: String = "FILE",
    val language: String? = null,
    val generator: String? = null,
    @ColumnInfo(defaultValue = "0") val hasWordTiming: Boolean = false,
    val timingQuality: String? = null,
    @ColumnInfo(defaultValue = "0") val createdAt: Long = 0L,
    val backupLrcText: String? = null,
    val baseOrigin: String? = null
)
