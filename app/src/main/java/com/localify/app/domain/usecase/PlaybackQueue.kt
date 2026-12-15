package com.localify.app.domain.usecase

import com.localify.app.domain.model.Track

data class PlaybackQueue(val tracks: List<Track>, val startIndex: Int)

/** Batas antrean per pemutaran (batas IPC Binder antara UI dan service). */
const val MAX_QUEUE_SIZE = 300
private const val BACK_CONTEXT = 20

/**
 * Menyusun antrean dari daftar yang diklik: membuang lagu `isMissing`, mempertahankan lagu
 * yang diklik, dan membatasi jumlah item dengan jendela di sekitar lagu terpilih.
 * Mengembalikan null jika lagu terpilih tidak ada/tidak bisa diputar.
 */
fun buildPlaybackQueue(tracks: List<Track>, startIndex: Int, maxSize: Int = MAX_QUEUE_SIZE): PlaybackQueue? {
    val start = tracks.getOrNull(startIndex) ?: return null
    if (start.isMissing) return null
    val playable = tracks.filterNot { it.isMissing }
    val index = playable.indexOfFirst { it.id == start.id }
    if (index < 0) return null
    val from = (index - BACK_CONTEXT).coerceAtLeast(0)
    val to = minOf(playable.size, from + maxSize)
    return PlaybackQueue(playable.subList(from, to).toList(), index - from)
}
