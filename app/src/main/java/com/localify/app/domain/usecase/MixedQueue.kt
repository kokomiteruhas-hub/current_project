package com.localify.app.domain.usecase

import com.localify.app.domain.model.QueueEntry

data class MixedQueue(val entries: List<QueueEntry>, val startIndex: Int)

private const val BACK_CONTEXT_MIXED = 20

/**
 * Antrean campur lagu dan video (Next/otomatis lanjut melintasi keduanya). Membuang lagu hilang dan video tidak dapat
 * diputar, mempertahankan entri yang diketuk, dan membatasi jumlah dengan jendela di sekitarnya (seperti [buildPlaybackQueue]).
 * null bila entri yang diketuk tidak bisa diputar.
 */
fun buildMixedQueue(entries: List<QueueEntry>, startIndex: Int, maxSize: Int = MAX_QUEUE_SIZE): MixedQueue? {
    fun ok(e: QueueEntry) = when (e) {
        is QueueEntry.Song -> !e.track.isMissing
        is QueueEntry.Video -> e.playable
    }
    val start = entries.getOrNull(startIndex)?.takeIf(::ok) ?: return null
    val playable = entries.filter(::ok)
    val index = playable.indexOf(start)
    if (index < 0) return null
    val from = (index - BACK_CONTEXT_MIXED).coerceAtLeast(0)
    val to = minOf(playable.size, from + maxSize)
    return MixedQueue(playable.subList(from, to).toList(), index - from)
}
