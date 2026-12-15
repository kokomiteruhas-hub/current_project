package com.localify.app.domain.playback

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** FFT radix-2 di tempat (panjang pangkat dua). Murni Kotlin. */
object Fft {
    fun transform(re: FloatArray, im: FloatArray) {
        val n = re.size
        require(n > 0 && (n and (n - 1)) == 0 && im.size == n) { "Panjang harus pangkat dua" }
        var j = 0
        for (i in 1 until n) { // urutan bit terbalik
            var bit = n shr 1
            while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
            j = j xor bit
            if (i < j) { val tr = re[i]; re[i] = re[j]; re[j] = tr; val ti = im[i]; im[i] = im[j]; im[j] = ti }
        }
        var len = 2
        while (len <= n) {
            val ang = -2.0 * PI / len
            val wr = cos(ang).toFloat(); val wi = sin(ang).toFloat()
            var i = 0
            while (i < n) {
                var cr = 1f; var ci = 0f
                for (k in 0 until len / 2) {
                    val a = i + k; val b = a + len / 2
                    val xr = re[b] * cr - im[b] * ci
                    val xi = re[b] * ci + im[b] * cr
                    re[b] = re[a] - xr; im[b] = im[a] - xi
                    re[a] += xr; im[a] += xi
                    val ncr = cr * wr - ci * wi
                    ci = cr * wi + ci * wr
                    cr = ncr
                }
                i += len
            }
            len = len shl 1
        }
    }
}

/**
 * Mengubah sampel mono (-1..1) menjadi [bands] tinggi batang 0..1 berskala logaritmik (40 Hz sampai maks. 12 kHz), dengan jendela Hann,
 * skala desibel (-70..0 dB), dan kemiringan +4,5 dB per oktaf.
 *
 * Resolusi: semua batang memakai FFT [fftSize]. Bila [bassFftSize] > [fftSize] ("gabungan"), [bassBands] batang pertama (bass) dihitung dari
 * FFT yang lebih besar (resolusi bass lebih halus, jendela lebih panjang) dan sisanya tetap dari [fftSize] (tetap cepat). [samples] harus
 * sepanjang sedikitnya [windowSize] dan berisi sampel TERBARU di ujungnya; tiap FFT memakai ekor larik sepanjang ukurannya.
 */
class SpectrumAnalyzer(
    val sampleRate: Int, val bands: Int = 32, val fftSize: Int = 1024,
    val bassFftSize: Int = fftSize, val bassBands: Int = DEFAULT_BASS_BANDS
) {
    private val tiltDb = FloatArray(bands)
    private val main = Resolution(fftSize)
    private val bass: Resolution? = if (bassFftSize > fftSize) Resolution(bassFftSize) else null

    /** Panjang larik sampel minimum untuk [analyze]. */
    val windowSize: Int = if (bass != null) bassFftSize else fftSize

    init {
        val fMin = 40f
        val fMax = min(12_000f, sampleRate / 2f * 0.95f)
        val ratio = (fMax / fMin).toDouble()
        for (b in 0 until bands) {
            val f0 = fMin * ratio.pow(b.toDouble() / bands).toFloat()
            val f1 = fMin * ratio.pow((b + 1.0) / bands).toFloat()
            tiltDb[b] = 4.5f * log2(((f0 + f1) / 2f) / 1000f)
        }
    }

    /** Satu ukuran FFT beserta pemetaan batang ke bin-nya. */
    private inner class Resolution(val n: Int) {
        private val window = FloatArray(n) { (0.5 - 0.5 * cos(2.0 * PI * it / (n - 1))).toFloat() }
        private val re = FloatArray(n)
        private val im = FloatArray(n)
        private val lo = IntArray(bands)
        private val hi = IntArray(bands)

        init {
            val fMin = 40f
            val fMax = min(12_000f, sampleRate / 2f * 0.95f)
            val ratio = (fMax / fMin).toDouble()
            for (b in 0 until bands) {
                val f0 = fMin * ratio.pow(b.toDouble() / bands).toFloat()
                val f1 = fMin * ratio.pow((b + 1.0) / bands).toFloat()
                lo[b] = (f0 * n / sampleRate).toInt().coerceIn(1, n / 2 - 1)
                hi[b] = max(lo[b] + 1, (f1 * n / sampleRate).toInt()).coerceAtMost(n / 2)
            }
        }

        /** Mengisi [out] untuk [count] batang pertama dari [n] sampel terakhir di [samples]. */
        fun fill(samples: FloatArray, out: FloatArray, count: Int) {
            val offset = samples.size - n
            for (i in 0 until n) { re[i] = samples[offset + i] * window[i]; im[i] = 0f }
            Fft.transform(re, im)
            val norm = n / 4f
            for (b in 0 until count) {
                var peak = 0f
                for (k in lo[b] until hi[b]) peak = max(peak, sqrt(re[k] * re[k] + im[k] * im[k]) / norm)
                val db = 20f * log10(peak + 1e-9f) + tiltDb[b]
                out[b] = ((db + 70f) / 70f).coerceIn(0f, 1f)
            }
        }
    }

    /** [out] sepanjang [bands]. Hening menghasilkan nol. */
    fun analyze(samples: FloatArray, out: FloatArray) {
        require(samples.size >= windowSize) { "Butuh sedikitnya $windowSize sampel, ada ${samples.size}" }
        main.fill(samples, out, bands)
        bass?.fill(samples, out, min(bassBands, bands))
    }

    companion object {
        /** Batang 0..11 = 40 sampai sekitar 221 Hz pada 40 batang. */
        const val DEFAULT_BASS_BANDS = 12
    }
}

