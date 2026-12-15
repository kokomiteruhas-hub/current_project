package com.localify.app.data.local.dao

/** Proyeksi ringan baris lagu untuk penggabungan sumber (SCANNER_DESIGN 4.2). */
data class MergeRow(
    val id: String,
    val uri: String,
    val canonicalKey: String?,
    val mediaStoreId: Long?,
    val sourceFlags: Int,
    val isMissing: Boolean
)
