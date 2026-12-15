package com.localify.app.domain.smart

import com.localify.app.domain.model.PlayStat
import com.localify.app.domain.model.Track
import kotlin.math.ln
import kotlin.random.Random

private const val MIN_WEIGHT = 0.0001
private const val DAY_MS = 24L * 60 * 60 * 1000

/**
 * Pengacakan berbobot tanpa pengembalian (Efraimidis-Spirakis): item berbobot besar cenderung
 * muncul lebih awal, tetapi tetap acak.
 */
fun <T> weightedShuffle(items: List<T>, weights: List<Double>, random: Random): List<T> {
    require(items.size == weights.size) { "items dan weights harus sama panjang" }
    return items.indices
        .map { i -> i to ln(1.0 - random.nextDouble()) / weights[i].coerceAtLeast(MIN_WEIGHT) }
        .sortedByDescending { it.second }
        .map { items[it.first] }
}

/** Bobot Smart Shuffle: favorit & belum pernah diputar naik; baru diputar turun. */
fun smartShuffleWeight(isFavorite: Boolean, stat: PlayStat?, nowMs: Long): Double {
    var weight = 1.0
    if (isFavorite) weight += 1.0
    if (stat == null || stat.plays == 0) {
        weight += 1.0
    } else {
        val age = nowMs - stat.lastPlayedAt
        weight *= when {
            age < DAY_MS -> 0.2
            age < 7 * DAY_MS -> 0.6
            else -> 1.0
        }
    }
    return weight.coerceAtLeast(0.05)
}

fun smartShuffle(
    tracks: List<Track>,
    stats: Map<String, PlayStat>,
    favoriteIds: Set<String>,
    nowMs: Long,
    random: Random = Random.Default
): List<Track> {
    val playable = tracks.filterNot { it.isMissing }
    val weights = playable.map { smartShuffleWeight(it.id in favoriteIds, stats[it.id], nowMs) }
    return weightedShuffle(playable, weights, random)
}

/** Ciri lagu untuk menghitung kemiripan pada Local Radio. */
data class RadioItem(
    val id: String,
    val artistId: Long?,
    val albumId: Long?,
    val genre: String?,
    val year: Int?
)

private fun sameGenre(a: String?, b: String?): Boolean =
    !a.isNullOrBlank() && !b.isNullOrBlank() && a.trim().equals(b.trim(), ignoreCase = true)

/** Skor kemiripan: artis sama > album sama = genre sama > dekade sama; favorit sedikit bonus. */
fun radioWeight(seed: RadioItem, candidate: RadioItem, isFavorite: Boolean): Double {
    var weight = 0.2
    if (seed.artistId != null && seed.artistId == candidate.artistId) weight += 3.0
    if (seed.albumId != null && seed.albumId == candidate.albumId) weight += 2.0
    if (sameGenre(seed.genre, candidate.genre)) weight += 2.0
    if (seed.year != null && candidate.year != null && seed.year / 10 == candidate.year / 10) weight += 1.0
    if (isFavorite) weight += 0.5
    return weight
}

/** Memilih id lagu (tanpa seed, tanpa duplikat) untuk antrean radio, maksimal [size]. */
fun selectRadio(
    seed: RadioItem,
    candidates: List<RadioItem>,
    favoriteIds: Set<String>,
    size: Int,
    random: Random = Random.Default
): List<String> {
    val pool = candidates.filter { it.id != seed.id }.distinctBy { it.id }
    val weights = pool.map { radioWeight(seed, it, it.id in favoriteIds) }
    return weightedShuffle(pool, weights, random).take(size).map { it.id }
}
