package com.localify.app.domain.playback

import kotlin.math.max
import kotlin.math.min

/** Persegi dalam satuan dp (kiri, atas, kanan, bawah). */
data class LRect(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width get() = right - left
    val height get() = bottom - top
    fun isEmpty() = width <= 0f || height <= 0f
}

/** Inset tiap sisi (dp): system bars atau display cutout. */
data class LInsets(val left: Float = 0f, val top: Float = 0f, val right: Float = 0f, val bottom: Float = 0f) {
    /** Gabungan dua inset = nilai terbesar per sisi (system bars dan cutout sering tumpang tindih). */
    fun union(o: LInsets) = LInsets(max(left, o.left), max(top, o.top), max(right, o.right), max(bottom, o.bottom))
}

enum class AuroraPlacement { HIDDEN, MUSIC_SLOT, VIDEO_BLACK_BAND, VIDEO_BOTTOM_DOCK, LYRICS_STRIP }

/** [bars] = area batang; [reflection] = area pantulan (hanya Musik); null = tidak ada. [contentArea] = area baru untuk konten (lirik) setelah strip diambil; null = konten tidak berubah. [placement] HIDDEN = visualizer disembunyikan. */
data class AuroraLayout(val placement: AuroraPlacement, val bars: LRect?, val reflection: LRect?, val contentArea: LRect? = null, /** Video: seberapa tinggi (dp, dari dasar wadah) subtitle harus naik agar tidak tertutup dok. */ val subtitleLift: Float = 0f)

/**
 * Penghitungan penempatan Kapsul Aurora. Fungsi murni (tanpa Compose/Android) supaya bisa dites di JVM.
 *
 * Aturan: tinggi diperkecil dulu sampai [MIN_BARS_DP]; di bawah itu disembunyikan. Zona aman = wadah dikurangi gabungan system bars dan
 * display cutout. Pantulan hanya Musik, hanya bila ada celah di atas elemen berikutnya (judul/seek bar/kontrol), tidak pernah menimpa.
 */
object VisualizerLayout {
    const val MIN_BARS_DP = 24f
    const val MIN_REFLECTION_DP = 8f
    const val REFLECTION_FRACTION = 0.35f

    fun safeArea(container: LRect, systemBars: LInsets, cutout: LInsets): LRect {
        val i = systemBars.union(cutout)
        return LRect(container.left + i.left, container.top + i.top, container.right - i.right, container.bottom - i.bottom)
    }

    /**
     * Musik: [slot] = area yang disediakan layar (di sampul / di bawah sampul). [wantedHeight] = tinggi dari pilihan Ukuran. [blockedTop] =
     * batas atas elemen berikutnya di bawah slot (judul, seek bar, kontrol), null bila tidak ada. Batang menempel ke dasar slot.
     */
    fun music(slot: LRect, container: LRect, systemBars: LInsets, cutout: LInsets, wantedHeight: Float, reflection: Boolean, blockedTop: Float?): AuroraLayout {
        val area = intersect(slot, safeArea(container, systemBars, cutout))
        if (area == null || area.width <= 0f) return HIDDEN
        val h = min(wantedHeight, area.height)
        if (h < MIN_BARS_DP) return HIDDEN
        val bars = LRect(area.left, area.bottom - h, area.right, area.bottom)
        val refl = if (!reflection) null else {
            // Celah untuk pantulan: sampai blockedTop, atau sampai dasar zona aman; tidak pernah melewatinya.
            val limit = min(blockedTop ?: container.bottom, safeArea(container, systemBars, cutout).bottom)
            val gap = limit - bars.bottom
            val rh = min(h * REFLECTION_FRACTION, gap)
            if (rh >= MIN_REFLECTION_DP) LRect(bars.left, bars.bottom, bars.right, bars.bottom + rh) else null
        }
        return AuroraLayout(AuroraPlacement.MUSIC_SLOT, bars, refl)
    }

    /**
     * Video (penempatan ditentukan oleh orientasi dan gambar, bukan pilihan posisi pengguna): 1) pita hitam atas/bawah di luar gambar; 2) bila tak
     * ada (mis. lanskap layar penuh), DOK TIPIS di dasar gambar (tinggi <= [DOCK_MAX_DP]) yang menaikkan subtitle ([AuroraLayout.subtitleLift]);
     * dok disembunyikan selagi HUD layar penuh tampil ([hudVisible]) supaya tidak menimpa kontrol; 3) tanpa ruang >= [MIN_BARS_DP] -> HIDDEN.
     * [hudTop] = zona HUD atas; [controlsBottom] = bilah kontrol permanen di dasar (kotak video). Tidak ada pantulan di Video.
     */
    fun video(container: LRect, picture: LRect, systemBars: LInsets, cutout: LInsets, wantedHeight: Float, hudTop: Float, controlsBottom: Float, hudVisible: Boolean, dockMax: Float = DOCK_MAX_DP): AuroraLayout {
        val safe = safeArea(container, systemBars, cutout)
        val bottomBand = intersect(LRect(container.left, picture.bottom, container.right, container.bottom), safe)
        val topBand = intersect(LRect(container.left, container.top, container.right, picture.top), safe)
        // Pita bawah diutamakan; pita atas hanya bila jelas lebih lega ([TOP_BAND_ADVANTAGE] kali). Memilih yang terbesar saja membuat batang melompat
        // atas/bawah saat gambar dizoom (kedua pita hampir sama besar); aturan ini stabil terhadap zoom di tengah.
        val usableBottom = bottomBand?.takeIf { it.height >= MIN_BARS_DP && it.width > 0f }
        val usableTop = topBand?.takeIf { it.height >= MIN_BARS_DP && it.width > 0f }
        val band = if (usableTop != null && (usableBottom == null || usableTop.height > usableBottom.height * TOP_BAND_ADVANTAGE)) usableTop else usableBottom
        if (band != null) {
            val h = min(wantedHeight, band.height)
            val bars = if (band === bottomBand) LRect(band.left, band.bottom - h, band.right, band.bottom) else LRect(band.left, band.top, band.right, band.top + h)
            return AuroraLayout(AuroraPlacement.VIDEO_BLACK_BAND, bars, null)
        }
        if (hudVisible) return HIDDEN
        val area = intersect(picture, safe) ?: return HIDDEN
        val h = min(min(wantedHeight, dockMax), area.height - hudTop - controlsBottom)
        if (h < MIN_BARS_DP || area.width <= 0f) return HIDDEN
        val bottom = area.bottom - controlsBottom
        val bars = LRect(area.left, bottom - h, area.right, bottom)
        return AuroraLayout(AuroraPlacement.VIDEO_BOTTOM_DOCK, bars, null, subtitleLift = container.bottom - bars.top + DOCK_GAP_DP)
    }

