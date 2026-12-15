package com.localify.app.domain.audio

import kotlin.math.max

/**
 * Penampung sampel desimal dengan batas jumlah ([maxSamples]). Bila batas terlampaui, [overflowed] menjadi true
 * dan sisa data diabaikan (penelepon menolak lagu yang terlalu panjang).
 */
class FloatPcmBuffer(private val maxSamples: Int, initialCapacity: Int = 1 shl 16) {
    private var data = FloatArray(initialCapacity.coerceIn(16, max(16, maxSamples)))

    var size = 0
        private set
    var overflowed = false
        private set

    fun append(chunk: FloatArray) {
        if (overflowed || chunk.isEmpty()) return
        if (size.toLong() + chunk.size > maxSamples) {
            overflowed = true
            return
        }
        if (size + chunk.size > data.size) {
            val grown = max(data.size + data.size / 2, size + chunk.size)
            data = data.copyOf(grown.coerceAtMost(maxSamples))
        }
        System.arraycopy(chunk, 0, data, size, chunk.size)
        size += chunk.size
    }

    /** Larik berukuran tepat [size]. Bila kapasitas sudah pas, larik dalam dikembalikan tanpa salinan. */
    fun toExactArray(): FloatArray = if (size == data.size) data else data.copyOf(size)

    companion object {
        /** 15 menit pada 16 kHz = 14.400.000 sampel (sekitar 58 MB). */
        const val MAX_SONG_SAMPLES = 15 * 60 * Mono16kConverter.TARGET_RATE
    }
}
