package com.localify.app.domain.home

/**
 * Tanda perubahan data yang relevan bagi "Rekomendasi untuk kamu": daftar lagu yang baru ditambahkan dan daftar yang paling sering diputar
 * (menentukan artis teratas dan lagu yang belum pernah diputar). Rekomendasi dihitung ulang HANYA bila tanda ini berubah, bukan tiap
 * data Home berubah. Dulu kuncinya jumlah "Recently Added" yang dibatasi 10 sehingga hampir tidak pernah berubah.
 */
object RecommendationSignature {
    fun of(recentlyAddedIds: List<String>, mostPlayedIds: List<String>): Int = 31 * recentlyAddedIds.hashCode() + mostPlayedIds.hashCode()
}
