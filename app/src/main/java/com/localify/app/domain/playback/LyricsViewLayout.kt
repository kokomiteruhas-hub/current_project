package com.localify.app.domain.playback

import kotlin.math.max
import kotlin.math.min

/** Hasil tata letak tampilan Lirik lanskap (dp). [viz] null = visualizer tidak tampil. */
data class LyricsLandscapeLayout(val back: LRect, val menu: LRect, val viz: LRect?, val lyrics: LRect)

/**
 * Tampilan Lirik/Karaoke di layar lanskap yang disederhanakan: kolom kiri berisi tombol Kembali, tombol menu lirik (titik tiga), dan visualizer di bawahnya;
 * seluruh kolom kanan untuk lirik. Tanpa header, info lagu, seekbar, atau kontrol. Fungsi murni: semuanya dalam zona aman (system bars dan display cutout dihitung),
 * tidak ada yang bertumpuk, visualizer proporsional dengan lebar layar dan disembunyikan bila ruangnya tidak cukup (lirik didahulukan).
 * Potret tidak memakai tata letak ini (tetap tampilan pemutar biasa).
 */
object LyricsViewLayout {
    const val BUTTON_DP = 44f
    const val MARGIN_DP = 8f
    const val VIZ_FRACTION = 0.34f
    const val MIN_LYRICS_WIDTH_DP = 200f
    /** Lebar minimum kolom kiri = dua tombol berdampingan. */
    const val MIN_COLUMN_WIDTH_DP = BUTTON_DP * 2 + MARGIN_DP

    fun landscape(container: LRect, systemBars: LInsets, cutout: LInsets, showViz: Boolean): LyricsLandscapeLayout {
        val s = VisualizerLayout.safeArea(container, systemBars, cutout)
        val m = MARGIN_DP
        val back = LRect(s.left + m, s.top + m, s.left + m + BUTTON_DP, s.top + m + BUTTON_DP)
        val menu = LRect(back.right + m, back.top, back.right + m + BUTTON_DP, back.bottom)
        // Kolom visualizer: proporsional dengan lebar, tidak lebih kecil dari baris tombol, dan menyisakan minimal lebar untuk lirik.
        val maxCol = s.width - 3 * m - MIN_LYRICS_WIDTH_DP
        val colW = min(max(s.width * VIZ_FRACTION, MIN_COLUMN_WIDTH_DP), maxCol)
        val viz = if (showViz && colW >= MIN_COLUMN_WIDTH_DP) LRect(s.left + m, back.bottom + m, s.left + m + colW, s.bottom - m).takeIf { it.height >= VisualizerLayout.MIN_BARS_DP } else null
        val lyrics = if (viz != null) LRect(viz.right + m, s.top + m, s.right - m, s.bottom - m)
        else LRect(s.left + m, back.bottom + m, s.right - m, s.bottom - m)   // tanpa visualizer: lirik di bawah baris tombol
        return LyricsLandscapeLayout(back, menu, viz, lyrics)
    }
}
