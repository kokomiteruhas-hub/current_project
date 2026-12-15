package com.localify.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Riwayat tonton/dengar untuk halaman History (Room v13). SATU baris per (jenis, media, tanggal lokal): memutar media yang sama lagi di hari yang
 * sama hanya memajukan [playedAt]; hari berbeda = baris baru. Tanpa FK: baris tetap ada bila media dipindai ulang atau sementara hilang.
 * [mediaId] = id lagu (type MUSIC) atau id video TANPA awalan "video:" (type VIDEO). Shorts = VIDEO dengan [isShorts] = true.
 * [title], [subtitle], [artworkPath] hanya salinan teks/jalur (bukan gambar) agar baris tetap bisa dicari dan ditampilkan saat media hilang.
 */
@Entity(
    tableName = "watch_history",
    indices = [Index(value = ["type", "mediaId", "day"], unique = true), Index("playedAt"), Index("day")]
)
data class WatchHistory(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String,
    val mediaId: String,
    val isShorts: Boolean,
    /** Hari lokal (epoch day) saat diputar. */
    val day: Long,
    val playedAt: Long,
    val title: String,
    val subtitle: String?,
    val artworkPath: String?,
    /** Berapa kali media ini mulai diputar pada [day] (naik 1 saat hitungan putar RESMI terpenuhi: video 30 dtk waktu putar nyata / video pendek saat selesai, lagu saat mulai; Shorts tidak dihitung; baris lama = 1). Dasar total harian di header History. */
    @ColumnInfo(defaultValue = "1") val plays: Int = 0
)
