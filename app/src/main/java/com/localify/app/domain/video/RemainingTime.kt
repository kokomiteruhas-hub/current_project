package com.localify.app.domain.video

/** Sisa waktu video gaya MX Player ("-12:35", "-1:02:03"). Murni; dites JVM. */
object RemainingTime {
    const val SP_MIN = 10f
    const val SP_MAX = 28f
    const val SP_DEFAULT = 14f

    fun clampSp(v: Float): Float = if (v.isNaN()) SP_DEFAULT else v.coerceIn(SP_MIN, SP_MAX)

    /** null bila durasi tidak diketahui (<= 0, mis. live/belum termuat); sisa tidak pernah negatif; posisi melewati durasi = "-0:00". */
    fun format(positionMs: Long, durationMs: Long): String? {
        if (durationMs <= 0L) return null
        val sec = ((durationMs - positionMs.coerceAtLeast(0L)).coerceAtLeast(0L) + 999L) / 1000L // dibulatkan ke atas: tidak "0:00" sebelum benar-benar habis
        val h = sec / 3600; val m = (sec % 3600) / 60; val s = sec % 60
        return if (h > 0) "-%d:%02d:%02d".format(java.util.Locale.US, h, m, s) else "-%d:%02d".format(java.util.Locale.US, m, s)
    }

    /** Teks gaya MX Player: "30:36 / -1:43:58" (posisi / sisa). null bila durasi tidak diketahui. */
    fun formatBoth(positionMs: Long, durationMs: Long): String? {
        val rest = format(positionMs, durationMs) ?: return null
        val sec = positionMs.coerceIn(0L, durationMs) / 1000L
        val h = sec / 3600; val m = (sec % 3600) / 60; val s = sec % 60
        val elapsed = if (h > 0) "%d:%02d:%02d".format(java.util.Locale.US, h, m, s) else "%d:%02d".format(java.util.Locale.US, m, s)
        return "$elapsed / $rest"
    }
}

/** Sudut tampilan Remaining Time di layar (bawaan kiri atas). */
enum class RemainingPosition(val stored: String, val label: String) {
    TOP_LEFT("tl", "Kiri atas"), TOP_RIGHT("tr", "Kanan atas"), BOTTOM_LEFT("bl", "Kiri bawah"), BOTTOM_RIGHT("br", "Kanan bawah");

    val isRight: Boolean get() = this == TOP_RIGHT || this == BOTTOM_RIGHT
    val isBottom: Boolean get() = this == BOTTOM_LEFT || this == BOTTOM_RIGHT

    companion object { fun fromStored(v: String?): RemainingPosition = entries.firstOrNull { it.stored == v } ?: TOP_LEFT }
}
