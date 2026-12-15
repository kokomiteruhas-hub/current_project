package com.localify.app.domain.reco

import kotlin.random.Random

/**
 * Pemilih rekomendasi acak bersama (Stage 0). Kotlin murni: tidak bergantung pada Android, Compose, ExoPlayer, database, pemindaian berkas, atau pemuatan gambar. Pemanggil
 * (penyedia data musik atau video, notifikasi, overlay) menyerahkan daftar id kandidat TERBARU di setiap pemanggilan; picker hanya memilih dan mengingat id yang sudah dipilih.
 *
 * Aturan:
 * - Acak seragam di antara kandidat yang belum terpakai pada siklus berjalan. Id yang sudah dipilih tidak dipilih lagi selama masih ada kandidat lain yang belum dipakai.
 * - Saat semua kandidat sudah terpakai, siklus baru dimulai (state dibersihkan). Bila ada lebih dari satu kandidat, pilihan pertama siklus baru tidak sama dengan pilihan
 *   terakhir siklus sebelumnya (tidak ada pengulangan beruntun). Tidak ada jaminan urutan acak tertentu.
 * - Id kembar di input dianggap satu item. Kandidat kosong menghasilkan null; id di luar daftar kandidat terbaru TIDAK pernah dipilih walau pernah dipakai.
 * - Satu instance = satu pool: pakai instance terpisah untuk musik dan video (dan untuk tiap tab/kolam) supaya state anti-duplikat tidak tercampur. Tidak aman untuk dipakai
 *   dari beberapa thread sekaligus; pemanggil membatasi pemakaian instance ke satu thread atau kolam.
 *
 * [random] dapat disuntikkan supaya uji deterministik.
 */
class RecommendationPicker(private val random: Random = Random.Default) {
    /** Id yang sudah dipilih pada siklus berjalan, dalam urutan pemilihan. */
    private val used = LinkedHashSet<String>()
    private var last: String? = null

    /** Berapa kali siklus baru dimulai karena kandidat habis (untuk uji dan diagnostik). */
    var cycles: Int = 0
        private set

    /** Jumlah id yang sudah terpakai pada siklus berjalan (setelah dipangkas terhadap kandidat terakhir). */
    val usedCount: Int get() = used.size

    /**
     * Memilih satu id dari [candidates]. [exclude] = id yang tidak boleh dipilih sekarang tanpa dihitung terpakai (mis. media yang sedang diputar).
     * Mengembalikan null bila tidak ada kandidat yang boleh dipilih.
     */
    fun pick(candidates: Collection<String>, exclude: Set<String> = emptySet()): String? = pickMany(candidates, 1, exclude).firstOrNull()

    /**
     * Memilih sampai [count] id BERBEDA dalam satu pemanggilan (urutan acak). Hasil lebih sedikit dari [count] bila kandidat yang boleh dipilih lebih sedikit.
     * Bila kandidat belum terpakai habis di tengah pemilihan, siklus baru dimulai tanpa memilih id yang sama dua kali dalam hasil yang sama.
     */
    fun pickMany(candidates: Collection<String>, count: Int, exclude: Set<String> = emptySet()): List<String> {
        if (count <= 0) return emptyList()
        val all = LinkedHashSet<String>(candidates)
        // State dipangkas ke kandidat terbaru: id yang hilang atau tidak playable tidak tersisa di riwayat siklus dan tidak pernah dipilih. [exclude] TIDAK memangkas riwayat
        // (id yang sedang dikecualikan tetap tercatat terpakai bila memang sudah dipilih).
        used.retainAll(all)
        if (last != null && last !in all) last = null
        val pool = all.filterTo(LinkedHashSet()) { it !in exclude }
        if (pool.isEmpty()) return emptyList()

        val result = ArrayList<String>(minOf(count, pool.size))
        val inResult = HashSet<String>()
        while (result.size < count) {
            val available = pool.filterTo(ArrayList()) { it !in used && it !in inResult }
            if (available.isEmpty()) {
                // Semua kandidat sudah terpakai. Bila hasil sudah memuat seluruh kolam, berhenti (tanpa duplikat dalam satu hasil); selain itu mulai siklus baru.
                if (inResult.size >= pool.size) break
                used.clear(); cycles++
                continue
            }
            // Setelah siklus baru, hindari mengulang pilihan terakhir secara beruntun bila ada alternatif.
            val prev = last
            val eligible = if (available.size > 1 && prev != null && used.isEmpty()) available.filter { it != prev }.ifEmpty { available } else available
            val chosen = eligible[random.nextInt(eligible.size)]
            used.add(chosen); inResult.add(chosen); result.add(chosen); last = chosen
        }
        return result
    }

    /** Memulai siklus baru secara manual (semua kandidat boleh dipilih lagi). Pilihan terakhir tetap diingat agar tidak langsung berulang. */
    fun reset() { used.clear(); cycles++ }

    /** Id terpakai pada siklus berjalan, untuk disimpan pemanggil (mis. riwayat rekomendasi di pengaturan). */
    fun usedSnapshot(): List<String> = used.toList()

    /** Memulihkan riwayat terpakai yang disimpan; id apa pun yang bukan kandidat akan dipangkas pada pemilihan berikutnya. Mengganti state sebelumnya. */
    fun restoreUsed(ids: Collection<String>) {
        used.clear(); used.addAll(ids)
        last = used.lastOrNull()
    }
}
