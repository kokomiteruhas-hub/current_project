package com.localify.app.domain.playback

import kotlin.math.exp
import kotlin.math.max
import kotlin.random.Random

/** Keluarga gaya visualizer tambahan: SPECTRUM = bentuk melebar (strip), ABSTRACT = komposisi bebas yang butuh ruang lebih. */
enum class PremiumFamily { SPECTRUM, ABSTRACT }

/** Aturan gaya visualizer tambahan (15 gaya). Murni, dites JVM. Lima gaya lama tidak melewati objek ini. */
object PremiumStyles {
    fun isPremium(style: VisualizerStyle): Boolean = style.ordinal > VisualizerStyle.AMBIENT.ordinal

    fun family(style: VisualizerStyle): PremiumFamily = when (style) {
        VisualizerStyle.SPECTRUM, VisualizerStyle.MIRROR_SPECTRUM, VisualizerStyle.SPECTRUM_3D, VisualizerStyle.LED, VisualizerStyle.LINE_SPECTRUM,
        VisualizerStyle.OSCILLOSCOPE -> PremiumFamily.SPECTRUM
        else -> PremiumFamily.ABSTRACT
    }

    /**
     * Gaya yang di Video memakai tata letak strip yang SAMA dengan Batang dan Gelombang ([VisualizerLayout.video]: pita hitam, di atas zona subtitle dan HUD, mengikuti
     * orientasi, layar penuh, dan inset; disembunyikan bila ruang kurang). Selain itu (bentuk ringkas/bulat) di sudut seperti Lingkaran.
     */
    fun usesVideoStrip(style: VisualizerStyle): Boolean = when (style) {
        VisualizerStyle.SPECTRUM, VisualizerStyle.MIRROR_SPECTRUM, VisualizerStyle.SPECTRUM_3D, VisualizerStyle.LED, VisualizerStyle.LINE_SPECTRUM,
        VisualizerStyle.OSCILLOSCOPE, VisualizerStyle.GRADIENT_FLOW, VisualizerStyle.FIRE, VisualizerStyle.SMOKE, VisualizerStyle.LIQUID -> true
        else -> false
    }

    /**
     * Posisi yang ditawarkan (yang pertama = bawaan), mengikuti aturan gaya lama. Musik: hanya strip yang tidak menimpa sampul (seperti Gelombang: Antara info dan
     * kontrol, Di bawah sampul); gaya abstrak boleh juga jadi Latar layar (seperti Ambient, dengan kepekatan dikurangi saat digambar). Video: gaya strip mengikuti pilihan
     * Gelombang (penempatannya dikunci oleh tata letak otomatis), gaya ringkas hanya Sudut seperti Lingkaran.
     */
    fun positions(player: VisualizerPlayer, style: VisualizerStyle): List<VisualizerPosition> = when (player) {
        VisualizerPlayer.MUSIC ->
            if (family(style) == PremiumFamily.SPECTRUM) listOf(VisualizerPosition.BETWEEN, VisualizerPosition.BELOW_COVER)
            else listOf(VisualizerPosition.BETWEEN, VisualizerPosition.BELOW_COVER, VisualizerPosition.BACKGROUND)
        VisualizerPlayer.VIDEO ->
            if (usesVideoStrip(style)) listOf(VisualizerPosition.OUTSIDE, VisualizerPosition.BOTTOM) else listOf(VisualizerPosition.CORNER)
    }

    /** Kepekatan gaya latar layar Musik: dikurangi agar sampul dan teks tetap terbaca (seperti Ambient, yang alfanya dibatasi). */
    const val BACKGROUND_OPACITY = 0.5f
}

/** Matematika kecil bersama renderer gaya tambahan. */
object VizMath {
    /** Rata-rata pita [from, to) (dijepit ke ukuran larik); 0 bila rentang kosong. */
    fun energy(bars: FloatArray, from: Int, to: Int): Float {
        val a = from.coerceIn(0, bars.size); val b = to.coerceIn(a, bars.size)
        if (b <= a) return 0f
        var sum = 0f
        for (i in a until b) sum += bars[i]
        return sum / (b - a)
    }

    /** Penghalusan attack/release yang tidak bergantung laju bingkai: naik cepat ([attackS]) dan turun pelan ([releaseS]). */
    fun follow(prev: Float, target: Float, dt: Float, attackS: Float, releaseS: Float): Float {
        val tau = max(1e-3f, if (target > prev) attackS else releaseS)
        val k = 1f - exp(-dt.coerceAtLeast(0f) / tau)
        return prev + (target - prev) * k
    }

    /** Jumlah segmen LED menyala untuk nilai 0..1 dari [segments] segmen (pembulatan terdekat). */
    fun litSegments(v: Float, segments: Int): Int = (v.coerceIn(0f, 1f) * segments + 0.5f).toInt().coerceIn(0, segments)

    /** Indeks pita 0..[bands]-1 untuk posisi 0..1 (dijepit). */
    fun bandAt(position: Float, bands: Int): Int = (position.coerceIn(0f, 1f) * (bands - 1) + 0.5f).toInt().coerceIn(0, bands - 1)
}

/** Riwayat singkat spektrum (cincin) untuk efek kedalaman: [get] 0 = terbaru. Larik dialokasi sekali. */
class BandHistory(val layers: Int, val bands: Int) {
    private val data = Array(layers) { FloatArray(bands) }
    private var head = 0
    var filled = 0
        private set

