package com.localify.app.data.local.dao

/** Folder yang dikenal (dari lagu di database) dan jumlah lagunya; dipakai sebagai saran saat menambah aturan. */
data class DirRow(val volumeName: String, val relativePath: String, val trackCount: Int)
