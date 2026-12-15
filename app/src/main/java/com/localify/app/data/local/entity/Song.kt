package com.localify.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Referensi + metadata lagu. File audio TIDAK disalin/disimpan sebagai BLOB.
 * Lagu yang sumbernya hilang ditandai [isMissing]; baris tidak dihapus agar
 * playlist dan favorit tetap utuh.
 */
@Entity(
    tableName = "songs",
    foreignKeys = [
        ForeignKey(Artist::class, ["id"], ["artistId"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(Album::class, ["id"], ["albumId"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(Folder::class, ["id"], ["folderId"], onDelete = ForeignKey.SET_NULL)
    ],
    indices = [
        Index("artistId"), Index("albumId"), Index("folderId"),
        Index("title"), Index("dateAdded"),
        Index(value = ["uri"], unique = true),
        Index("canonicalKey"), Index("isExcluded")
    ]
)
data class Song(
    @PrimaryKey val id: String,
    val title: String,
    val artistId: Long? = null,
    val albumId: Long? = null,
    val folderId: Long? = null,
    val uri: String,
    val mimeType: String? = null,
    val durationMs: Long = 0L,
    val trackNumber: Int? = null,
    val year: Int? = null,
    val genre: String? = null,
    val sizeBytes: Long = 0L,
    val lastModified: Long = 0L,
    val dateAdded: Long = System.currentTimeMillis(),
    val isMissing: Boolean = false,
    /** Kunci lokasi `volume|path/nama` (huruf kecil); null bila penyedia tidak dikenal (Room v3). */
    val canonicalKey: String? = null,
    val mediaStoreId: Long? = null,
    val volumeName: String? = null,
    val relativePath: String? = null,
    /** Dikecualikan aturan folder: disembunyikan dari daftar, baris dan relasinya tetap (Room v3). */
    @ColumnInfo(defaultValue = "0") val isExcluded: Boolean = false,
    /** Bitmask [com.localify.app.domain.scanner.SourceFlags]; 1 = ditemukan lewat SAF (Room v3). */
    @ColumnInfo(defaultValue = "1") val sourceFlags: Int = 1
)