    fun push(src: FloatArray) {
        head = (head + 1) % layers
        val dst = data[head]
        for (i in 0 until bands) dst[i] = if (i < src.size) src[i] else 0f
        if (filled < layers) filled++
    }

    /** Lapisan umur [age] (0 terbaru); lapisan yang belum terisi bernilai nol. */
    fun get(age: Int): FloatArray = data[((head - age) % layers + layers) % layers]

    fun clear() { for (d in data) d.fill(0f); filled = 0 }
}

/**
 * Medan partikel struktur-larik (tanpa objek per partikel), koordinat ternormalisasi 0..1 dalam area gambar. Dipakai Particle, Smoke, dan bara Fire.
 * Deterministik untuk [seed] yang sama (uji). Jumlah partikel hidup dibatasi [capacity]; pemijahan mengikuti energi suara.
 */
class ParticleField(val capacity: Int, seed: Int) {
    enum class Mode { PARTICLE, SMOKE, EMBER }

    val x = FloatArray(capacity); val y = FloatArray(capacity)
    val vx = FloatArray(capacity); val vy = FloatArray(capacity)
    val life = FloatArray(capacity); val maxLife = FloatArray(capacity)
    val size = FloatArray(capacity); val hue = IntArray(capacity)
    private val rnd = Random(seed)
    private var acc = 0f
    private var clock = 0f

    fun reset() { life.fill(0f); acc = 0f; clock = 0f }

    fun aliveCount(): Int { var n = 0; for (i in 0 until capacity) if (life[i] > 0f) n++; return n }

    /** Umur ternormalisasi 0 (baru) .. 1 (habis). */
    fun age(i: Int): Float = if (maxLife[i] <= 0f) 1f else (1f - life[i] / maxLife[i]).coerceIn(0f, 1f)

    fun step(dt: Float, mode: Mode, bass: Float, mid: Float, treble: Float, beat: Float, budget: Int = capacity) {
        clock += dt
        // Gerak partikel hidup.
        for (i in 0 until capacity) {
            if (life[i] <= 0f) continue
            life[i] -= dt
            when (mode) {
                Mode.PARTICLE -> {
                    val swirl = (0.10f + 0.30f * mid) * dt
                    val nvx = vx[i] - vy[i] * swirl * 4f; val nvy = vy[i] + vx[i] * swirl * 4f
                    vx[i] = nvx * (1f - 0.35f * dt); vy[i] = nvy * (1f - 0.35f * dt)
                }
                Mode.SMOKE -> {
                    vx[i] += kotlin.math.sin(clock * 0.9f + size[i] * 9f) * 0.05f * dt
                    vy[i] *= (1f - 0.12f * dt)
                }
                Mode.EMBER -> {
                    vx[i] += kotlin.math.sin(clock * 3f + size[i] * 11f) * 0.25f * dt
                }
            }
            x[i] += vx[i] * dt; y[i] += vy[i] * dt
        }
        // Pemijahan sebanding dengan energi; berhenti saat hening.
        val energy = (0.6f * bass + 0.3f * mid + 0.1f * treble)
        val rate = when (mode) {
            Mode.PARTICLE -> 4f + 46f * energy + 40f * beat
            Mode.SMOKE -> 1.2f + 11f * energy
            Mode.EMBER -> 2f + 26f * energy + 18f * beat
        }
        if (energy < 0.015f && beat < 0.05f) { acc = 0f; return }
        acc += rate * dt
        var cap = 0
        for (i in 0 until capacity) if (life[i] > 0f) cap++
        var i = 0
        while (acc >= 1f && i < capacity && cap < budget) {
            if (life[i] <= 0f) { spawn(i, mode, bass, mid, beat); cap++; acc -= 1f }
            i++
        }
        if (acc > 3f) acc = 3f
    }

    private fun spawn(i: Int, mode: Mode, bass: Float, mid: Float, beat: Float) {
        size[i] = rnd.nextFloat(); hue[i] = rnd.nextInt(3)
        when (mode) {
            Mode.PARTICLE -> {
                val a = rnd.nextFloat() * 6.2831855f
                val sp = 0.04f + 0.20f * bass + 0.16f * beat + 0.05f * rnd.nextFloat()
                val r = 0.02f + 0.05f * rnd.nextFloat()
                x[i] = 0.5f + kotlin.math.cos(a) * r; y[i] = 0.5f + kotlin.math.sin(a) * r
                vx[i] = kotlin.math.cos(a) * sp; vy[i] = kotlin.math.sin(a) * sp
                maxLife[i] = 1.6f + 1.8f * rnd.nextFloat()
            }
            Mode.SMOKE -> {
                x[i] = 0.1f + 0.8f * rnd.nextFloat(); y[i] = 1.04f
                vx[i] = (rnd.nextFloat() - 0.5f) * 0.05f; vy[i] = -(0.07f + 0.16f * (bass + mid) * 0.5f + 0.05f * rnd.nextFloat())
                maxLife[i] = 3.2f + 2.4f * rnd.nextFloat()
            }
            Mode.EMBER -> {
                x[i] = 0.1f + 0.8f * rnd.nextFloat(); y[i] = 0.98f
                vx[i] = (rnd.nextFloat() - 0.5f) * 0.06f; vy[i] = -(0.20f + 0.35f * bass + 0.12f * beat + 0.15f * rnd.nextFloat())
                maxLife[i] = 0.8f + 1.0f * rnd.nextFloat()
            }
        }
        life[i] = maxLife[i]
    }
}