/**
 * Pilihan uji sementara "Resolusi bass": ukuran FFT untuk semua batang atau gabungan (bass dari FFT lebih besar, sisanya 1024).
 * Bawaan 1024 (perilaku sebelumnya).
 */
enum class BassResolution(val stored: String, val label: String, val mainSize: Int, val bassSize: Int) {
    FFT_1024("1024", "FFT 1024", 1024, 1024),
    FFT_2048("2048", "FFT 2048", 2048, 2048),
    FFT_4096("4096", "FFT 4096", 4096, 4096),
    COMBINED("combined", "Gabungan (bass 4096)", 1024, 4096);

    fun newAnalyzer(sampleRate: Int, bands: Int): SpectrumAnalyzer = SpectrumAnalyzer(sampleRate, bands, mainSize, bassSize)

    companion object {
        val DEFAULT = FFT_1024
        fun fromStored(v: String?): BassResolution = entries.firstOrNull { it.stored == v } ?: DEFAULT
    }
}

/** Pemutar pemilik pengaturan visualizer; Musik dan Video tidak saling menimpa. */
enum class VisualizerPlayer { MUSIC, VIDEO }

/**
 * Gaya visualizer. Satu fondasi data dan mesin gerak. Lima gaya pertama (Mati sampai Ambient) adalah gaya asli dan tidak diubah; 15 gaya setelahnya
 * ditambahkan (renderer di PremiumVisualizer, aturan di [PremiumStyles]). Nilai tersimpan "mirror" dan "line" tetap pemetaan lama (lihat [fromStored]), jadi
 * gaya baru memakai nilai tersimpan lain.
 */
enum class VisualizerStyle(val stored: String, val label: String) {
    OFF("off", "Mati"), BARS("bars", "Spectrum Bars"), WAVEFORM("waveform", "Waveform"), CIRCULAR("circular", "Circular"), AMBIENT("ambient", "Ambient"),
    SPECTRUM("spectrum", "Spectrum"), MIRROR_SPECTRUM("mirror_spectrum", "Mirror Spectrum"), SPECTRUM_3D("spectrum_3d", "3D Spectrum"),
    LED("led", "LED Equalizer"), LINE_SPECTRUM("line_spectrum", "Line Spectrum"), RADIAL("radial", "Radial Spectrum"),
    PARTICLE("particle", "Particle"), LIQUID("liquid", "Liquid"), PLASMA("plasma", "Plasma"), GEOMETRIC("geometric", "Geometric"), TUNNEL("tunnel", "Tunnel"),
    OSCILLOSCOPE("oscilloscope", "Oscilloscope"), GRADIENT_FLOW("gradient_flow", "Gradient Flow"), FIRE("fire", "Fire"), SMOKE("smoke", "Smoke"), GALAXY("galaxy", "Galaxy");

