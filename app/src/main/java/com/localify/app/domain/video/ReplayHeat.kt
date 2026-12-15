package com.localify.app.domain.video

import kotlin.math.ceil
import kotlin.math.max

/**
 * "Bagian paling sering diulang" ala YouTube, dihitung dari tontonan sendiri: video dibagi [BUCKETS] bagian sama panjang
 * dan tiap kali pemutaran MASUK ke sebuah bagian (menonton lurus atau lompat lalu menonton) hitungannya naik satu.
 * Menonton lurus sekali = 1 di tiap bagian; bagian yang ditonton ulang punya hitungan lebih tinggi.
 */
object ReplayHeat {
    const val BUCKETS = 100

    fun bucketOf(positionMs: Long, durationMs: Long): Int =
        if (durationMs <= 0) 0 else (positionMs.coerceIn(0, durationMs - 1) * BUCKETS / durationMs).toInt().coerceIn(0, BUCKETS - 1) // aritmetika bulat: tanpa galat pembulatan pecahan

    fun encode(heat: IntArray): String = heat.joinToString(",")

    fun decode(text: String?): IntArray {
        val out = IntArray(BUCKETS)
        if (text.isNullOrEmpty()) return out
        text.split(',').forEachIndexed { i, s -> if (i < BUCKETS) out[i] = s.toIntOrNull()?.coerceAtLeast(0) ?: 0 }
        return out
    }

    /** Penanda "sering diulang" hanya berarti bila sebuah bagian ditonton sedikitnya dua kali. */
    const val MIN_REPLAYS = 2

    /**
     * Hitungan "dasar": nilai tengah (median) semua bagian, yaitu seberapa sering video ditonton utuh. Dibandingkan dengan dasar ini,
     * hanya bagian yang ditonton LEBIH sering yang menonjol; menonton ulang seluruh video tidak menaikkan semua batang.
     */
    fun baseline(heat: IntArray): Int = if (heat.isEmpty()) 0 else heat.sorted()[heat.size / 2]

    /** Selisih tertinggi di atas dasar; 0 = tidak ada bagian yang lebih sering ditonton dari yang lain. */
    fun spread(heat: IntArray): Int = (heat.maxOrNull() ?: 0) - baseline(heat)

    /** Ambang puncak: sedikitnya [MIN_REPLAYS] kali, dan 80% dari selisih tertinggi di atas dasar (minimal 1). */
    fun peakThreshold(heat: IntArray): Int {
        val s = spread(heat)
        return if ((heat.maxOrNull() ?: 0) < MIN_REPLAYS || s < 1) Int.MAX_VALUE
        else max(MIN_REPLAYS, baseline(heat) + max(1, ceil(s * 0.8).toInt()))
    }

    fun isPeak(heat: IntArray, bucket: Int): Boolean = bucket in heat.indices && heat[bucket] >= peakThreshold(heat)

    /** Bagian puncak berurutan digabung jadi rentang [awal, akhir] (indeks bagian). */
    fun peakRanges(heat: IntArray): List<IntRange> {
        val t = peakThreshold(heat)
        val out = ArrayList<IntRange>()
        var start = -1
        for (i in heat.indices) {
            if (heat[i] >= t) { if (start < 0) start = i } else if (start >= 0) { out += start until i; start = -1 }
        }
        if (start >= 0) out += start until heat.size
        return out
    }

    /**
     * Tinggi relatif 0..1 untuk grafik, dihaluskan rata-rata tetangga. Bagian di atas dasar naik dari 0,25 sampai 1 menurut selisihnya;
     * bagian pada atau di bawah dasar tetap rendah (maks. 0,2) sehingga tidak ikut naik tiap kali video ditonton ulang.
     * Semua nol bila tidak ada bagian yang ditonton lebih sering dari yang lain.
     */
    fun normalized(heat: IntArray): FloatArray {
        val m = heat.maxOrNull() ?: 0
        val base = baseline(heat)
        val spread = m - base
        if (m < MIN_REPLAYS || spread < 1) return FloatArray(heat.size)
        val raw = FloatArray(heat.size) { i ->
            if (heat[i] > base) 0.25f + 0.75f * (heat[i] - base) / spread
            else if (base > 0) 0.2f * heat[i] / base else 0f
        }
        return FloatArray(raw.size) { i ->
            val a = raw.getOrElse(i - 1) { raw[i] }
            val b = raw.getOrElse(i + 1) { raw[i] }
            ((a + 2 * raw[i] + b) / 4f).coerceIn(0f, 1f)
        }
    }

    /** Detik awal bagian [bucket] untuk label waktu. */
    fun bucketStartMs(bucket: Int, durationMs: Long): Long = durationMs * bucket / BUCKETS
}

/** Penghitung tonton: dipanggil tiap sampel posisi saat video MEMUTAR. Murni (tanpa Android) agar mudah diuji. */
class ReplayHeatCounter(val heat: IntArray = IntArray(ReplayHeat.BUCKETS)) {
    private var lastBucket = -1
    private var lastPos = -1L

    /** @return true bila hitungan berubah. */
    fun sample(positionMs: Long, durationMs: Long, speed: Float, sampleMs: Long = 1_000L): Boolean {
        if (durationMs <= 0) return false
        val maxStep = (sampleMs * 2.5f * speed.coerceAtLeast(1f)).toLong() + 500L
        val continuous = lastPos >= 0 && positionMs >= lastPos && positionMs - lastPos <= maxStep
        lastPos = positionMs
        if (!continuous) lastBucket = -1 // setelah lompat: bagian tujuan dihitung sebagai masuk baru
        val b = ReplayHeat.bucketOf(positionMs, durationMs)
        if (b == lastBucket) return false
        lastBucket = b
        heat[b]++
        return true
    }

    fun resetPosition() { lastBucket = -1; lastPos = -1 }
}
