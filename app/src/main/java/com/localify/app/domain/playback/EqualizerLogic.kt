package com.localify.app.domain.playback

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Anggaran headroom Equalizer. Equalizer sistem (NXP LVM) berada SETELAH AudioTrack dan tidak punya preamp, sehingga kenaikan band bisa
 * membuat puncak melewati skala penuh. Localify memasang preamp digital negatif di jalur ExoPlayer (sebelum AudioTrack). Besarnya dihitung dari
 * respons GABUNGAN seluruh band (band bertetangga saling tumpang tindih), bukan dari gain satu band saja.
 *
 * Keterbatasan: bentuk filter band driver tidak dapat dibaca; dipakai pendekatan bel (peaking) RBJ dengan Q = [Q]. Preamp ini tidak dapat
 * menjamin bebas clipping pada tahap efek sistem sesudah AudioTrack (Bass Boost/Virtualizer/Penguat volume sistem, DTS vendor).
 */
object EqHeadroom {
    const val Q = 1.0
    const val REF_RATE = 48_000.0
    /** Pada mode "Pertahankan keras suara", preamp memberi kelonggaran sekian dB dibanding mode aman. */
    const val KEEP_LOUDNESS_RELIEF_DB = 3.0
    const val MAX_REDUCTION_DB = 12.0

    /** Respons gabungan (dB) pada [freqHz] dari bel peaking tiap band (kaskade = jumlah dB). */
    fun compositeDb(centersHz: List<Int>, levelsMb: IntArray, freqHz: Double, rate: Double = REF_RATE, q: Double = Q): Double {
        var sum = 0.0
        for (i in centersHz.indices) {
            val gainDb = levelsMb.getOrElse(i) { 0 } / 100.0
            if (gainDb == 0.0) continue
            sum += peakingMagDb(centersHz[i].toDouble(), gainDb, q, freqHz, rate)
        }
        return sum
    }

    /** Kenaikan puncak (dB, >= 0) respons gabungan di seluruh 20 Hz sampai 20 kHz. */
    fun peakBoostDb(centersHz: List<Int>, levelsMb: IntArray): Double {
        if (levelsMb.all { it <= 0 }) return 0.0
        var peak = 0.0
        var f = 20.0
        val step = 2.0.pow(1.0 / 6.0)
        while (f <= 20_000.0) { peak = max(peak, compositeDb(centersHz, levelsMb, f)); f *= step }
        // titik tengah band juga diperiksa agar puncak sempit tidak terlewat
        for (c in centersHz) peak = max(peak, compositeDb(centersHz, levelsMb, c.toDouble()))
        return peak
    }

    /** Preamp (dB, <= 0) untuk kenaikan puncak [peakDb]. [keepLoudness] mengurangi redaman sebesar [KEEP_LOUDNESS_RELIEF_DB] tetapi tidak sampai nol. */
    fun preampDb(peakDb: Double, keepLoudness: Boolean): Double {
        if (peakDb <= 0.0) return 0.0
        val need = if (keepLoudness) max(0.0, peakDb - KEEP_LOUDNESS_RELIEF_DB) else peakDb
        return -need.coerceAtMost(MAX_REDUCTION_DB)
    }

    fun preampFor(centersHz: List<Int>, levelsMb: IntArray, keepLoudness: Boolean): Double = preampDb(peakBoostDb(centersHz, levelsMb), keepLoudness)

    /** Magnitudo bel peaking RBJ (dB) bergain [gainDb] di [f0] pada frekuensi [f]. */
    private fun peakingMagDb(f0: Double, gainDb: Double, q: Double, f: Double, rate: Double): Double {
        val a = 10.0.pow(gainDb / 40.0)
        val w0 = 2 * PI * f0 / rate
        val alpha = sin(w0) / (2 * q)
        val cw = cos(w0)
        val b0 = 1 + alpha * a; val b1 = -2 * cw; val b2 = 1 - alpha * a
        val a0 = 1 + alpha / a; val a1 = -2 * cw; val a2 = 1 - alpha / a
        val w = 2 * PI * f / rate
        val c1 = cos(w); val s1 = -sin(w); val c2 = cos(2 * w); val s2 = -sin(2 * w)
        val nr = b0 + b1 * c1 + b2 * c2; val ni = b1 * s1 + b2 * s2
        val dr = a0 + a1 * c1 + a2 * c2; val di = a1 * s1 + a2 * s2
        return 10 * log10((nr * nr + ni * ni) / (dr * dr + di * di))
    }
}

/** Efek yang berlaku sesudah saklar induk "Efek suara": pilihan pengguna tetap tersimpan; saklar induk hanya menahan sementara. */
object EffectGating {
    fun effective(userOn: Boolean, master: Boolean): Boolean = userOn && master
}

/** Penyimpanan Equalizer: penguraian dan format nilai tersimpan (murni). */
object EqPrefs {
    /** "-300,0,150" -> larik; null bila kosong, rusak, atau jumlahnya tidak sama dengan [bandCount]. */
    fun parseLevels(stored: String?, bandCount: Int): IntArray? {
        val v = stored?.split(',')?.map { it.trim().toIntOrNull() ?: return null } ?: return null
        return if (v.size == bandCount) v.toIntArray() else null
    }
    fun formatLevels(levels: IntArray): String = levels.joinToString(",")
    /** Indeks preset tersimpan; -1 = kustom atau tidak ada. Dibatasi ke [0, presetCount). */
    fun parsePreset(stored: String?, presetCount: Int): Int = (stored?.toIntOrNull() ?: -1).let { if (it in 0 until presetCount) it else -1 }
    /** Semua band 0 dB (datar). */
    fun flat(bandCount: Int): IntArray = IntArray(bandCount)
    /** Daftar indeks band yang nilainya berubah; hanya band itu yang perlu ditulis ke driver. */
    fun changedBands(old: IntArray, new: IntArray): List<Int> = new.indices.filter { old.getOrNull(it) != new[it] }
    /** Pengaturan master: bawaan hidup; nilai selain "0" dianggap hidup. */
    fun parseMaster(stored: String?): Boolean = stored != "0"
    fun parseKeepLoudness(stored: String?): Boolean = stored == "1"
}

/**
 * Penjaga lifecycle pemasangan efek pada session audio: mencegah pembuatan efek ganda pada session yang sama dan membatalkan pembuatan yang sudah
 * usang (session berganti atau dilepas selagi pembacaan pengaturan berjalan). Hanya dipakai dari satu thread (main).
 */
class AttachGate {
    class Ticket internal constructor(internal val generation: Int, val session: Int)

    private var session = UNSET
    private var generation = 0
    private var creating = false
    private var ready = false

    /** Tiket untuk membuat efek, atau null bila tidak perlu (session tidak valid, atau sudah dibuat/sedang dibuat untuk session yang sama). */
    fun begin(newSession: Int): Ticket? {
        if (newSession == UNSET || newSession == 0) return null
        if (newSession == session && (ready || creating)) return null
        generation++
        session = newSession; creating = true; ready = false
        return Ticket(generation, newSession)
    }

    fun isCurrent(t: Ticket) = t.generation == generation && t.session == session
    fun finish(t: Ticket): Boolean { if (!isCurrent(t)) return false; creating = false; ready = true; return true }
    fun fail(t: Ticket) { if (isCurrent(t)) { creating = false; ready = false } }
    fun release() { generation++; session = UNSET; creating = false; ready = false }

    val currentSession: Int get() = session
    val isReady: Boolean get() = ready

    private companion object { const val UNSET = -1 }
}
