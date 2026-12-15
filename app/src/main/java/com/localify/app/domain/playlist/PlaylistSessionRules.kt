package com.localify.app.domain.playlist

/**
 * Sesi playlist: satu kali pengguna memulai pemutaran lewat playlist. [queue] = snapshot urutan yang diberikan ke pemutar (perubahan
 * playlist berlaku untuk sesi berikutnya); [required] = video yang harus selesai. Sesi SELESAI bila SEMUA video wajib (dikurangi yang
 * dilewati karena tidak tersedia) sudah selesai alami (aturan ALL). Next manual atau keluar tidak menyelesaikan video. Sesi tetap aktif
 * (tersimpan) sampai selesai atau digantikan sesi baru, sehingga menutup-membuka aplikasi melanjutkan sesi yang sama.
 */
data class PlaylistSession(
    val playlistId: Long,
    val startedAt: Long,
    val queue: List<String>,
    val required: Set<String>,
    val completed: Set<String> = emptySet(),
    val skipped: Set<String> = emptySet()
) {
    /** Pemutar sedang memegang antrean yang sama dengan snapshot sesi. */
    fun matches(playerQueue: List<String>): Boolean = playerQueue == queue

    val isComplete: Boolean
        get() {
            val need = required - skipped
            return need.isNotEmpty() && completed.containsAll(need)
        }

    fun withCompleted(id: String): PlaylistSession =
        if (id !in required || id in completed) this else copy(completed = completed + id)

    fun withSkipped(id: String): PlaylistSession =
        if (id !in required || id in skipped || id in completed) this else copy(skipped = skipped + id)

    fun encode(): String = listOf(
        "v1", playlistId.toString(), startedAt.toString(),
        queue.joinToString(","), required.joinToString(","), completed.joinToString(","), skipped.joinToString(",")
    ).joinToString("\n")

    companion object {
        fun decode(text: String?): PlaylistSession? {
            if (text.isNullOrBlank()) return null
            val l = text.split("\n")
            if (l.size < 7 || l[0] != "v1") return null
            fun set(s: String) = if (s.isEmpty()) emptySet() else s.split(",").toSet()
            return runCatching {
                PlaylistSession(l[1].toLong(), l[2].toLong(), if (l[3].isEmpty()) emptyList() else l[3].split(","), set(l[4]), set(l[5]), set(l[6]))
            }.getOrNull()
        }

        /** Sesi baru dari [queue]; [startIndex] > 0 (mulai dari tengah) mewajibkan video dari titik itu ke akhir. */
        fun start(playlistId: Long, now: Long, queue: List<String>, startIndex: Int): PlaylistSession? {
            if (queue.isEmpty()) return null
            val from = startIndex.coerceIn(0, queue.lastIndex)
            return PlaylistSession(playlistId, now, queue, queue.drop(from).toSet())
        }
    }
}
