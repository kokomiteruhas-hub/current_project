package com.localify.app.domain.feed

import kotlin.random.Random

/**
 * Preview rangkaian frame (tanpa player/decoder kedua): tahan thumbnail [HOLD_MS], lalu beberapa frame video dari satu adegan acak
 * ditampilkan bergilir sekali jalan selama [DEFAULT_SECONDS] (3-10 dtk), lalu kembali ke thumbnail. Logika murni agar mudah diuji.
 */
object FramePreview {
    const val HOLD_MS = 500L
    const val FRAME_COUNT = 6
    const val MIN_SECONDS = 3
    const val MAX_SECONDS = 10
    const val DEFAULT_SECONDS = 5

    /** Kecepatan frame preview (frame per detik yang diambil dan ditampilkan). Lebih tinggi = lebih halus tetapi lebih banyak ekstraksi, CPU, dan memori. */
    val FPS_OPTIONS = listOf(1, 2, 4, 8, 15)
    const val DEFAULT_FPS = 1
    /** Batas jumlah frame = 10 dtk x 15 fps (batas atas pilihan durasi dan fps). */
    const val MAX_FRAMES = 150
    const val MIN_FRAMES = 3

    fun clampFps(fps: Int): Int = if (fps in FPS_OPTIONS) fps else DEFAULT_FPS

    /** Jumlah frame yang diekstrak dan ditampilkan untuk [seconds] pada [fps] (dibatasi agar memori dan kerja ekstraksi terbatas). */
    fun frameCount(seconds: Int, fps: Int): Int = (clampSeconds(seconds) * clampFps(fps)).coerceIn(MIN_FRAMES, MAX_FRAMES)

    fun clampSeconds(seconds: Int): Int = seconds.coerceIn(MIN_SECONDS, MAX_SECONDS)

    /**
     * Posisi (ms) frame yang diambil: satu adegan acak berurutan (jarak 6% durasi, minimal 1 dtk) yang dimulai di antara 10% dan 85% durasi;
     * video pendek (< [count] dtk) disebar rata. Tidak pernah melewati akhir video.
     */
    fun timestampsMs(durationMs: Long, random: Random, count: Int = FRAME_COUNT, realtimeStepMs: Long? = null): List<Long> {
        if (durationMs <= 0L || count <= 0) return emptyList()
        // Mode waktu nyata: satu adegan menyambung dengan jarak frame tetap = 1000/fps ms, jadi fps tinggi hanya membuat gerak lebih halus (kecepatan tayang tetap, tidak dipercepat).
        if (realtimeStepMs != null) {
            val step = realtimeStepMs.coerceAtLeast(1L); val span = step * (count - 1)
            if (durationMs < span + 1000L) return List(count) { i -> durationMs * (i + 1) / (count + 1) } // video lebih pendek dari klip: sebar rata
            val lo = durationMs / 10; val hi = (durationMs * 85 / 100 - span).coerceAtLeast(lo)
            val start = if (hi > lo) random.nextLong(lo, hi) else lo
            val last = (durationMs - 500L).coerceAtLeast(0L)
            return List(count) { (start + step * it).coerceAtMost(last) }
        }
        if (durationMs < count * 1000L) return List(count) { i -> durationMs * (i + 1) / (count + 1) }
        // Jarak antar frame: 6% durasi (bawaan), dipersempit bila frame banyak agar seluruh rangkaian tetap berada dalam ±60% durasi.
        val step = minOf(durationMs * 6 / 100, durationMs * 60 / 100 / (count - 1).coerceAtLeast(1)).coerceAtLeast(if (count > FRAME_COUNT) 250L else 1000L)
        val span = step * (count - 1)
        val lo = durationMs / 10
        val hi = (durationMs * 85 / 100 - span).coerceAtLeast(lo)
        val start = if (hi > lo) random.nextLong(lo, hi) else lo
        val last = (durationMs - 500L).coerceAtLeast(0L)
        return List(count) { (start + step * it).coerceAtMost(last) }
    }

    /** Frame mana yang tampil pada [elapsedMs] dari total [totalMs] (rata, frame terakhir sampai selesai). */
    fun frameIndex(elapsedMs: Long, totalMs: Long, count: Int): Int =
        if (totalMs <= 0L || count <= 0) 0 else ((elapsedMs.coerceIn(0L, totalMs - 1) * count) / totalMs).toInt().coerceIn(0, count - 1)

    fun isFinished(elapsedMs: Long, totalMs: Long): Boolean = elapsedMs >= totalMs
}
