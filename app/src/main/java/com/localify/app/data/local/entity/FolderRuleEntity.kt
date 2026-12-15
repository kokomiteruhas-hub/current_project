package com.localify.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Aturan blacklist folder (Room v3). [volume] kosong ("") = semua volume (bukan NULL, supaya indeks UNIQUE
 * tidak membiarkan duplikat: SQLite menganggap tiap NULL berbeda). [path] sudah dibakukan, diakhiri "/".
 * [scope]: bitmask AUDIO=1, VIDEO=2, ALL=3.
 */
@Entity(
    tableName = "folder_rules",
    indices = [Index(value = ["volume", "path", "scope"], unique = true)]
)
data class FolderRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(defaultValue = "''") val volume: String = "",
    val path: String,
    val scope: Int,
    val label: String,
    val presetKey: String? = null,
    /** Room v10: true = folder DIIZINKAN eksplisit (override terhadap induk yang dikecualikan); false = dikecualikan (perilaku lama). */
    @ColumnInfo(defaultValue = "0") val allow: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

/** Entitas -> aturan domain ("" = semua volume). */
fun FolderRuleEntity.toRule(): com.localify.app.domain.scanner.FolderRule =
    com.localify.app.domain.scanner.FolderRule(volume.ifEmpty { null }, path, scope, label, allow)
