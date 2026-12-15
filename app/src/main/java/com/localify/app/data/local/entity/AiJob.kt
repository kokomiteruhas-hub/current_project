package com.localify.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

// Tabel antrean AI generik. Tanpa ForeignKey ke songs, karena mediaId bersifat polimorfik.
@Entity(tableName = "ai_jobs")
data class AiJob(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val kind: String,          // LYRICS / SUBTITLE
    val mediaType: String,     // SONG / VIDEO
    val mediaId: String,
    val status: String,        // QUEUED / RUNNING / DONE / FAILED / CANCELLED
    val modelId: String,
    val language: String? = null,
    @ColumnInfo(defaultValue = "0") val progress: Int = 0,
    @ColumnInfo(defaultValue = "0") val attempts: Int = 0,
    val error: String? = null,
    val queuedAt: Long,
    val finishedAt: Long? = null
)
