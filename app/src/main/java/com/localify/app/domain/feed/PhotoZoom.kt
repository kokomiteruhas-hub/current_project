package com.localify.app.domain.feed

import androidx.compose.ui.geometry.Offset

/** Matematika zoom foto (murni): batas skala, ketuk dua kali, dan batas geser agar gambar tidak keluar dari layar. */
object PhotoZoom {
    const val MIN_SCALE = 1f
    const val MAX_SCALE = 5f
    const val DOUBLE_TAP_SCALE = 2.5f

    fun clampScale(s: Float): Float = s.coerceIn(MIN_SCALE, MAX_SCALE)

    /** Ketuk dua kali: dari 1x ke [DOUBLE_TAP_SCALE]; bila sudah diperbesar, kembali ke 1x. */
    fun doubleTapScale(current: Float): Float = if (current > 1.01f) MIN_SCALE else DOUBLE_TAP_SCALE

    /** Geseran agar titik ketuk (relatif ke pusat) tetap di tempatnya setelah diperbesar ke [scale]. */
    fun offsetForTap(tapFromCenter: Offset, scale: Float): Offset = tapFromCenter * (1f - scale)

    /** Geseran dibatasi setengah kelebihan ukuran di tiap sumbu; pada 1x selalu nol. */
    fun clampOffset(o: Offset, scale: Float, width: Float, height: Float): Offset {
        val mx = (width * (scale - 1f) / 2f).coerceAtLeast(0f)
        val my = (height * (scale - 1f) / 2f).coerceAtLeast(0f)
        return Offset(o.x.coerceIn(-mx, mx), o.y.coerceIn(-my, my))
    }
}
