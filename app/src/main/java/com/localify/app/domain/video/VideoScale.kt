package com.localify.app.domain.video

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Mode skala video seperti dialog "Perbesaran Video" MX Player. */
enum class VideoScaleMode(val stored: String, val label: String) {
    FIT("fit", "Pas ke Layar"),
    STRETCH("stretch", "Rentangkan"),
    CROP("crop", "Potong"),
    ORIGINAL("original", "100%"),
    CUSTOM("custom", "Kostum");

    /** Mode berikutnya dalam putaran Pas ke Layar, Rentangkan, Potong, 100%, Kostum, lalu kembali (ketuk tombol skala). */
    fun next(): VideoScaleMode = entries[(ordinal + 1) % entries.size]

    companion object {
        /** Nilai tersimpan kosong atau tidak dikenal -> Pas ke Layar (bawaan). */
        fun fromStored(value: String?): VideoScaleMode = entries.firstOrNull { it.stored == value } ?: FIT
    }
}

/** Rasio layar pilihan untuk mode Kostum. [value] = lebar/tinggi; 0 = rasio asli video. */
enum class VideoAspectPreset(val stored: String, val label: String, val value: Float) {
    ORIGINAL("0", "Asli", 0f),
    R16_9("1.7778", "16:9", 16f / 9f),
    R4_3("1.3333", "4:3", 4f / 3f),
    R16_10("1.6", "16:10", 1.6f),
    R21_9("2.3333", "21:9", 21f / 9f),
    R5_4("1.25", "5:4", 1.25f),
    R1_1("1", "1:1", 1f);

    companion object {
        fun fromStored(value: String?): VideoAspectPreset = entries.firstOrNull { it.stored == value } ?: ORIGINAL
    }
}

/** Posisi dan ukuran video di dalam wadahnya, dalam piksel. Boleh melebihi wadah (Potong, zoom): wadah memotongnya. */
data class VideoRect(val offsetX: Float, val offsetY: Float, val width: Float, val height: Float) {
    /** true bila titik (x, y) jatuh di luar gambar video (area hitam di sekitarnya). */
    fun isOutside(x: Float, y: Float): Boolean = x < offsetX || x > offsetX + width || y < offsetY || y > offsetY + height
}

/** Hitungan tata letak video murni (tanpa Android) supaya dapat diuji di JVM. */
object VideoScale {
    const val MIN_ZOOM = 0.25f
    const val MAX_ZOOM = 5f

    /**
     * [videoW] x [videoH]: ukuran tampil video (sudah memperhitungkan rasio piksel dan rotasi). [aspectOverride] > 0
     * memaksa rasio gambar (mode Kostum); 0 = rasio asli. [zoom] mengalikan ukuran dasar; [panX]/[panY] menggeser dan
     * dibatasi supaya tepi video tidak meninggalkan celah kosong di wadah.
     */
    fun layout(
        containerW: Float, containerH: Float, videoW: Float, videoH: Float,
        mode: VideoScaleMode, aspectOverride: Float = 0f, zoom: Float = 1f, panX: Float = 0f, panY: Float = 0f
    ): VideoRect {
        if (containerW <= 0f || containerH <= 0f || videoW <= 0f || videoH <= 0f) return VideoRect(0f, 0f, max(containerW, 0f), max(containerH, 0f))
        val aspect = if (mode == VideoScaleMode.CUSTOM && aspectOverride > 0f) aspectOverride else videoW / videoH
        var w: Float
        var h: Float
        when (mode) {
            VideoScaleMode.STRETCH -> { w = containerW; h = containerH }
            VideoScaleMode.CROP -> { w = max(containerW, containerH * aspect); h = w / aspect }
            VideoScaleMode.ORIGINAL -> { w = videoW; h = videoH }
            VideoScaleMode.FIT, VideoScaleMode.CUSTOM -> { w = min(containerW, containerH * aspect); h = w / aspect }
        }
        val z = zoom.coerceIn(MIN_ZOOM, MAX_ZOOM)
        w *= z; h *= z
        val maxPanX = max(0f, (w - containerW) / 2f)
        val maxPanY = max(0f, (h - containerH) / 2f)
        val px = panX.coerceIn(-maxPanX, maxPanX)
        val py = panY.coerceIn(-maxPanY, maxPanY)
        return VideoRect((containerW - w) / 2f + px, (containerH - h) / 2f + py, w, h)
    }

    /** Persentase tampil dibanding ukuran pas-layar, mis. untuk teks "150%". */
    fun zoomPercent(zoom: Float): Int = (zoom.coerceIn(MIN_ZOOM, MAX_ZOOM) * 100f).toInt()

    /** Ukuran tampil video dari ukuran bingkai, rasio piksel, dan rotasi yang belum diterapkan (90/270 menukar sisi). */
    fun displaySize(width: Int, height: Int, pixelRatio: Float, rotationDegrees: Int): Pair<Float, Float> {
        val w = width * (if (pixelRatio > 0f) pixelRatio else 1f)
        val h = height.toFloat()
        return if (abs(rotationDegrees) % 180 == 90) h to w else w to h
    }
}
