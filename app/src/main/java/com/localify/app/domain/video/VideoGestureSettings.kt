package com.localify.app.domain.video

/** Sensitivitas seek geser mendatar: faktor terhadap bawaan (90 detik per lebar layar). Normal = perilaku lama. */
enum class SeekSensitivity(val stored: Int, val label: String, val factor: Float) {
    SLOW(0, "Lambat", 0.5f), NORMAL(1, "Normal", 1f), FAST(2, "Cepat", 2f);

    fun next(): SeekSensitivity = entries[(ordinal + 1) % entries.size]

    companion object {
        fun fromStored(v: Int?): SeekSensitivity = entries.firstOrNull { it.stored == v } ?: NORMAL
    }
}

/**
 * Gesture video yang bisa dihidupkan atau dimatikan satu per satu. Semua hidup dan sensitivitas Normal = perilaku bawaan sebelum pengaturan ini ada,
 * jadi pengguna lama tidak merasakan perubahan. Disimpan global (layar penuh dan kotak) di app_settings dengan kunci baru.
 */
data class VideoGestureSettings(
    val seek: Boolean = true,
    val brightness: Boolean = true,
    val volume: Boolean = true,
    val doubleTap: Boolean = true,
    val zoom: Boolean = true,
    /** Gestur di atas teks subtitle: geser mendatar = baris sebelumnya/berikutnya, geser tegak = pindah posisi, cubit = ukuran teks. */
    val subtitle: Boolean = true,
    /** Dua jari geser turun di layar penuh lanskap = kembali Potret (tetap layar penuh). */
    val exitTap: Boolean = true,
    val seekSensitivity: SeekSensitivity = SeekSensitivity.NORMAL
) {
    companion object {
        /** Dasar seek: satu lebar layar = 40% panjang video, dibatasi 120 detik sampai 10 menit (sebelum dikalikan sensitivitas). Video pendek tidak lebih lambat dari dulu (90 detik). */
        const val SEEK_FRACTION_OF_DURATION = 0.4f
        const val SEEK_MIN_MS_PER_WIDTH = 120_000f
        const val SEEK_MAX_MS_PER_WIDTH = 600_000f

        fun seekMsPerWidth(durationMs: Long): Float =
            (durationMs.coerceAtLeast(0L) * SEEK_FRACTION_OF_DURATION).coerceIn(SEEK_MIN_MS_PER_WIDTH, SEEK_MAX_MS_PER_WIDTH)

        /** Perubahan posisi (ms) untuk geseran mendatar [dx] pada layar selebar [width] untuk video sepanjang [durationMs]. */
        fun seekDeltaMs(dx: Float, width: Float, sensitivity: SeekSensitivity, durationMs: Long = 0L): Long =
            (dx / width.coerceAtLeast(1f) * seekMsPerWidth(durationMs) * sensitivity.factor).toLong()

        /** "0" = mati; null atau lainnya = hidup (bawaan). */
        fun fromStored(
            seek: String?, brightness: String?, volume: String?, doubleTap: String?, zoom: String?, sensitivity: String?, subtitle: String? = null, exitTap: String? = null
        ) = VideoGestureSettings(
            seek = seek != "0", brightness = brightness != "0", volume = volume != "0", doubleTap = doubleTap != "0", zoom = zoom != "0", subtitle = subtitle != "0", exitTap = exitTap != "0",
            seekSensitivity = SeekSensitivity.fromStored(sensitivity?.toIntOrNull())
        )
    }
}

/** Kecepatan putar: preset dan batas slider halus. */
object PlaybackSpeeds {
    val PRESETS = listOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f, 3f, 4f)
    const val MIN = 0.25f
    const val MAX = 4f
    const val STEP = 0.05f

    /** Membulatkan ke langkah slider dan membatasi ke rentang. */
    fun snap(v: Float): Float = (Math.round(v.coerceIn(MIN, MAX) / STEP) * STEP).coerceIn(MIN, MAX)

    fun label(v: Float): String = ("%.2f".format(java.util.Locale.US, v)).trimEnd('0').trimEnd('.') + "x"
}
