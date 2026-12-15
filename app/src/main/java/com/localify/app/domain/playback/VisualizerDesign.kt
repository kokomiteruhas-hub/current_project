package com.localify.app.domain.playback

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Desain batang visualizer. AURORA = kapsul ramping bergradasi (bawaan). CLASSIC = empat varian lama ([BarsVariant]) yang tetap tersedia.
 * Enum ini sengaja terpisah dari [BarsVariant] (mesin gerak tidak berubah; Kapsul memakai profil gerak FLOWING).
 */
enum class BarsDesign(val stored: String, val label: String) {
    AURORA("aurora", "Kapsul"), CLASSIC("classic", "Klasik");
    companion object { fun fromStored(v: String?): BarsDesign = entries.firstOrNull { it.stored == v } ?: AURORA }
}

/**
 * Asal warna batang: palet bawaan, warna dominan sampul (hanya Musik), hue manual 0..359, [DYNAMIC] (warna berganti sendiri selama pemutaran), atau
 * [FREQUENCY] (warna mengikuti frekuensi suara: rendah = merah ... tinggi = ungu, urutan spektrum cahaya tampak). Dua mode terakhir bekerja di Musik dan Video.
 */
enum class ColorMode(val stored: String, val label: String) {
    PALETTE("palette", "Palet"), COVER("cover", "Dari sampul"), MANUAL("manual", "Manual"),
    DYNAMIC("dynamic", "Dinamis"), FREQUENCY("frequency", "Reaktif frekuensi");
    companion object {
        /** Bawaan: Musik = dari sampul, Video = palet. Video tidak menawarkan "Dari sampul". */
        fun defaultFor(player: VisualizerPlayer) = if (player == VisualizerPlayer.MUSIC) COVER else PALETTE
        fun options(player: VisualizerPlayer): List<ColorMode> = if (player == VisualizerPlayer.MUSIC) entries else listOf(PALETTE, MANUAL, DYNAMIC, FREQUENCY)

        /** true untuk mode yang warnanya berubah tiap bingkai (dihitung saat menggambar). */
        fun isLive(mode: ColorMode): Boolean = mode == DYNAMIC || mode == FREQUENCY
        /** "Dari sampul" hanya berlaku saat visualizer berada di atas sampul; di tempat lain (strip, Lirik, Video, sekeliling sampul) otomatis memakai palet. */
        fun effective(mode: ColorMode, onCover: Boolean): ColorMode = if (mode == COVER && !onCover) PALETTE else mode
        fun resolve(player: VisualizerPlayer, stored: String?): ColorMode =
            entries.firstOrNull { it.stored == stored }?.takeIf { it in options(player) } ?: defaultFor(player)
    }
}

/** Sumber mode hemat: AUTO mengikuti Battery Saver Android; MANUAL memakai pilihan pengguna ([VisualizerSettings.powerManualOn]). */
enum class PowerSource(val stored: String, val label: String) {
    AUTO("auto", "Otomatis"), MANUAL("manual", "Manual");
    companion object { fun fromStored(v: String?): PowerSource = entries.firstOrNull { it.stored == v } ?: AUTO }
}

/** Mode hemat yang berlaku: AUTO mengikuti Battery Saver; MANUAL memakai pilihan manual. Fungsi murni; tidak menyimpan atau menimpa apa pun. */
fun effectiveLowPower(source: PowerSource, manualOn: Boolean, batterySaverOn: Boolean): Boolean =
    if (source == PowerSource.AUTO) batterySaverOn else manualOn

/** Teks status mode hemat untuk panel: aktif atau tidak, dan sebabnya. */
fun powerStatusText(source: PowerSource, manualOn: Boolean, batterySaverOn: Boolean): String = when {
    source == PowerSource.AUTO && batterySaverOn -> "Hemat aktif: Battery Saver menyala"
    source == PowerSource.AUTO -> "Hemat mati: Battery Saver mati"
    manualOn -> "Hemat aktif: pilihanmu"
    else -> "Hemat mati: pilihanmu"
}

/** Profil render. Hemat: pekerjaan gambar tambahan dikurangi (pendar, pantulan, batang Video) tetapi laju update tetap 30/dtk agar gerak tetap mulus (15/dtk terasa patah); analisis (FFT, Bass Resolution) dan mesin gerak tidak diubah. */
data class RenderProfile(val frameMs: Long, val glow: Boolean, val reflection: Boolean, val maxVideoBars: Int)

fun renderProfile(lowPower: Boolean): RenderProfile =
    if (lowPower) RenderProfile(frameMs = 33L, glow = false, reflection = false, maxVideoBars = VisualizerLayout.BASE_BARS)
    else RenderProfile(frameMs = 33L, glow = true, reflection = true, maxVideoBars = VisualizerLayout.MAX_BARS)