    companion object {
        /** Nilai tersimpan dari desain lama dipetakan ke penggantinya: mirror -> Spectrum Bars, line -> Waveform. */
        fun fromStored(v: String?): VisualizerStyle = when (v) {
            "mirror" -> BARS
            "line" -> WAVEFORM
            else -> entries.firstOrNull { it.stored == v } ?: OFF
        }
    }
}

/** Intensitas: pengali tinggi batang. */
enum class VisualizerIntensity(val stored: String, val label: String, val gain: Float) {
    LOW("low", "Rendah", 0.7f), MEDIUM("medium", "Sedang", 1f), HIGH("high", "Tinggi", 1.4f);

    companion object { fun fromStored(v: String?): VisualizerIntensity = entries.firstOrNull { it.stored == v } ?: MEDIUM }
}

/** Wadah di layar tempat visualizer digambar; satu panggilan UI per wadah, hanya yang cocok dengan posisi terpilih yang tampil. */
enum class VisualizerSlot { COVER, BELOW_COVER, BETWEEN, SCREEN, VIDEO }

/**
 * Posisi visualizer. Atas, tengah, dan bawah berlaku di dalam sampul (Musik) atau di dalam video (Video); posisi lain khusus:
 * di bawah sampul, antara info lagu dan kontrol, mengelilingi sampul, latar layar (Musik); di luar gambar video, sudut, tepi layar (Video).
 * Tiap gaya hanya menawarkan posisi yang masuk akal untuknya ([options]); yang pertama adalah bawaan.
 */
enum class VisualizerPosition(val stored: String, val label: String) {
    TOP("top", "Atas"), CENTER("center", "Tengah"), BOTTOM("bottom", "Bawah"),
    BELOW_COVER("below_cover", "Di bawah sampul"), BETWEEN("between", "Antara info dan kontrol"),
    AROUND("around", "Mengelilingi sampul"), BACKGROUND("background", "Latar layar"),
    OUTSIDE("outside", "Di luar gambar video"), CORNER("corner", "Sudut"), EDGE("edge", "Tepi layar");

    /** Label yang menyebut wadahnya: atas/tengah/bawah di Musik berarti di dalam sampul. */
    fun labelFor(player: VisualizerPlayer): String = when {
        player == VisualizerPlayer.MUSIC && this == TOP -> "Di sampul, atas"
        player == VisualizerPlayer.MUSIC && this == CENTER -> "Di sampul, tengah"
        player == VisualizerPlayer.MUSIC && this == BOTTOM -> "Di sampul, bawah"
        else -> label
    }

    fun slot(player: VisualizerPlayer): VisualizerSlot = when {
        player == VisualizerPlayer.VIDEO -> VisualizerSlot.VIDEO
        this == BELOW_COVER -> VisualizerSlot.BELOW_COVER
        this == BETWEEN -> VisualizerSlot.BETWEEN
        this == BACKGROUND -> VisualizerSlot.SCREEN
        else -> VisualizerSlot.COVER
    }

