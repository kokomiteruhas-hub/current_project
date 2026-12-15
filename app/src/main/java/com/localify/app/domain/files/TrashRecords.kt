package com.localify.app.domain.files

/**
 * Catatan berkas yang dibuang lewat aplikasi. MediaStore hanya memperlihatkan isi Sampah milik aplikasi lain bila aplikasi punya izin baca media
 * (item dari folder SAF tidak), jadi aplikasi mencatatnya sendiri supaya layar Sampah selalu lengkap. Murni (tanpa Android) agar bisa diuji.
 */
class TrashRecord(val kind: MediaFileKind, val mediaStoreId: Long, val sizeBytes: Long, val expiresAtSec: Long, val name: String)

object TrashRecords {
    /** Sampah sistem Android menyimpan berkas sekitar 30 hari. */
    const val RETENTION_SEC = 30L * 24 * 3600

    private const val SEP = '\t'

    fun encode(records: List<TrashRecord>): String =
        records.joinToString("\n") { "${it.kind.name}$SEP${it.mediaStoreId}$SEP${it.sizeBytes}$SEP${it.expiresAtSec}$SEP${clean(it.name)}" }

    fun decode(text: String?): List<TrashRecord> = text.orEmpty().lines().mapNotNull { line ->
        val p = line.split(SEP, limit = 5)
        if (p.size < 5) return@mapNotNull null
        val kind = MediaFileKind.entries.firstOrNull { it.name == p[0] } ?: return@mapNotNull null
        TrashRecord(kind, p[1].toLongOrNull() ?: return@mapNotNull null, p[2].toLongOrNull() ?: 0L, p[3].toLongOrNull() ?: 0L, p[4])
    }

    /** Tambah catatan; entri dengan jenis dan id MediaStore yang sama diganti. Catatan yang sudah lewat masa simpan ([nowSec]) dibuang. */
    fun add(current: List<TrashRecord>, added: List<TrashRecord>, nowSec: Long): List<TrashRecord> {
        val keys = added.mapTo(HashSet()) { it.kind to it.mediaStoreId }
        return (current.filter { (it.kind to it.mediaStoreId) !in keys } + added).filter { it.expiresAtSec <= 0L || it.expiresAtSec > nowSec }
    }

    fun remove(current: List<TrashRecord>, kind: MediaFileKind, mediaStoreId: Long): List<TrashRecord> =
        current.filterNot { it.kind == kind && it.mediaStoreId == mediaStoreId }

    private fun clean(s: String) = s.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ')
}
