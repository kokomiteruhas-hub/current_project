package com.localify.app.domain.playback

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Bass digital: filter low-shelf biquad (resep RBJ, kemiringan S = 1) yang menaikkan frekuensi di bawah [freqHz]
 * sebesar [gainDb], dihitung langsung pada sampel suara sehingga tidak bergantung pada driver, DTS, atau
 * Bluetooth. Koefisien dan status memakai Double: untuk frekuensi serendah 100 Hz pada 44,1 kHz, pole filter sangat
 * dekat dengan 1 sehingga Float 32-bit menimbulkan derau pembulatan yang terdengar seperti kresek. Murni Kotlin
 * (tanpa Android) agar respons frekuensinya dapat dites. Satu objek per keluaran (status per kanal), tidak aman
 * dipakai dari banyak thread sekaligus.
 */
class LowShelfFilter(
    private val sampleRate: Int,
    private val channels: Int,
    private val freqHz: Float = DEFAULT_FREQ_HZ
) {
    private var b0 = 1.0
    private var b1 = 0.0
    private var b2 = 0.0
    private var a1 = 0.0
    private var a2 = 0.0
    private var currentGainDb = 0f

    // Status per kanal: x[n-1], x[n-2], y[n-1], y[n-2] (Double).
    private val x1 = DoubleArray(channels)
    private val x2 = DoubleArray(channels)
    private val y1 = DoubleArray(channels)
    private val y2 = DoubleArray(channels)

    /** Headroom kecil sebelum filter (-gain/[HEADROOM_DIVISOR] dB, maks -1 dB). Pencegahan clipping utama ada di pembatas khusus bass ([lim]), bukan peredaman seluruh sinyal. */
    private var preGain = 1.0

    /** Gain pembatas bass per kanal (1 = tanpa pembatasan). Hanya komponen yang ditambahkan filter yang dikurangi, sehingga vokal dan treble tidak ikut turun. */
    private val lim = DoubleArray(channels) { 1.0 }
    private val releaseCoef = 1.0 - exp(-1.0 / (LIMITER_RELEASE_S * sampleRate))

    val gainDb: Float get() = currentGainDb

    fun setGainDb(gainDb: Float) {
        val g = gainDb.coerceIn(0f, MAX_GAIN_DB)
        if (g == currentGainDb) return
        currentGainDb = g
        updateCoefficients()
    }

    fun reset() {
        x1.fill(0.0); x2.fill(0.0); y1.fill(0.0); y2.fill(0.0); lim.fill(1.0)
    }

    /**
     * Memproses satu sampel (-1..1) pada [channel]. Gain 0 = lolos tanpa perubahan (bit-exact). Keluaran tidak pernah melewati +-1: bila
     * penambahan bass akan melewati [CEILING], hanya penambahan itu yang dikurangi (serangan seketika, pelepasan [LIMITER_RELEASE_S]).
     */
    fun process(sample: Float, channel: Int): Float {
        if (currentGainDb == 0f) return sample
        val x = sample * preGain
        val y = b0 * x + b1 * x1[channel] + b2 * x2[channel] - a1 * y1[channel] - a2 * y2[channel]
        x2[channel] = x1[channel]; x1[channel] = x
        y2[channel] = y1[channel]; y1[channel] = y
        val d = y - x                       // komponen bass yang ditambahkan filter
        val target = x + d
        var gi = 1.0
        if (abs(target) > CEILING) gi = if (abs(d) < 1e-12) 1.0 else ((CEILING * sign(target) - x) / d).coerceIn(0.0, 1.0)
        var g = lim[channel]
        g = if (gi < g) gi else g + (gi - g) * releaseCoef
        lim[channel] = g
        return (x + g * d).toFloat().coerceIn(-1f, 1f)
    }

    private fun updateCoefficients() {
        if (currentGainDb == 0f) {
            b0 = 1.0; b1 = 0.0; b2 = 0.0; a1 = 0.0; a2 = 0.0; preGain = 1.0
            reset()
            return
        }
        val a = 10.0.pow(currentGainDb / 40.0)
        val w0 = 2.0 * PI * freqHz / sampleRate
        val cosW = cos(w0)
        val sinW = sin(w0)
        val alpha = sinW / 2.0 * sqrt(2.0)   // S = 1
        val sqrtA2alpha = 2.0 * sqrt(a) * alpha
        val nb0 = a * ((a + 1) - (a - 1) * cosW + sqrtA2alpha)
        val nb1 = 2 * a * ((a - 1) - (a + 1) * cosW)
        val nb2 = a * ((a + 1) - (a - 1) * cosW - sqrtA2alpha)
        val na0 = (a + 1) + (a - 1) * cosW + sqrtA2alpha
        val na1 = -2 * ((a - 1) + (a + 1) * cosW)
        val na2 = (a + 1) + (a - 1) * cosW - sqrtA2alpha
        b0 = nb0 / na0; b1 = nb1 / na0; b2 = nb2 / na0
        a1 = na1 / na0; a2 = na2 / na0
        preGain = 10.0.pow(-currentGainDb / HEADROOM_DIVISOR / 20.0)
    }

    companion object {
        const val DEFAULT_FREQ_HZ = 100f
        const val MAX_GAIN_DB = 12f
        /** Headroom global = gain/12 dB (maks. 1 dB), divalidasi lewat respons filter dan tes puncak. */
        const val HEADROOM_DIVISOR = 12.0
        /** Batas puncak keluaran (di bawah skala penuh). */
        const val CEILING = 0.985
        const val LIMITER_RELEASE_S = 0.04
        private const val KNEE = 0.9f

        /**
         * Pembatas lembut: di bawah 0,9 lolos, di atasnya dimampatkan mulus mendekati 1,0 (tidak pernah memecah
         * melewati +-1,0).
         */
        fun softClip(x: Float): Float {
            val ax = abs(x)
            if (ax <= KNEE) return x
            val over = (ax - KNEE) / (1f - KNEE)
            return sign(x) * (KNEE + (1f - KNEE) * tanh(over))
        }
    }
}

/** Pemetaan slider Bass ke dorongan bass digital. */
object DigitalBass {
    /** Dorongan maksimum pada kekuatan 100% (sesuai keputusan pengguna: +12 dB). */
    const val MAX_GAIN_DB = LowShelfFilter.MAX_GAIN_DB

    /** Perubahan gain maksimum per buffer (dB) agar slider tidak menimbulkan klik. */
    const val MAX_STEP_DB = 0.5f

    fun gainDb(enabled: Boolean, strength: Int): Float =
        if (!enabled) 0f else MAX_GAIN_DB * AudioEffectLevels.clampStrength(strength) / AudioEffectLevels.STRENGTH_MAX

    /** Satu langkah menuju [target] dengan laju terbatas [MAX_STEP_DB]. */
    fun slew(current: Float, target: Float): Float {
        val diff = target - current
        return if (kotlin.math.abs(diff) <= MAX_STEP_DB) target else current + MAX_STEP_DB * kotlin.math.sign(diff)
    }
}
