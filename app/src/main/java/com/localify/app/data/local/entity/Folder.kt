package com.localify.app.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** Folder musik hasil pilihan pengguna melalui SAF (tree URI + izin persisten). */
@Entity(tableName = "folders", indices = [Index(value = ["treeUri"], unique = true)])
data class Folder(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val treeUri: String,
    val displayName: String,
    val addedAt: Long = System.currentTimeMillis(),
    val lastScannedAt: Long? = null
)