/** Palet bawaan: dua warna (bawah -> atas) per palet. */
enum class VisualizerPalette(val stored: String, val label: String, val low: CoverTint, val high: CoverTint) {
    CYAN_TEAL("cyan_teal", "Cyan–Teal", CoverTint(0, 188, 212), CoverTint(128, 255, 219)),
    SUNSET("sunset", "Senja", CoverTint(255, 112, 67), CoverTint(255, 202, 120)),
    VIOLET("violet", "Violet", CoverTint(124, 77, 255), CoverTint(224, 170, 255)),
    LIME("lime", "Lime", CoverTint(76, 175, 80), CoverTint(220, 255, 120));
    companion object { fun fromStored(v: String?): VisualizerPalette = entries.firstOrNull { it.stored == v } ?: CYAN_TEAL }
}

/** Hasil warna Kapsul: [low] di dasar batang, [high] di ujung, [glow] untuk pendar. Semua dijamin terbaca di atas latar gelap. */
data class AuroraColors(val low: CoverTint, val high: CoverTint, val glow: CoverTint)

object AuroraPalette {
    /** Luminans relatif minimum (WCAG) agar kontras terhadap latar gelap (<= #121212) minimal sekitar 4,5:1. */
    const val MIN_LUMINANCE = 0.22

    fun resolve(player: VisualizerPlayer, mode: ColorMode, palette: VisualizerPalette, manualHue: Int, cover: CoverTint?): AuroraColors {
        val (lo, hi) = when {
            mode == ColorMode.COVER && player == VisualizerPlayer.MUSIC && cover != null -> {
                val base = CoverColors.bright(cover)
                shiftHue(base, -18f) to lighten(shiftHue(base, 22f), 0.25f)
            }
            mode == ColorMode.MANUAL -> {
                val h = normalizeHue(manualHue).toFloat()
                hsv(h, 0.85f, 0.95f) to hsv((h + 35f) % 360f, 0.55f, 1f)
            }
            mode == ColorMode.COVER -> FALLBACK.low to FALLBACK.high // tanpa warna dominan layak (atau di Video) -> Cyan–Teal
            else -> palette.low to palette.high
        }
        val low = ensureVisible(lo); val high = ensureVisible(hi)
        return AuroraColors(low, high, ensureVisible(lighten(low, 0.1f)))
    }

    /** Warna dua nada dari satu hue 0..359 (sama dengan mode Manual), dijamin terbaca di atas latar gelap. */
    fun fromHue(hue: Float): AuroraColors {
        val h = ((hue % 360f) + 360f) % 360f
        val low = ensureVisible(hsv(h, 0.85f, 0.95f)); val high = ensureVisible(hsv((h + 35f) % 360f, 0.55f, 1f))
        return AuroraColors(low, high, ensureVisible(lighten(low, 0.1f)))
    }

    /** Palet yang dipakai bila mode COVER tak punya warna dominan layak. */
    val FALLBACK = VisualizerPalette.CYAN_TEAL

    fun normalizeHue(h: Int) = ((h % 360) + 360) % 360

    fun luminance(t: CoverTint): Double {
        fun c(v: Int): Double { val s = v / 255.0; return if (s <= 0.03928) s / 12.92 else Math.pow((s + 0.055) / 1.055, 2.4) }
        return 0.2126 * c(t.r) + 0.7152 * c(t.g) + 0.0722 * c(t.b)
    }

    /** Rasio kontras WCAG terhadap [other] (bawaan: hitam #121212). */
    fun contrast(t: CoverTint, other: CoverTint = CoverTint(18, 18, 18)): Double {
        val a = luminance(t) + 0.05; val b = luminance(other) + 0.05
        return max(a, b) / min(a, b)
    }

    /** Mencerahkan ke arah putih sampai luminans >= [MIN_LUMINANCE]. Warna yang sudah cukup terang tidak diubah. */
    fun ensureVisible(t: CoverTint): CoverTint {
        var c = t
        var step = 0
        while (luminance(c) < MIN_LUMINANCE && step < 20) { c = lighten(c, 0.1f); step++ }
        return c
    }

    private fun lighten(t: CoverTint, k: Float): CoverTint =
        CoverTint((t.r + (255 - t.r) * k).toInt().coerceIn(0, 255), (t.g + (255 - t.g) * k).toInt().coerceIn(0, 255), (t.b + (255 - t.b) * k).toInt().coerceIn(0, 255))

