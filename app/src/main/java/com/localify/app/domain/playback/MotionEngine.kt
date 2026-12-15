package com.localify.app.domain.playback

import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * Karakter gerak satu varian Spectrum Bars (semuanya HYBRID: bentuk batang equalizer jelas, gerak mengalir). Waktu dalam detik:
 * [attackS] = seberapa cepat naik, [releaseS] = seberapa lambat turun (bass diperpendek, treble diperpanjang), [smooth] = campuran
 * dengan rata-rata tetangga, [group] dan [groupMix] = beberapa batang berdekatan bergerak sebagai satu kelompok, [jitter] = selisih
 * kecepatan naik antar batang (untuk kesan organik).
 */
enum class BarsVariant(
    val stored: String, val label: String,
    val attackS: Float, val releaseS: Float, val smooth: Float, val group: Int, val groupMix: Float, val jitter: Float
) {
    FLOWING("flowing", "Mengalir", 0.04f, 0.16f, 0.55f, 4, 0.25f, 0f),
    SYMMETRIC("symmetric", "Simetris", 0.035f, 0.13f, 0.40f, 3, 0.15f, 0f),
    GLOW("glow", "Cahaya puncak", 0.025f, 0.10f, 0.30f, 2, 0.10f, 0f),
    GLOW_SYMMETRIC("glow_symmetric", "Cahaya puncak simetris", 0.03f, 0.11f, 0.34f, 3, 0.12f, 0f),
    ORGANIC("organic", "Organik", 0.05f, 0.20f, 0.45f, 5, 0.30f, 0.9f);

    companion object { fun fromStored(v: String?): BarsVariant = entries.firstOrNull { it.stored == v } ?: FLOWING }
}

/**
 * Musical Motion Engine: lapisan antara analisis audio dan gambar. Menerima batang mentah 0..1 (skala dB dari [SpectrumAnalyzer]) dan
 * menghasilkan tinggi batang yang halus dan koheren. Tidak mengubah data audio; hanya cara menampilkannya:
 *  - Sensitivitas adaptif: patokan puncak global yang lambat turun (lagu pelan tetap terlihat, lagu keras tidak berlebihan, dan lagu
 *    yang berbeda tidak dipaksa tampak sama).
 *  - Naik cepat, turun halus (bass turun lebih cepat agar menghentak), penghalusan tetangga, pengelompokan batang.
 *  - Aksen dentuman hanya dari lonjakan bass yang andal, dan hanya mengangkat batang bass, bukan semua batang.
 *  - Tahan puncak sebentar lalu turun, serta jejak lambat untuk efek mengalir.
 * Tanpa alokasi per panggilan [step]. Murni Kotlin.
 */
class MusicalMotionEngine(
    val bands: Int, var variant: BarsVariant = BarsVariant.FLOWING, var thumpThreshold: Float = 0.09f,
    private val span: Float = SPAN, private val gamma: Float = GAMMA, private val floor: Float = FLOOR
) {
    /** Tinggi batang 0..1 untuk digambar. */
    val shaped = FloatArray(bands)
    /** Jejak lambat di belakang batang (varian Mengalir). */
    val trail = FloatArray(bands)
    /** Posisi puncak yang ditahan (varian Cahaya puncak). */
    val peaks = FloatArray(bands)
    /** Kekuatan dentuman 0..1: 1 tepat saat dentuman, lalu meluruh. */
    var impact = 0f
        private set

    private val cur = FloatArray(bands)
    private val tmp = FloatArray(bands)
    private val hold = FloatArray(bands)
    private val jit = FloatArray(bands) { sin(it * 12.9898f) * 0.5f }
    private var ref = floor
    private var lowAvg = 0f
    private var cool = 0f

    fun reset() {
        shaped.fill(0f); trail.fill(0f); peaks.fill(0f); cur.fill(0f); hold.fill(0f)
        ref = floor; lowAvg = 0f; cool = 0f; impact = 0f
    }

    /** [x] = batang mentah 0..1 (panjang [bands]); [dt] detik sejak panggilan sebelumnya. */
    fun step(x: FloatArray, dt: Float) {
        if (dt <= 0f) return
        val v = variant
        var m = 0f
        for (b in 0 until bands) m = max(m, x[b])
        ref = max(max(m, ref * exp(-dt / REF_RELEASE_S)), floor)
        val lo = max(ref - span, MIN_LEVEL)
        val span = ref - lo
        val last = (bands - 1).coerceAtLeast(1)
        for (b in 0 until bands) {
            val t = ((x[b] - lo) / span).coerceIn(0f, 1f).pow(gamma)
            val attack = v.attackS * (1f + v.jitter * jit[b] * 2f)
            val release = v.releaseS * (0.7f + 0.6f * b / last)
            val tau = if (t > cur[b]) attack else release
            cur[b] += (t - cur[b]) * (1f - exp(-dt / tau))
        }
        for (b in 0 until bands) tmp[b] = 0.25f * cur[max(b - 1, 0)] + 0.5f * cur[b] + 0.25f * cur[min(b + 1, bands - 1)]
        for (b in 0 until bands) shaped[b] = (1f - v.smooth) * cur[b] + v.smooth * tmp[b]
        var g = 0
        while (g < bands) {
            val end = min(bands, g + v.group)
            var s = 0f
            for (b in g until end) s += shaped[b]
            val mean = s / (end - g)
            for (b in g until end) shaped[b] = shaped[b] * (1f - v.groupMix) + mean * v.groupMix
            g += v.group
        }
        // Dentuman: bass naik jauh di atas rata-rata geraknya, dengan jeda singkat antar dentuman.
        val k = min(6, bands)
        var low = 0f
        for (b in 0 until k) low += x[b]
        low /= k
        val flux = low - lowAvg
        lowAvg += (low - lowAvg) * (1f - exp(-dt / 0.25f))
        cool -= dt
        if (flux > thumpThreshold && low > 0.4f && cool <= 0f) { impact = 1f; cool = 0.2f } else impact *= exp(-dt / 0.12f)
        val decay = PEAK_FALL * dt
        for (b in 0 until bands) {
            if (impact > 0.01f) {
                val d = (b - 2f) / 3.5f
                shaped[b] = min(1f, shaped[b] * (1f + 0.3f * impact * exp(-d * d)))
            }
            if (shaped[b] >= peaks[b]) { peaks[b] = shaped[b]; hold[b] = PEAK_HOLD_S }
            else { hold[b] -= dt; if (hold[b] <= 0f) peaks[b] = max(shaped[b], peaks[b] - decay) }
            trail[b] += (shaped[b] - trail[b]) * (1f - exp(-dt / TRAIL_S))
        }
    }

    private companion object {
        const val FLOOR = 0.45f        // di bawah ini dianggap hening: tidak diperkuat
        const val SPAN = 0.34f         // rentang dB yang ditampilkan di bawah puncak
        const val MIN_LEVEL = 0.1f
        const val GAMMA = 1.3f
        const val REF_RELEASE_S = 2.5f
        const val PEAK_HOLD_S = 0.22f
        const val PEAK_FALL = 0.7f
        const val TRAIL_S = 0.35f
    }
}