    const val DOCK_MAX_DP = 40f

    /** Pita hitam atas dipilih hanya bila setinggi ini kali pita bawah atau lebih. */
    const val TOP_BAND_ADVANTAGE = 1.5f

    const val BASE_BARS = 40       // jumlah pita analisis (SpectrumAnalyzer); tidak diubah
    const val MAX_BARS = 72
    const val BAR_PITCH_DP = 9f    // jarak antar batang yang dituju (lebar + celah)

    /**
     * Jumlah batang yang DIGAMBAR. Hanya Video yang boleh lebih dari [BASE_BARS], menurut lebar area ([widthDp] / [BAR_PITCH_DP]), dibatasi
     * [BASE_BARS]..[MAX_BARS]; Musik tetap [BASE_BARS]. Hanya lapisan gambar: analisis dan resolusi FFT tidak berubah.
     */
    fun barCount(player: VisualizerPlayer, widthDp: Float): Int =
        if (player != VisualizerPlayer.VIDEO) BASE_BARS else (widthDp / BAR_PITCH_DP).toInt().coerceIn(BASE_BARS, MAX_BARS)

    /** Interpolasi linier [src] (pita analisis) ke [dst] (batang tampilan); ujung kiri dan kanan tetap sama. Tanpa alokasi. */
    fun resample(src: FloatArray, dst: FloatArray) {
        if (src.isEmpty() || dst.isEmpty()) return
        if (dst.size == 1) { dst[0] = src[0]; return }
        val k = (src.size - 1).toFloat() / (dst.size - 1)
        for (i in dst.indices) {
            val p = i * k; val a = p.toInt().coerceAtMost(src.size - 1); val b = (a + 1).coerceAtMost(src.size - 1); val f = p - a
            dst[i] = src[a] + (src[b] - src[a]) * f
        }
    }
    const val DOCK_GAP_DP = 4f

    /** Tinggi minimum area lirik (potret) yang tidak boleh diambil oleh strip: cukup untuk baris aktif dan tetangganya. */
    const val MIN_LYRICS_PORTRAIT_DP = 160f
    const val STRIP_GAP_DP = 8f

    /**
     * Halaman Lirik (hanya potret; Mode Lirik tidak punya tampilan lanskap): strip horizontal khusus DI ANTARA area lirik dan informasi lagu. [lyricsArea] = area lirik sekarang (dari atas
     * daftar lirik sampai tepat di atas informasi lagu). Strip diambil dari dasar area itu dan hasilnya [AuroraLayout.contentArea] =
     * area lirik yang menyusut, jadi strip tidak pernah menimpa teks, baris aktif, maupun area gulir. Area lirik tak pernah lebih
     * kecil dari [MIN_LYRICS_PORTRAIT_DP]: strip diperkecil dulu, lalu HIDDEN (contentArea null = lirik utuh). Tanpa pantulan.
     */
    fun lyricsPortrait(lyricsArea: LRect, container: LRect, systemBars: LInsets, cutout: LInsets, wantedHeight: Float): AuroraLayout {
        val area = intersect(lyricsArea, safeArea(container, systemBars, cutout)) ?: return HIDDEN
        val h = min(wantedHeight, area.height - MIN_LYRICS_PORTRAIT_DP - STRIP_GAP_DP)
        if (h < MIN_BARS_DP || area.width <= 0f) return HIDDEN
        val bars = LRect(area.left, area.bottom - h, area.right, area.bottom)
        val content = LRect(lyricsArea.left, lyricsArea.top, lyricsArea.right, bars.top - STRIP_GAP_DP)
        return AuroraLayout(AuroraPlacement.LYRICS_STRIP, bars, null, content)
    }

    private val HIDDEN =AuroraLayout(AuroraPlacement.HIDDEN, null, null)

    private fun intersect(a: LRect, b: LRect): LRect? {
        val r = LRect(max(a.left, b.left), max(a.top, b.top), min(a.right, b.right), min(a.bottom, b.bottom))
        return if (r.isEmpty()) null else r
    }
}