    companion object {
        fun fromStoredOrNull(v: String?): VisualizerPosition? = entries.firstOrNull { it.stored == v }
        fun fromStored(v: String?): VisualizerPosition = fromStoredOrNull(v) ?: BOTTOM

        fun options(player: VisualizerPlayer, style: VisualizerStyle): List<VisualizerPosition> = when (player) {
            VisualizerPlayer.MUSIC -> when (style) {
                VisualizerStyle.BARS -> listOf(BELOW_COVER, BOTTOM, CENTER, TOP, BETWEEN)
                VisualizerStyle.WAVEFORM -> listOf(BETWEEN, BELOW_COVER)
                VisualizerStyle.CIRCULAR -> listOf(AROUND)
                VisualizerStyle.AMBIENT -> listOf(BACKGROUND)
                VisualizerStyle.OFF -> emptyList()
                else -> PremiumStyles.positions(player, style)
            }
            VisualizerPlayer.VIDEO -> when (style) {
                VisualizerStyle.BARS -> listOf(BOTTOM, OUTSIDE, TOP, CENTER)
                VisualizerStyle.WAVEFORM -> listOf(OUTSIDE, BOTTOM)
                VisualizerStyle.CIRCULAR -> listOf(CORNER)
                VisualizerStyle.AMBIENT -> listOf(EDGE)
                VisualizerStyle.OFF -> emptyList()
                else -> PremiumStyles.positions(player, style)
            }
        }

        fun defaultFor(player: VisualizerPlayer, style: VisualizerStyle): VisualizerPosition = options(player, style).firstOrNull() ?: BOTTOM

        /** Posisi tersimpan bila masih valid untuk gaya ini; selain itu bawaan gaya (mis. setelah ganti gaya atau pengguna baru). */
        fun resolve(player: VisualizerPlayer, style: VisualizerStyle, stored: VisualizerPosition?): VisualizerPosition =
            stored?.takeIf { it in options(player, style) } ?: defaultFor(player, style)
    }
}

/**
 * Ukuran visualizer sebagai slider [pct] 0..100 (bukan tiga pilihan). Titik acuan: 0 = Kecil lama, 50 = Sedang lama, 75 = Besar lama, 100 = maksimum baru
 * (lebih besar dari Besar lama). Antar titik diinterpolasi linier. Nilai tersimpan lama "small"/"medium"/"large" tetap terbaca (dipetakan ke 0/50/75).
 * Ini hanya PREFERENSI; ukuran efektif dibatasi tata letak (ruang layar) tanpa mengubah nilai ini.
 */
data class VisualizerSize(val pct: Int = 50) {
    val stored: String get() = pct.toString()
    /** Tinggi sebagai bagian dari tinggi sampul/video. */
    val fraction: Float get() = interp(0.30f, 0.42f, 0.55f, 0.72f)
    /** Tinggi strip (dp) bila visualizer di wadah sendiri. */
    val stripDp: Float get() = interp(40f, 56f, 80f, 120f)
    /** Sisi kotak sudut (dp) di Video. */
    val cornerDp: Float get() = interp(72f, 96f, 128f, 176f)
    /** Tinggi maksimum dok Video (dp). */
    val dockDp: Float get() = interp(40f, 44f, 52f, 64f)
    /** Teks indikator untuk slider, mis. "Sedang (50%)". */
    val label: String get() = when {
        pct <= 12 -> "Kecil"; pct in 38..62 -> "Sedang"; pct in 68..82 -> "Besar"; pct >= 96 -> "Maks"; else -> ""
    }.let { if (it.isEmpty()) "$pct%" else "$it ($pct%)" }

    private fun interp(a: Float, b: Float, c: Float, d: Float): Float {
        val p = pct.coerceIn(0, 100)
        return when {
            p <= 50 -> a + (b - a) * (p / 50f)
            p <= 75 -> b + (c - b) * ((p - 50) / 25f)
            else -> c + (d - c) * ((p - 75) / 25f)
        }
    }

    companion object {
        val SMALL = VisualizerSize(0); val MEDIUM = VisualizerSize(50); val LARGE = VisualizerSize(75); val MAX = VisualizerSize(100)
        const val STEP = 5
        fun fromStored(v: String?): VisualizerSize = when (v) {
            "small" -> SMALL; "medium" -> MEDIUM; "large" -> LARGE
            else -> v?.toIntOrNull()?.let { VisualizerSize(it.coerceIn(0, 100)) } ?: MEDIUM
        }
    }
}

