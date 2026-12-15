package com.localify.app.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Override tag lokal ("Simpan Lokal" di Tag Editor, D-R9a/D-R18): tabel pengguna terpisah berkunci identitas kanonik lagu, bukan kolom `songs`
 * yang dapat tertimpa scanner. File musik asli TIDAK diubah. Field null = tidak di-override; teks "" atau angka 0 = di-override menjadi kosong.
 */
@Entity(tableName = "tag_overrides")
data class TagOverrideEntity(
    @PrimaryKey val canonicalKey: String,
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val albumArtist: String? = null,
    val genre: String? = null,
    val year: Int? = null,
    val trackNumber: Int? = null,
    val updatedAt: Long
)
