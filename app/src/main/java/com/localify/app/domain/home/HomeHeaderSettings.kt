package com.localify.app.domain.home

/** Kekuatan gerak gambar header (zoom dan goyang). Skala dasar dipilih cukup besar agar sudut gambar tidak kosong saat miring. */
enum class HeaderMotion(
    val stored: String, val label: String,
    val baseScale: Float, val zoomRange: Float, val rotationDeg: Float, val zoomMs: Int, val swayMs: Int
) {
    OFF("off", "Mati", 1f, 0f, 0f, 1000, 1000),
    SOFT("soft", "Halus", 1.04f, 0.04f, 1.2f, 6_000, 9_000),
    CLEAR("clear", "Jelas", 1.06f, 0.06f, 1.8f, 3_500, 5_000);

    companion object {
        fun fromStored(v: String?): HeaderMotion = entries.firstOrNull { it.stored == v } ?: CLEAR
    }
}

/** Pengaturan header rekomendasi Home. Disimpan di app_settings (tanpa migrasi); bawaan = perilaku sebelumnya. */
data class HomeHeaderSettings(
    val enabled: Boolean = true,
    val autoSlide: Boolean = true,
    val intervalSec: Int = 4,
    val motion: HeaderMotion = HeaderMotion.CLEAR,
    /** Tiap item boleh direkomendasikan sebanyak angka tetap di antara [showMin] dan [showMax], lalu istirahat [restDays] hari. */
    val showMin: Int = 3,
    val showMax: Int = 5,
    val restDays: Int = 3,
    /** Jumlah slot rekomendasi di header (5..10). */
    val slotCount: Int = 5,
    /** Minimal video dan lagu di antara slot (bila tersedia cukup). */
    val minVideos: Int = 3,
    val minSongs: Int = 1,
    /** Segarkan pilihan setelah aplikasi di latar sedikitnya sekian menit; 0 = hanya saat aplikasi dibuka ulang dari nol. */
    val refreshAfterMin: Int = 30
) {
    val restMs: Long get() = restDays * 24L * 60 * 60 * 1000
    val refreshAfterMs: Long get() = refreshAfterMin * 60_000L

    /** Menjaga jumlah minimal video + lagu tidak melebihi jumlah slot (dipakai UI setelah satu nilai diubah). */
    fun normalized(): HomeHeaderSettings {
        val v = minVideos.coerceAtMost(slotCount)
        return copy(minVideos = v, minSongs = minSongs.coerceAtMost(slotCount - v))
    }

    companion object {
        val INTERVALS = listOf(3, 4, 5)
        val SHOW_MIN_OPTIONS = listOf(1, 2, 3, 4, 5)
        val SHOW_MAX_OPTIONS = listOf(2, 3, 4, 5, 6, 8, 10)
        /** Pilihan cepat; nilai lain boleh diketik (rentang [REST_DAY_RANGE]). */
        val REST_DAY_OPTIONS = listOf(1, 3, 7, 14, 30)
        val REST_DAY_RANGE = 1..365
        val SLOT_OPTIONS = listOf(5, 6, 7, 8, 9, 10)
        val MIN_VIDEO_OPTIONS = listOf(1, 2, 3, 4, 5, 6)
        val MIN_SONG_OPTIONS = listOf(0, 1, 2, 3)
        /** Pilihan cepat (menit; 0 = hanya saat dibuka ulang); nilai lain boleh diketik (rentang [REFRESH_RANGE]). */
        val REFRESH_OPTIONS = listOf(5, 30, 120, 0)
        val REFRESH_RANGE = 0..1440

        fun fromStored(
            enabled: String?, auto: String?, interval: String?, motion: String?,
            showMin: String? = null, showMax: String? = null, restDays: String? = null,
            slotCount: String? = null, minVideos: String? = null, minSongs: String? = null, refreshAfterMin: String? = null
        ): HomeHeaderSettings {
            val min = showMin?.toIntOrNull()?.coerceIn(1, 10) ?: 3
            val max = (showMax?.toIntOrNull()?.coerceIn(1, 10) ?: 5).coerceAtLeast(min)
            val slots = slotCount?.toIntOrNull()?.takeIf { it in SLOT_OPTIONS } ?: 5
            val videos = (minVideos?.toIntOrNull()?.takeIf { it in MIN_VIDEO_OPTIONS } ?: 3).coerceAtMost(slots)
            val songs = (minSongs?.toIntOrNull()?.takeIf { it in MIN_SONG_OPTIONS } ?: 1).coerceAtMost(slots - videos)
            return HomeHeaderSettings(
                enabled = enabled != "0",
                autoSlide = auto != "0",
                intervalSec = interval?.toIntOrNull()?.takeIf { it in INTERVALS } ?: 4,
                motion = HeaderMotion.fromStored(motion),
                showMin = min, showMax = max,
                restDays = restDays?.toIntOrNull()?.takeIf { it in REST_DAY_RANGE } ?: 3,
                slotCount = slots, minVideos = videos, minSongs = songs,
                refreshAfterMin = refreshAfterMin?.toIntOrNull()?.takeIf { it in REFRESH_RANGE } ?: 30
            )
        }
    }
}
