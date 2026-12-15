package com.localify.app.domain.video

import kotlin.math.abs

/** Ketepatan seek: [EXACT] mendekode dari keyframe sebelumnya sampai bingkai tepat (lambat di video berkeyframe jarang); [CLOSEST_SYNC] mendarat di keyframe terdekat (cepat). */
enum class SeekPrecision { EXACT, CLOSEST_SYNC }

/** Alasan seek yang diminta lapisan tampilan: [AB_LOOP] = lompat ke titik A saat mengulang A-B (harus tepat). */
enum class SeekReason { NORMAL, AB_LOOP, SCRUB }

/**
 * Memilih ketepatan seek per kasus (murni, dites JVM). Satu pengaturan global untuk semua seek membuat "Seek presisi" menghukum lompatan yang tidak butuh
 * ketepatan: audio ikut tertahan sampai bingkai di tujuan selesai didekode (ExoPlayer baru melanjutkan setelah renderer video siap).
 *
 *  - Lagu (bukan video): semua sampel audio adalah keyframe, jadi mengikuti pengaturan pengguna tanpa beda nyata.
 *  - Titik A pada ulang A-B: selalu EXACT; pengguna menentukan titiknya dengan tepat.
 *  - Jari dilepas dari bilah waktu (SCRUB): mengikuti "Seek presisi". MATI = keyframe terdekat, langsung jalan (perilaku MX Player:
 *    rekaman pengguna 2026-12-09 menunjukkan MX mendarat di keyframe); HIDUP = bingkai tepat (dekode dari keyframe sebelumnya,
 *    0,2-1,4 dtk pada video 1080p dengan keyframe 5 dtk). Pratinjau saat jari diam memakai ketepatan yang sama, jadi gambar
 *    pratinjau = tempat mendarat.
 *  - Video SEDANG MEMUTAR: selalu CLOSEST_SYNC. Tujuannya lompat langsung berjalan; seek tepat harus mendekode dari keyframe sebelumnya (diukur 309-910 ms)
 *    dan audio ikut menunggu.
 *  - Video DIJEDA: seek presisi MATI = CLOSEST_SYNC; HIDUP = EXACT (bingkai tepat berguna saat memeriksa gambar), kecuali lompatan jauh (lebih dari [LOCATE_JUMP_MS]).
 */
object SeekPolicy {
    const val LOCATE_JUMP_MS = 30_000L

    fun choose(userExact: Boolean, reason: SeekReason, isVideo: Boolean, jumpMs: Long, playing: Boolean = false): SeekPrecision = when {
        !isVideo -> if (userExact) SeekPrecision.EXACT else SeekPrecision.CLOSEST_SYNC
        reason == SeekReason.AB_LOOP -> SeekPrecision.EXACT
        // SCRUB = jari dilepas dari bilah waktu (video dijeda selama geser): ketepatan sama dengan pratinjau saat jari diam.
        reason == SeekReason.SCRUB -> if (userExact) SeekPrecision.EXACT else SeekPrecision.CLOSEST_SYNC
        playing -> SeekPrecision.CLOSEST_SYNC // memutar: lompat harus langsung jalan, tanpa dekode pra-gulung
        !userExact -> SeekPrecision.CLOSEST_SYNC
        abs(jumpMs) > LOCATE_JUMP_MS -> SeekPrecision.CLOSEST_SYNC
        else -> SeekPrecision.EXACT
    }
}

/**
 * Lompatan ketuk dua kali. Posisi acuan harus posisi LANGSUNG pemutar (state pemutar hanya berganti tiap 500 ms), dan ketukan beruntun dalam [CHAIN_MS]
 * menumpuk dari tujuan sebelumnya, bukan dari posisi lama yang sama.
 */
object SkipMath {
    const val CHAIN_MS = 700L

    fun isChained(lastTargetMs: Long?, lastAtMs: Long, nowMs: Long): Boolean = lastTargetMs != null && nowMs - lastAtMs in 0..CHAIN_MS

    fun target(liveMs: Long, lastTargetMs: Long?, lastAtMs: Long, nowMs: Long, deltaMs: Long, durationMs: Long): Long {
        val base = if (isChained(lastTargetMs, lastAtMs, nowMs)) lastTargetMs!! else liveMs
        val max = if (durationMs > 0L) durationMs else Long.MAX_VALUE
        return (base + deltaMs).coerceIn(0L, max)
    }
}
