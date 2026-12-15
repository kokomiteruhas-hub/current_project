package com.localify.app.data.local.dao

/** Proyeksi id baris dan id MediaStore-nya (null bila baris tidak dikenal MediaStore), untuk fitur Sampah. */
data class StoreIdRow(val id: String, val mediaStoreId: Long?, val title: String, val uri: String, val sizeBytes: Long)
