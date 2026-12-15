package com.localify.app.domain.scanner

/**
 * Menentukan kapan pindai MediaStore otomatis perlu dijalankan saat aplikasi dibuka (SCANNER_DESIGN 4.3).
 * Tanda tangan = versi MediaStore + generasi tiap volume + sidik jari aturan folder; berubah = pindai.
 * Android di bawah 11 tidak punya generasi: tanda tangan null, selalu pindai (pindai incremental, murah).
 */
object MediaStoreScanPolicy {
    fun signature(version: String?, generations: Map<String, Long>, rulesFingerprint: String): String? {
        if (version == null || generations.isEmpty()) return null
        val gens = generations.toSortedMap().entries.joinToString(";") { "${it.key}=${it.value}" }
        return "$version|$gens|$rulesFingerprint"
    }

    fun shouldScan(stored: String?, current: String?): Boolean = current == null || stored != current
}
