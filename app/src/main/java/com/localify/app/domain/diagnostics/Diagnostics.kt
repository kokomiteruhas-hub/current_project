package com.localify.app.domain.diagnostics

import kotlin.math.abs

/**
 * RAM perangkat (byte): [totalBytes] total, [availBytes] yang masih tersedia, [appBytes] yang dipakai proses Localify. "Aplikasi lain" = terpakai di perangkat dikurangi Localify
 * (tidak pernah negatif); "bebas" = [availBytes]. Bagian bar dihitung terhadap total.
 */
data class RamSnapshot(val totalBytes: Long = 0L, val availBytes: Long = 0L, val appBytes: Long = 0L) {
    val usedBytes: Long get() = (totalBytes - availBytes).coerceIn(0L, totalBytes.coerceAtLeast(0L))
    val otherBytes: Long get() = (usedBytes - appBytes.coerceAtLeast(0L)).coerceAtLeast(0L)
    val freeBytes: Long get() = availBytes.coerceIn(0L, totalBytes.coerceAtLeast(0L))
    fun fraction(bytes: Long): Float = if (totalBytes <= 0L) 0f else (bytes.toFloat() / totalBytes).coerceIn(0f, 1f)
}

/**
 * Perkiraan daya perangkat dari baterai: |arus| x tegangan. Satuan arus berbeda per HP (mikroampere pada kebanyakan, miliampere pada sebagian): nilai mutlak di atas
 * [MICRO_THRESHOLD] dianggap mikroampere. Tanda arus (mengisi atau menguras) berbeda per merek sehingga HANYA nilai mutlaknya dipakai. Nilai tidak didukung
 * (0, Int.MIN_VALUE, Long.MIN_VALUE) atau tegangan tidak valid = null.
 */
object PowerReading {
    const val MAX_WATTS = 6.0
    private const val MICRO_THRESHOLD = 10_000L

    /** Arus mutlak dalam mA (seperti aplikasi Ampere); null bila nilai tidak didukung. */
    fun milliAmps(currentRaw: Long): Double? {
        if (currentRaw == 0L || currentRaw == Long.MIN_VALUE || currentRaw == Int.MIN_VALUE.toLong()) return null
        val a = abs(currentRaw)
        return if (a > MICRO_THRESHOLD) a / 1_000.0 else a.toDouble()
    }

    fun watts(currentRaw: Long, voltageMv: Int): Double? {
        if (voltageMv <= 0) return null
        val ma = milliAmps(currentRaw) ?: return null
        return ma / 1000.0 * voltageMv / 1000.0
    }

    /** Batas bar dalam mA (setara [MAX_WATTS] pada sekitar 4 V). */
    const val MAX_MA = 1500.0

    fun barFractionMa(ma: Double): Float = (ma / MAX_MA).toFloat().coerceIn(0f, 1f)

    /** "200 mA" (bulat). */
    fun formatMa(ma: Double): String = String.format(java.util.Locale("id", "ID"), "%.0f mA", ma)

    /** Bagian bar (0..1) terhadap [MAX_WATTS]. */
    fun barFraction(watts: Double): Float = (watts / MAX_WATTS).toFloat().coerceIn(0f, 1f)

    /** "2,3 W" (satu desimal, koma). */
    fun format(watts: Double): String = String.format(java.util.Locale("id", "ID"), "%.1f W", watts)
}

/** Rata-rata bergulir [size] nilai terakhir (meredam pembacaan arus yang berfluktuasi). */
class MovingAverage(private val size: Int) {
    private val values = ArrayDeque<Double>()
    fun add(v: Double): Double { values.addLast(v); while (values.size > size) values.removeFirst(); return average }
    val average: Double get() = if (values.isEmpty()) 0.0 else values.sum() / values.size
    fun clear() = values.clear()
}
