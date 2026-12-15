package com.localify.app.domain.reco

/**
 * Keadaan kuota harian notifikasi rekomendasi: hari kalender LOKAL ("yyyy-MM-dd"), jumlah yang sudah dikirim hari itu, waktu kirim terakhir (ms epoch, hanya catatan), dan jenis
 * terakhir (untuk variasi). Disimpan sebagai SATU catatan ([RecommendationQuota.encode]) supaya satu penulisan = satu keadaan utuh.
 */
data class QuotaState(val day: String = "", val count: Int = 0, val lastSentMs: Long = 0L, val lastKind: RecoKind? = null)

/**
 * Aturan kuota notifikasi rekomendasi (murni): maksimal [MAX_PER_DAY] per hari kalender lokal; hitungan mulai dari nol saat tanggal berganti (juga bila tanggal berganti saat aplikasi
 * tidak dibuka, karena tanggal dibandingkan saat worker berjalan). Tidak ada jarak minimum waktu: pencegahan ganda mengandalkan pekerjaan periodik unik WorkManager, notifikasi
 * ber-id tetap (yang baru menggantikan yang lama), dan reservasi kuota.
 *
 * Kuota DICADANGKAN sebelum notifikasi dikirim ([reserve]) dan dikembalikan bila pengiriman gagal ([rollback]): kegagalan tidak dihitung, dan proses yang mati di antara
 * keduanya hanya membuat hitungan berlebih (lebih sedikit notifikasi), tidak pernah melampaui batas.
 */
object RecommendationQuota {
    const val MAX_PER_DAY = RecommendationNotificationSettings.MAX_PER_DAY
    private const val VERSION = "v1"
    private const val SEP = "|"
    private val DAY = Regex("""\d{4}-\d{2}-\d{2}""")

    /** Hitungan untuk [today]: tanggal lain (kemarin atau jam sistem dimundurkan) berarti hitungan hari ini nol. */
    fun countToday(state: QuotaState, today: String): Int = if (state.day == today) state.count.coerceAtLeast(0) else 0

    /** true bila hari ini masih ada jatah. */
    fun allowed(state: QuotaState, today: String, max: Int = MAX_PER_DAY): Boolean = countToday(state, today) < max

    fun reserve(state: QuotaState, today: String, nowMs: Long, kind: RecoKind): QuotaState = QuotaState(today, countToday(state, today) + 1, nowMs, kind)

    /** Mengembalikan keadaan [before] (sebelum [reserve]) bila pengiriman gagal. */
    fun rollback(before: QuotaState): QuotaState = before

    /** "v1|2026-11-25|2|1795614892674|video" (jenis kosong bila belum ada). */
    fun encode(state: QuotaState): String = listOf(VERSION, state.day, state.count.coerceAtLeast(0), state.lastSentMs.coerceAtLeast(0L), state.lastKind?.id.orEmpty()).joinToString(SEP)

    /**
     * Membaca catatan tersimpan. Catatan kosong, rusak, terpotong, atau berversi lain dibaca sebagai keadaan kosong (hitungan nol); karena satu catatan ditulis dengan satu
     * penulisan, keadaan setengah-tertulis tidak terjadi dalam pemakaian normal. Jenis yang tak dikenal dan waktu yang tidak valid diabaikan tanpa membuang hitungan.
     */
    fun parse(stored: String?): QuotaState {
        if (stored.isNullOrBlank()) return QuotaState()
        val p = stored.split(SEP)
        if (p.size != 5 || p[0] != VERSION) return QuotaState()
        val day = p[1].takeIf { DAY.matches(it) } ?: return QuotaState()
        val count = p[2].toIntOrNull()?.takeIf { it >= 0 } ?: return QuotaState()
        return QuotaState(day, count, p[3].toLongOrNull()?.takeIf { it >= 0L } ?: 0L, RecoKind.fromId(p[4]))
    }
}
