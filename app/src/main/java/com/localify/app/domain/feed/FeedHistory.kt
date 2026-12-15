package com.localify.app.domain.feed

/**
 * Riwayat NAVIGASI Media Feed (bukan antrean musik/video): media yang diputar lewat Feed (kartu, Next, Previous), urut dari yang tertua.
 * Tombol Previous di Feed kembali ke media sebelumnya di riwayat ini. Hanya diubah oleh navigasi Feed; refresh rekomendasi TIDAK menyentuhnya.
 * Riwayat hanya berlaku selama media yang sedang diputar adalah media teratas riwayat ([canPrevious]); media dari sumber lain
 * (Home, Library, antrean otomatis) memutus riwayat lewat [syncWith]. Murni (tanpa Android), dites JVM.
 */
class FeedHistory(private val maxSize: Int = MAX) {
    data class Entry(val mediaId: String, val positionMs: Long = 0L)

    private val list = ArrayList<Entry>()
    val size: Int get() = list.size
    fun snapshot(): List<Entry> = list.toList()

    /** Media baru diputar lewat Feed. Media yang sama berturut-turut tidak digandakan. */
    fun push(mediaId: String) {
        if (list.lastOrNull()?.mediaId == mediaId) return
        list += Entry(mediaId)
        while (list.size > maxSize) list.removeAt(0)
    }

    /** Simpan posisi putar media teratas (dipanggil sebelum berpindah) supaya Previous dapat memulihkannya. */
    fun savePosition(mediaId: String, positionMs: Long) {
        val i = list.lastIndex
        if (i >= 0 && list[i].mediaId == mediaId) list[i] = list[i].copy(positionMs = positionMs.coerceAtLeast(0L))
    }

    /** Previous aktif hanya bila ada media sebelumnya dan yang sedang diputar adalah media teratas riwayat. */
    fun canPrevious(currentMediaId: String?): Boolean = currentMediaId != null && list.size >= 2 && list.last().mediaId == currentMediaId

    /** Media yang sedang diputar berubah. Bukan media teratas riwayat = berasal dari luar navigasi Feed: riwayat diputus. */
    fun syncWith(currentMediaId: String?) {
        if (currentMediaId != null && list.isNotEmpty() && list.last().mediaId != currentMediaId) list.clear()
    }

    /** Entri tepat sebelum yang teratas (tujuan Previous), tanpa mengubah riwayat. */
    fun previousCandidate(): Entry? = if (list.size >= 2) list[list.size - 2] else null

    /** Buang entri sebelum yang teratas (mis. file hilang) agar Previous mencoba yang lebih lama. */
    fun dropPrevious() { if (list.size >= 2) list.removeAt(list.size - 2) }

    /** Previous dijalankan: buang entri teratas (media saat ini); yang sebelumnya menjadi teratas. */
    fun commitBack() { if (list.size >= 2) list.removeAt(list.lastIndex) }

    fun clear() { list.clear() }

    companion object {
        const val MAX = 200

        /**
         * Pilih media Next: entri rekomendasi teratas (urutan tampil) yang bukan media saat ini dan belum ada di riwayat; bila semuanya sudah ada di
         * riwayat, entri teratas yang bukan media saat ini; null bila tidak ada alternatif.
         */
        fun pickNext(candidates: List<String>, currentMediaId: String?, history: Collection<String>): String? {
            val others = candidates.filter { it != currentMediaId }
            val seen = history.toHashSet()
            return others.firstOrNull { it !in seen } ?: others.firstOrNull()
        }
    }
}
