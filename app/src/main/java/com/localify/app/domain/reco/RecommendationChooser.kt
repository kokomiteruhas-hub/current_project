package com.localify.app.domain.reco

import kotlin.random.Random

/**
 * Memilih jenis dan id media untuk satu notifikasi (murni; data dan pemeriksaan ketersediaan disuntikkan). Memakai dua [RecommendationPicker] TERPISAH: pool dan riwayat
 * anti-ulang lagu tidak bercampur dengan video, dan tidak ada antrean gabungan. Variasi: bila lagu dan video sama-sama punya kandidat dan ada jenis terakhir, jenis lain dipilih
 * dengan peluang [SWITCH_PROBABILITY]; bila satu jenis tidak punya kandidat valid, jenis lain dicoba; bila keduanya kosong hasilnya null.
 */
class RecommendationChooser(
    private val songPicker: RecommendationPicker,
    private val videoPicker: RecommendationPicker,
    private val random: Random = Random.Default
) {
    data class Choice(val kind: RecoKind, val id: String)

    /**
     * [songs]/[videos] = id kandidat (null atau kosong = jenis itu tidak dipakai: dimatikan atau tidak punya kandidat). [lastKind] = jenis notifikasi sebelumnya.
     * [isValid] memeriksa satu kandidat (ada, tidak hilang, playable); kandidat tidak valid dilewati (tetap tercatat terpakai pada siklus itu supaya tidak dicoba terus).
     */
    suspend fun choose(
        songs: Collection<String>?, videos: Collection<String>?, lastKind: RecoKind?, isValid: suspend (RecoKind, String) -> Boolean
    ): Choice? {
        val avail = buildList { if (!songs.isNullOrEmpty()) add(RecoKind.SONG); if (!videos.isNullOrEmpty()) add(RecoKind.VIDEO) }
        if (avail.isEmpty()) return null
        val first = when {
            avail.size == 1 -> avail[0]
            lastKind != null && random.nextFloat() < SWITCH_PROBABILITY -> if (lastKind == RecoKind.SONG) RecoKind.VIDEO else RecoKind.SONG
            else -> avail[random.nextInt(avail.size)]
        }
        for (kind in listOf(first) + avail.filter { it != first }) {
            val candidates = if (kind == RecoKind.SONG) songs!! else videos!!
            val picker = if (kind == RecoKind.SONG) songPicker else videoPicker
            for (attempt in 0 until MAX_ATTEMPTS) {
                val id = picker.pick(candidates) ?: break
                if (isValid(kind, id)) return Choice(kind, id)
            }
        }
        return null
    }

    companion object {
        const val SWITCH_PROBABILITY = 0.75f
        const val MAX_ATTEMPTS = 8
    }
}
