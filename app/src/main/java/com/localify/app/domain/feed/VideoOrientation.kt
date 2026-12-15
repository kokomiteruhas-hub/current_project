package com.localify.app.domain.feed

/**
 * Klasifikasi orientasi video Media Feed (satu sumber untuk rak Shorts Beranda, tab Shorts, dan kartu landscape).
 * Memakai lebar/tinggi yang SUDAH dikoreksi metadata rotasi (pemindai menukar sisi bila rotasi 90/270), bukan nama berkas, durasi, atau resolusi mutlak.
 * Portrait / Shorts = rasio tinggi:lebar minimal [MIN_PORTRAIT_RATIO] (1,1:1); selain itu Landscape. 1:1, 1,05:1, dan 1,09:1 = Landscape; 1,1:1, 3:4, 9:16 = Portrait.
 */
object VideoOrientation {
    /** Pembilang/penyebut ambang 1,1 (bilangan bulat agar 1,1:1 persis tidak terpengaruh pembulatan desimal). */
    private const val NUM = 11
    private const val DEN = 10

    fun isPortrait(width: Int, height: Int): Boolean = width > 0 && height > 0 && height.toLong() * DEN >= width.toLong() * NUM
}
