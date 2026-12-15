package com.localify.app.domain.repository

/** Hasil penulisan lirik oleh mesin AI (aturan 6.3). INVALID = dokumen kosong, tidak ada yang ditulis. */
enum class WriteResult { WRITTEN, SKIPPED_PROTECTED, INVALID }

/** Keterangan hasil AI yang disimpan bersama lirik. */
data class AiLyricsMeta(val language: String?, val generator: String, val timingQuality: String?)
