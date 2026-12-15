package com.localify.app.domain.audio

import kotlin.math.min

/**
 * Mengubah PCM 16-bit berselang-seling (interleaved) menjadi mono 16 kHz desimal [-1, 1).
 * Streaming: boleh diberi potongan berukuran berapa pun (tidak harus kelipatan frame).
 * Penurunan frekuensi memakai rata-rata berbobot (area averaging): sederhana dan cukup untuk suara.
 * Satu instance untuk satu lagu; tidak aman dipakai dari beberapa thread sekaligus.
 */
class Mono16kConverter(
    sourceRate: Int,
    private val channels: Int,
    targetRate: Int = TARGET_RATE
) {
    init {
        require(sourceRate > 0) { "sourceRate harus positif" }
        require(channels > 0) { "channels harus positif" }
        require(targetRate > 0) { "targetRate harus positif" }
    }

    private val ratio = sourceRate.toDouble() / targetRate
    private val carry = ShortArray(channels)
    private var carryCount = 0
    private var frameIndex = 0L
    private var outCount = 0L
    private var bucketEnd = ratio
    private var bucketSum = 0.0
    private var bucketWeight = 0.0

    /** Memproses [length] sampel pertama dari [input]; mengembalikan sampel mono 16 kHz yang sudah jadi. */
    fun process(input: ShortArray, length: Int = input.size): FloatArray {
        val frames = (carryCount + length) / channels
        val out = FloatArray((frames / ratio).toInt() + 2)
        var count = 0
        for (i in 0 until length) {
            carry[carryCount++] = input[i]
            if (carryCount == channels) {
                var sum = 0
                for (c in 0 until channels) sum += carry[c]
                carryCount = 0
                count = pushFrame(sum / (channels * 32768f), out, count)
            }
        }
        return out.copyOf(count)
    }

    /** Mengeluarkan sisa akhir. Frame yang tidak lengkap dibuang; sisa bucket pendek (kurang dari separuh) dibuang. */
    fun finish(): FloatArray {
        if (bucketWeight >= ratio * 0.5) {
            val v = (bucketSum / bucketWeight).toFloat()
            bucketSum = 0.0
            bucketWeight = 0.0
            return floatArrayOf(v)
        }
        return FloatArray(0)
    }

    private fun pushFrame(v: Float, out: FloatArray, startCount: Int): Int {
        var count = startCount
        var start = frameIndex.toDouble()
        val end = start + 1.0
        while (start < end) {
            val segEnd = min(end, bucketEnd)
            val w = segEnd - start
            bucketSum += v * w
            bucketWeight += w
            start = segEnd
            if (segEnd >= bucketEnd) {
                if (bucketWeight > 0.0) out[count++] = (bucketSum / bucketWeight).toFloat()
                bucketSum = 0.0
                bucketWeight = 0.0
                outCount++
                bucketEnd = (outCount + 1) * ratio
            }
        }
        frameIndex++
        return count
    }

    companion object {
        const val TARGET_RATE = 16_000
    }
}
