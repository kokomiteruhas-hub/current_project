package com.localify.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Library Video (Room v4), terpisah dari [Song]. File video TIDAK disalin. Tanpa FK ke tabel lain: data pengguna
 * mengacu id ini sebagai teks (identitas media, D-R29). `id = sha1("v:" + (canonicalKey ?: uri))`.
 * [lastPositionMs] milik pengguna: pindai tidak boleh menimpanya (pembaruan parsial lewat VideoDao.updateScanned).
 */
@Entity(
    tableName = "videos",
    indices = [
        Index(value = ["uri"], unique = true),
        Index("canonicalKey"), Index("isExcluded"), Index("title")
    ]
)
data class Video(
    @PrimaryKey val id: String,
    val uri: String,
    val title: String,
    val mimeType: String? = null,
    @ColumnInfo(defaultValue = "0") val durationMs: Long = 0L,
    @ColumnInfo(defaultValue = "0") val width: Int = 0,
    @ColumnInfo(defaultValue = "0") val height: Int = 0,
    @ColumnInfo(defaultValue = "0") val sizeBytes: Long = 0L,
    @ColumnInfo(defaultValue = "0") val lastModified: Long = 0L,
    val dateAdded: Long = System.currentTimeMillis(),
    @ColumnInfo(defaultValue = "0") val isMissing: Boolean = false,
    @ColumnInfo(defaultValue = "0") val isExcluded: Boolean = false,
    /** Bitmask SourceFlags; 2 = MediaStore. */
    @ColumnInfo(defaultValue = "2") val sourceFlags: Int = 2,
    val canonicalKey: String? = null,
    val mediaStoreId: Long? = null,
    val volumeName: String? = null,
    val relativePath: String? = null,
    val folderId: Long? = null,
    @ColumnInfo(defaultValue = "0") val lastPositionMs: Long = 0L,
    @ColumnInfo(defaultValue = "1") val playable: Boolean = true,
    val unsupportedReason: String? = null,
    val thumbnailPath: String? = null,
    /** Hitungan putar dan waktu putar terakhir (Room v5); dipakai baris Home "paling sering diputar" dan "baru diputar". */
    @ColumnInfo(defaultValue = "0") val playCount: Int = 0,
    @ColumnInfo(defaultValue = "0") val lastPlayedAt: Long = 0L
)
