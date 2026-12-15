package com.localify.app.domain.video

/** Satu berkas thumbnail di cache. [id] = id video; [lastUsedMs] = waktu terakhir diubah/dibuka. */
data class ThumbFile(val id: String, val sizeBytes: Long, val lastUsedMs: Long)

/**
 * Menentukan thumbnail yang dihapus: milik video yang sudah tidak ada/terlihat ([validIds]) dulu, lalu yang paling lama
 * tidak dipakai sampai total di bawah [maxBytes]. Thumbnail dibuat ulang bila perlu, jadi menghapusnya tidak berbahaya.
 */
object ThumbnailPrunePlanner {
    const val DEFAULT_MAX_BYTES = 100L * 1024 * 1024

    fun plan(files: Collection<ThumbFile>, validIds: Set<String>, maxBytes: Long = DEFAULT_MAX_BYTES): List<String> {
        val delete = ArrayList<String>()
        val (valid, orphan) = files.partition { it.id in validIds }
        orphan.mapTo(delete) { it.id }
        var total = valid.sumOf { it.sizeBytes }
        for (f in valid.sortedBy { it.lastUsedMs }) {
            if (total <= maxBytes) break
            delete += f.id
            total -= f.sizeBytes
        }
        return delete
    }
}
