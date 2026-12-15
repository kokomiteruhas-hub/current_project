package com.localify.app.domain.home

/**
 * Riwayat tampil rekomendasi header. Setiap item yang sudah direkomendasikan [limitFor] kali (angka tetap per item, diatur di Pengaturan)
 * harus istirahat selama [REST_MS] sebelum boleh muncul lagi. Disimpan sebagai teks di app_settings (tanpa migrasi Room).
 */
data class FeaturedHistory(val entries: Map<String, Entry> = emptyMap()) {
    data class Entry(val shows: Int, val restUntil: Long)

    fun restUntil(key: String): Long = entries[key]?.restUntil ?: 0L
    fun isResting(key: String, now: Long): Boolean = restUntil(key) > now

    /** Mencatat satu tampil untuk tiap kunci; mencapai batasnya = mulai istirahat dan hitungan diulang. */
    fun recordShown(keys: Collection<String>, now: Long, restMs: Long = REST_MS, min: Int = 3, max: Int = 5): FeaturedHistory {
        val next = entries.toMutableMap()
        for (k in keys) {
            val e = next[k] ?: Entry(0, 0L)
            val shows = e.shows + 1
            next[k] = if (shows >= limitFor(k, min, max)) Entry(0, now + restMs) else Entry(shows, e.restUntil)
        }
        // Buang catatan yang sudah tidak berarti agar tidak membengkak.
        next.entries.removeAll { it.value.shows == 0 && it.value.restUntil <= now }
        return FeaturedHistory(next)
    }

    fun encode(): String = entries.entries.joinToString(";") { "${it.key}|${it.value.shows}|${it.value.restUntil}" }

    companion object {
        /**
         * Lama istirahat setelah mencapai batas tampil. SEMENTARA: nilai ini menunggu parameter dari pengguna.
         */
        const val REST_MS: Long = 3L * 24 * 60 * 60 * 1000

        /** Batas tampil antara [min] dan [max], tetap untuk tiap item. */
        fun limitFor(key: String, min: Int = 3, max: Int = 5): Int {
            val hi = max.coerceAtLeast(min)
            return min + (key.hashCode().let { if (it == Int.MIN_VALUE) 0 else Math.abs(it) } % (hi - min + 1))
        }

        fun parse(text: String?): FeaturedHistory {
            if (text.isNullOrEmpty()) return FeaturedHistory()
            val map = HashMap<String, Entry>()
            for (part in text.split(';')) {
                val f = part.split('|')
                if (f.size != 3) continue
                val shows = f[1].toIntOrNull() ?: continue
                val rest = f[2].toLongOrNull() ?: continue
                map[f[0]] = Entry(shows, rest)
            }
            return FeaturedHistory(map)
        }
    }
}
