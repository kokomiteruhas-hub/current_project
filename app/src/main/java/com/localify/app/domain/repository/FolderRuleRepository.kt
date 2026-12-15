package com.localify.app.domain.repository

import com.localify.app.domain.scanner.FolderRule
import kotlinx.coroutines.flow.Flow

data class RuleItem(val id: Long, val rule: FolderRule, val presetKey: String?)

/** Folder yang sudah dikenal dari lagu di database (saran saat menambah aturan). */
data class KnownDir(val volume: String, val path: String, val trackCount: Int)

/**
 * Aturan blacklist folder (SCANNER_DESIGN bagian 5). Daftar kosong secara bawaan; preset tidak aktif otomatis.
 * Menambah atau menghapus aturan langsung menerapkannya ke lagu yang sudah ada tanpa menghapus apa pun.
 */
interface FolderRuleRepository {
    fun observeRules(): Flow<List<RuleItem>>
    suspend fun knownDirs(): List<KnownDir>

    /** Jumlah lagu yang akan tersembunyi bila aturan ini ditambahkan. */
    suspend fun preview(rule: FolderRule): Int

    /** false bila aturan yang sama (volume, path, cakupan) sudah ada. */
    suspend fun addRule(rule: FolderRule, presetKey: String? = null): Boolean
    suspend fun removeRule(id: Long)

    suspend fun previewPreset(key: String): Int
    suspend fun setPreset(key: String, enabled: Boolean)

    /** Izin folder berpewarisan: terapkan [change] untuk cakupan [scopeBit] dalam satu transaksi lalu evaluasi ulang penanda isExcluded (tanpa menghapus data). */
    suspend fun applyPermission(scopeBit: Int, change: com.localify.app.domain.scanner.RuleChange)

    /** Semua folder (volume, path) yang berisi audio atau video di database, termasuk yang sedang dikecualikan, supaya bisa diizinkan kembali. */
    suspend fun knownMediaDirs(): List<KnownDir>
}
