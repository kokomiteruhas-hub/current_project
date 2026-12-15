package com.localify.app.domain.video

import kotlin.math.roundToInt

/**
 * Ukuran tampil video dari ukuran trek tersimpan, pixel aspect ratio (PAR, mis. 81:256 pada video anamorfik hasil crop
 * HandBrake), dan rotasi. Memakai [VideoScale.displaySize] supaya satu rumus dengan pemutar. PAR tidak valid dianggap 1.
 */
object VideoDisplayDimensions {
    private const val MIN_PAR = 0.1f
    private const val MAX_PAR = 10f

    /** Rasio PAR dari pasangan pembilang/penyebut; 1 bila salah satu tidak terbaca atau tidak wajar. */
    fun parOf(num: Int?, den: Int?): Float {
        if (num == null || den == null || num <= 0 || den <= 0) return 1f
        val r = num.toFloat() / den
        return if (r in MIN_PAR..MAX_PAR) r else 1f
    }

    /** (lebar, tinggi) tampil setelah PAR dan rotasi; null bila ukuran tersimpan tidak valid. */
    fun of(width: Int, height: Int, parNum: Int?, parDen: Int?, rotationDegrees: Int): Pair<Int, Int>? {
        if (width <= 0 || height <= 0) return null
        val (w, h) = VideoScale.displaySize(width, height, parOf(parNum, parDen), rotationDegrees)
        return w.roundToInt().coerceAtLeast(1) to h.roundToInt().coerceAtLeast(1)
    }
}
