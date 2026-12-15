package com.localify.app.domain.scanner

/** File yang terlihat sumber pada pindai ini. */
data class SeenFile(val uri: String, val sizeBytes: Long, val lastModified: Long)

/** Baris yang sudah ada di database untuk sumber yang sama. */
data class KnownFile(val uri: String, val sizeBytes: Long, val lastModified: Long, val isMissing: Boolean)

/**
 * Hasil perbandingan hasil pindai dengan database.
 * [toProcess]: baru atau berubah (perlu ekstraksi metadata). [unchanged]: dilewati.
 * [missing]: baris yang belum hilang tetapi tidak terlihat lagi (kandidat ditandai isMissing; tidak pernah dihapus).
 */
data class ScanPlan(val toProcess: List<SeenFile>, val unchanged: Int, val missing: List<String>)

/** Aturan incremental SCANNER_DESIGN 4.3, murni sehingga dapat diuji di JVM. */
object ScanPlanner {
    fun plan(seen: List<SeenFile>, known: Collection<KnownFile>): ScanPlan {
        val byUri = known.associateBy { it.uri }
        val toProcess = ArrayList<SeenFile>()
        var unchanged = 0
        for (file in seen) {
            val old = byUri[file.uri]
            val same = old != null && !old.isMissing && old.sizeBytes == file.sizeBytes && old.lastModified == file.lastModified
            if (same) unchanged++ else toProcess += file
        }
        val seenUris = HashSet<String>(seen.size * 2)
        for (file in seen) seenUris += file.uri
        val missing = known.filter { !it.isMissing && it.uri !in seenUris }.map { it.uri }
        return ScanPlan(toProcess, unchanged, missing)
    }
}