    private fun shiftHue(t: CoverTint, deg: Float): CoverTint {
        val mx = max(t.r, max(t.g, t.b)); val mn = min(t.r, min(t.g, t.b))
        val d = (mx - mn).toFloat()
        if (d == 0f) return t
        val h = when (mx) {
            t.r -> ((t.g - t.b) / d) % 6f
            t.g -> (t.b - t.r) / d + 2f
            else -> (t.r - t.g) / d + 4f
        } * 60f
        return hsv(((h + deg) % 360f + 360f) % 360f, d / mx, mx / 255f)
    }

    private fun hsv(h: Float, s: Float, v: Float): CoverTint {
        val c = v * s; val x = c * (1f - abs((h / 60f) % 2f - 1f)); val m = v - c
        val (r, g, b) = when {
            h < 60f -> Triple(c, x, 0f); h < 120f -> Triple(x, c, 0f); h < 180f -> Triple(0f, c, x)
            h < 240f -> Triple(0f, x, c); h < 300f -> Triple(x, 0f, c); else -> Triple(c, 0f, x)
        }
        fun ch(v: Float) = ((v + m) * 255f + 0.5f).toInt().coerceIn(0, 255)
        return CoverTint(ch(r), ch(g), ch(b))
    }
}

/**
 * "Bentuk" batang di panel: Kapsul dan empat bentuk Klasik dalam satu pilihan. Di penyimpanan tetap dua nilai ([BarsDesign] dan [BarsVariant]),
 * jadi tidak ada migrasi dan nilai lama tetap terbaca.
 */
enum class BarForm(val label: String, val design: BarsDesign, val variant: BarsVariant) {
    CAPSULE("Kapsul", BarsDesign.AURORA, BarsVariant.FLOWING),
    FLOWING("Mengalir", BarsDesign.CLASSIC, BarsVariant.FLOWING),
    SYMMETRIC("Simetris", BarsDesign.CLASSIC, BarsVariant.SYMMETRIC),
    GLOW("Cahaya puncak", BarsDesign.CLASSIC, BarsVariant.GLOW),
    GLOW_SYMMETRIC("Cahaya puncak simetris", BarsDesign.CLASSIC, BarsVariant.GLOW_SYMMETRIC),
    ORGANIC("Organik", BarsDesign.CLASSIC, BarsVariant.ORGANIC);

    /** Menerapkan bentuk ini ke [s]; pilihan Kapsul tidak mengubah varian Klasik yang tersimpan, begitu pula sebaliknya untuk desain. */
    fun applyTo(s: VisualizerSettings): VisualizerSettings =
        if (this == CAPSULE) s.copy(design = BarsDesign.AURORA) else s.copy(design = BarsDesign.CLASSIC, variant = variant)

    companion object {
        fun of(s: VisualizerSettings): BarForm =
            if (s.design == BarsDesign.AURORA) CAPSULE else entries.firstOrNull { it != CAPSULE && it.variant == s.variant } ?: FLOWING
    }
}

/**
 * Hue untuk mode warna hidup. Murni, dites JVM.
 *  - [DYNAMIC]: hue berputar penuh tiap [CYCLE_S] detik.
 *  - [FREQUENCY]: pusat energi spektrum (centroid) dipetakan ke spektrum cahaya tampak: frekuensi rendah = merah (0°), tinggi = ungu (270°),
 *    skala logaritmis seperti pita analisis. Hening menghasilkan null (pemanggil mempertahankan hue terakhir).
 */
object LiveColor {
    const val CYCLE_S = 24f
    const val VIOLET_HUE = 270f
    /** Bagian pita analisis (0..1) yang dipetakan penuh ke merah..ungu; di luar itu dijepit (musik jarang punya centroid di ujung). */
    const val CENTROID_LOW = 0.10f
    const val CENTROID_HIGH = 0.55f
    const val SILENCE = 0.02f

    fun dynamicHue(timeS: Float): Float = ((timeS / CYCLE_S) % 1f + 1f) % 1f * 360f

    /** Pita 0 = frekuensi terendah ... terakhir = tertinggi -> hue 0..270 (merah..ungu). */
    fun spectrumHue(position: Float): Float = position.coerceIn(0f, 1f) * VIOLET_HUE

    fun frequencyHue(bars: FloatArray, count: Int = bars.size): Float? {
        val n = minOf(count, bars.size)
        if (n < 2) return null
        var total = 0f; var weighted = 0f
        for (i in 0 until n) { val w = bars[i] * bars[i]; total += w; weighted += w * i }
        if (total < SILENCE) return null
        val centroid = weighted / total / (n - 1)
        return spectrumHue((centroid - CENTROID_LOW) / (CENTROID_HIGH - CENTROID_LOW))
    }

    /** Merata-kan hue ke [target] (faktor [k] 0..1); linear karena rentang merah..ungu tidak membungkus. */
    fun smooth(current: Float, target: Float, k: Float): Float = current + (target - current) * k.coerceIn(0f, 1f)
}
