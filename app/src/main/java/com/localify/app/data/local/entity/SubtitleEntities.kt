package com.localify.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Isi subtitle yang diimpor pengguna (Room v7, Phase 9.4). Mengacu video lewat [mediaKey] (kunci kanonik video, atau id video bila
 * belum ada), BUKAN FK ke videos (D-R29): subtitle tetap ada dan tersambung kembali bila video dipindai ulang atau dipindahkan.
 */
@Entity(tableName = "subtitles", indices = [Index("mediaKey")])
data class SubtitleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val mediaKey: String,
    val name: String,
    /** "srt" atau "vtt". */
    val format: String,
    val content: String,
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * Pilihan subtitle per video (Room v7, D-R31): subtitle impor terpilih ATAU trek tertanam (dicocokkan lewat [embeddedKey]: bahasa+label,
 * karena indeks trek tidak stabil), offset waktu (hanya untuk subtitle impor), dan apakah subtitle menyala.
 */
@Entity(tableName = "video_subtitle_prefs")
data class VideoSubtitlePref(
    @PrimaryKey val mediaKey: String,
    val subtitleId: Long? = null,
    val embeddedKey: String? = null,
    @ColumnInfo(defaultValue = "0") val offsetMs: Long = 0L,
    @ColumnInfo(defaultValue = "1") val enabled: Boolean = true
)
