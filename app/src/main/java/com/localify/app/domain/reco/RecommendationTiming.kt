package com.localify.app.domain.reco

import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.random.Random

/**
 * Waktu notifikasi rekomendasi (murni): jarak ke pemeriksaan berikutnya ACAK antara [MIN_DELAY_MINUTES] dan [MAX_DELAY_MINUTES] (rata-rata sekitar 2 jam, cukup untuk kuota
 * harian di jam aktif), dan TIDAK PERNAH jatuh di jam sunyi [QUIET_START_HOUR]:00 sampai sebelum [QUIET_END_HOUR]:00 waktu lokal; bila jatuh di sana, dimajukan ke
 * [QUIET_END_HOUR]:00 ditambah 0..[WAKE_JITTER_MINUTES] menit acak (tidak semua perangkat berbunyi tepat jam 05.00).
 */
object RecommendationTiming {
    const val MIN_DELAY_MINUTES = 45L
    const val MAX_DELAY_MINUTES = 180L
    const val QUIET_START_HOUR = 0
    const val QUIET_END_HOUR = 5
    const val WAKE_JITTER_MINUTES = 60L

    /** true bila [hour] (0..23, waktu lokal) termasuk jam sunyi. */
    fun isQuietHour(hour: Int): Boolean = hour in QUIET_START_HOUR until QUIET_END_HOUR

    fun isQuiet(nowMs: Long, zone: ZoneId = ZoneId.systemDefault()): Boolean = isQuietHour(ZonedDateTime.ofInstant(Instant.ofEpochMilli(nowMs), zone).hour)

    /** Penundaan (ms, > 0) sampai pemeriksaan berikutnya dihitung dari [nowMs]. */
    fun nextDelayMs(nowMs: Long, zone: ZoneId = ZoneId.systemDefault(), random: Random = Random.Default): Long {
        val delayMin = random.nextLong(MIN_DELAY_MINUTES, MAX_DELAY_MINUTES + 1)
        var target = ZonedDateTime.ofInstant(Instant.ofEpochMilli(nowMs), zone).plusMinutes(delayMin)
        if (isQuietHour(target.hour)) {
            target = target.toLocalDate().atTime(QUIET_END_HOUR, 0).atZone(zone).plusMinutes(random.nextLong(0, WAKE_JITTER_MINUTES + 1))
        }
        return (target.toInstant().toEpochMilli() - nowMs).coerceAtLeast(60_000L)
    }
}
