package com.localify.app.domain.audio

/** Mode stereo audio video (ala MX Player). Berlaku hanya untuk video; musik tidak berubah. */
enum class StereoMode(val stored: Int, val label: String) {
    NORMAL(0, "Normal"), SWAP(1, "Tukar kanan-kiri"), MONO(2, "Mono"), LEFT(3, "Kiri saja"), RIGHT(4, "Kanan saja");

    /** Sampel keluaran kiri dari sampel masukan [l] dan [r]. */
    fun left(l: Float, r: Float): Float = when (this) { NORMAL, LEFT -> l; SWAP, RIGHT -> r; MONO -> (l + r) * 0.5f }

    /** Sampel keluaran kanan dari sampel masukan [l] dan [r]. */
    fun right(l: Float, r: Float): Float = when (this) { NORMAL, RIGHT -> r; SWAP, LEFT -> l; MONO -> (l + r) * 0.5f }

    companion object {
        fun fromStored(v: Int?): StereoMode = entries.firstOrNull { it.stored == v } ?: NORMAL
    }
}

/** Batas penyelarasan audio terhadap gambar (milidetik); positif = suara lebih lambat, negatif = suara lebih cepat. */
object AudioSync {
    const val MAX_MS = 2000
    const val STEP_FINE_MS = 10
    const val STEP_COARSE_MS = 100
    fun clamp(ms: Int): Int = ms.coerceIn(-MAX_MS, MAX_MS)
    fun format(ms: Int): String = (if (ms > 0) "+" else "") + "$ms ms"
}

/**
 * Perencana penundaan audio. Positif: menyisipkan hening di awal aliran; negatif: membuang sampel awal (suara maju). Dipakai setelah flush (seek, item baru)
 * dengan [reset] dan saat pengguna menggeser nilai selagi memutar dengan [change] (selisih saja). Murni, dites di JVM.
 */
class AudioDelayPlanner {
    var appliedMs = 0; private set
    var pendingSilenceFrames = 0L; private set
    var pendingSkipFrames = 0L; private set

    private fun frames(ms: Int, sampleRate: Int): Long = ms.toLong() * sampleRate / 1000L

    /** Aliran dimulai ulang: seluruh penundaan [targetMs] diterapkan dari awal. */
    fun reset(targetMs: Int, sampleRate: Int) {
        appliedMs = targetMs
        pendingSilenceFrames = if (targetMs > 0) frames(targetMs, sampleRate) else 0L
        pendingSkipFrames = if (targetMs < 0) frames(-targetMs, sampleRate) else 0L
    }

    /** Nilai berubah selagi memutar: hanya selisih terhadap yang sudah berlaku. */
    fun change(newMs: Int, sampleRate: Int) {
        val diff = newMs - appliedMs
        appliedMs = newMs
        if (diff > 0) pendingSilenceFrames += frames(diff, sampleRate) else if (diff < 0) pendingSkipFrames += frames(-diff, sampleRate)
    }

    /** Mengambil sampel yang harus dibuang dari [available] sampel masukan berikutnya; mengembalikan jumlah yang dibuang. */
    fun takeSkip(available: Long): Long { val s = minOf(pendingSkipFrames, available); pendingSkipFrames -= s; return s }

    /** Mengambil hening yang harus disisipkan sebelum masukan berikutnya. */
    fun takeSilence(): Long { val s = pendingSilenceFrames; pendingSilenceFrames = 0L; return s }
}
