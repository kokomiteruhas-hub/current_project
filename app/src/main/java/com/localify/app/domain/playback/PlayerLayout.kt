package com.localify.app.domain.playback

import kotlin.math.max
import kotlin.math.min

/** Mode tata letak layar Sedang Diputar. */
enum class PlayerLayoutMode {
    /** Potret: semua elemen utama dalam satu layar tanpa gulir halaman; area sampul/lirik fleksibel mengisi sisa tinggi. */
    FIT_PORTRAIT,
    /** Lanskap (Musik dan Video): dua kolom, sampul di kiri dan informasi serta kontrol di kanan. */
    LANDSCAPE_PANES,
    /** Lirik di layar lanskap: tampilan sederhana (visualizer, lirik, tombol Kembali dan menu lirik); lihat [LyricsViewLayout]. */
    LYRICS_LANDSCAPE,
    /** Cadangan bila layar potret terlalu pendek: tampilan bergulir seperti semula. */
    SCROLL
}

/** Hasil pembagian ruang sampul dan strip visualizer di bawahnya (dp). [strip] = 0 berarti strip disembunyikan atau tak ada. */
data class CoverStrip(val coverSide: Float, val strip: Float)

/**
 * Penghitungan tata letak layar Sedang Diputar. Fungsi murni (tanpa Compose) supaya bisa dites di JVM. Tidak memakai ukuran perangkat tetap:
 * semuanya dari ruang yang tersedia dan skala font sistem.
 */
object PlayerLayout {
    const val HEADER_DP = 56f
    /** Perkiraan tinggi blok bawah (judul, bilah waktu, kontrol, baris alat) pada skala font 1. Dikalikan skala font. */
    const val BOTTOM_BLOCK_DP = 392f
    const val MIN_COVER_DP = 140f
    const val MIN_LYRICS_DP = 160f
    const val GAP_DP = 8f

    /**
     * [availH] = tinggi layar yang dapat dipakai (setelah system bars dan cutout), [landscape] = lebar > tinggi, [fontScale] = skala font sistem,
     * [extraFixed] = tinggi tambahan di blok bawah (mis. strip visualizer "antara judul dan kontrol").
     */
    fun mode(landscape: Boolean, lyrics: Boolean, availH: Float, fontScale: Float, extraFixed: Float = 0f): PlayerLayoutMode {
        if (landscape) return if (lyrics) PlayerLayoutMode.LYRICS_LANDSCAPE else PlayerLayoutMode.LANDSCAPE_PANES
        val need = HEADER_DP + BOTTOM_BLOCK_DP * max(1f, fontScale) + extraFixed + if (lyrics) MIN_LYRICS_DP else MIN_COVER_DP
        return if (availH >= need) PlayerLayoutMode.FIT_PORTRAIT else PlayerLayoutMode.SCROLL
    }

    /**
     * Membagi [availW] x [availH] untuk sampul persegi dan strip visualizer di bawahnya (bila [hasStrip]). Strip yang diinginkan ([wantedStrip])
     * diperkecil lebih dulu agar sampul tetap minimal [MIN_COVER_DP]; bila sisa di bawah [VisualizerLayout.MIN_BARS_DP], strip disembunyikan
     * dan sampul memakai seluruh ruang. Nilai preferensi pengguna tidak diubah.
     */
    /** Strip "antara judul dan kontrol" (posisi Antara) tidak ditampilkan di halaman Lirik bila strip Lirik (gaya Batang) sudah tampil, agar tidak dobel. */
    fun showBetweenStrip(onBetweenPosition: Boolean, lyrics: Boolean, barsStyle: Boolean): Boolean = onBetweenPosition && !(lyrics && barsStyle)

    fun coverAndStrip(availW: Float, availH: Float, wantedStrip: Float, hasStrip: Boolean): CoverStrip {
        val side0 = max(0f, min(availW, availH))
        if (!hasStrip) return CoverStrip(side0, 0f)
        val strip = min(wantedStrip, availH - MIN_COVER_DP - GAP_DP)
        if (strip < VisualizerLayout.MIN_BARS_DP) return CoverStrip(side0, 0f)
        return CoverStrip(max(0f, min(availW, availH - strip - GAP_DP)), strip)
    }
}