/** Latar di belakang visualizer. (Blur video khusus pemutar video menyusul di tahap berikutnya.) */
enum class VisualizerBackground(val stored: String, val label: String) {
    NONE("none", "Mati"), DIM("dim", "Kaca"), GRADIENT("gradient", "Adaptif");
    companion object { fun fromStored(v: String?): VisualizerBackground = entries.firstOrNull { it.stored == v } ?: GRADIENT }
}

/** Ambang lonjakan bass (skala dB 0..1) yang dianggap dentuman; makin kecil makin peka. */
fun thumpThreshold(level: VisualizerIntensity): Float = when (level) {
    VisualizerIntensity.LOW -> 0.14f
    VisualizerIntensity.MEDIUM -> 0.09f
    VisualizerIntensity.HIGH -> 0.05f
}

/**
 * Pengaturan visualizer satu pemutar (sekarang: Musik). [delayMs] = penundaan tampilan agar sejajar dengan suara yang terdengar (suara di
 * jalur audio lebih awal dari speaker/Bluetooth). [opacityPct] = kepekatan batang. [thump] = kepekaan dentuman.
 */
data class VisualizerSettings(
    val style: VisualizerStyle = VisualizerStyle.OFF,
    val intensity: VisualizerIntensity = VisualizerIntensity.MEDIUM,
    val delayMs: Int = DEFAULT_DELAY_MS,
    val thump: VisualizerIntensity = VisualizerIntensity.MEDIUM,
    val variant: BarsVariant = BarsVariant.FLOWING,
    val position: VisualizerPosition = VisualizerPosition.BOTTOM,
    val size: VisualizerSize = VisualizerSize.MEDIUM,
    val background: VisualizerBackground = VisualizerBackground.GRADIENT,
    val opacityPct: Int = 100,
    /** Uji sementara: ukuran FFT untuk analisis (bawaan 1024). Dipakai bersama oleh Musik dan Video (soal analisis suara, bukan tampilan). */
    val bassRes: BassResolution = BassResolution.DEFAULT,
    /** Redesain Kapsul Aurora. [design] bawaan AURORA; CLASSIC = empat varian lama ([variant]). Nilai lama ([background], [variant]) tetap disimpan. */
    val design: BarsDesign = BarsDesign.AURORA,
    val colorMode: ColorMode = ColorMode.COVER,
    /** Hanya Video: gaya Ambient (cahaya tepi layar) berjalan bersamaan dengan gaya utama, memakai pengaturan warna yang sama. Musik tidak menggabungkan gaya. */
    val ambientAlso: Boolean = false,
    val palette: VisualizerPalette = VisualizerPalette.CYAN_TEAL,
    val manualHue: Int = DEFAULT_HUE,
    /** Pantulan tipis (hanya Musik; di Video selalu dianggap mati). */
    val reflection: Boolean = true,
    /** Mode hemat: sumber (Otomatis/Manual) dan pilihan manual terakhir. Pilihan manual selalu disimpan, juga saat Otomatis; Battery Saver tak pernah menimpanya. Satu untuk Musik dan Video. */
    val powerSource: PowerSource = PowerSource.AUTO,
    val powerManualOn: Boolean = false
) {
    companion object {
        const val DEFAULT_DELAY_MS = 250
        const val DEFAULT_HUE = 190
        fun parseHue(v: String?): Int = v?.toIntOrNull()?.let { AuroraPalette.normalizeHue(it) } ?: DEFAULT_HUE
        val OPACITY_OPTIONS = listOf(40, 60, 80, 100)
        fun parseOpacity(v: String?): Int = v?.toIntOrNull()?.takeIf { it in OPACITY_OPTIONS } ?: 100
        val DELAY_OPTIONS = listOf(0, 100, 150, 200, 250, 300, 400, 500)
        fun parseDelay(v: String?): Int = v?.toIntOrNull()?.takeIf { it in DELAY_OPTIONS } ?: DEFAULT_DELAY_MS
    }
}
