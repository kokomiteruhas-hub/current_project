package com.localify.app.domain.video

/** [playable] false = tidak bisa diputar; [reason] menjelaskan (juga untuk peringatan, mis. audio tidak didukung). */
data class PlayabilityResult(val playable: Boolean, val reason: String?)

/**
 * Menilai apakah sebuah video dapat diputar dari daftar codec trek dan ketersediaan dekoder perangkat
 * (SCANNER_DESIGN: "periksa codec sebenarnya", bukan hanya ekstensi). Murni; pemeriksaan Android ada di data layer.
 * Hasilnya perkiraan: dekoder yang tersedia bisa tetap gagal pada profil/level tertentu.
 */
object VideoPlayability {
    fun codecName(mime: String): String = when (mime.lowercase()) {
        "video/avc" -> "H.264"
        "video/hevc" -> "H.265 (HEVC)"
        "video/x-vnd.on2.vp8" -> "VP8"
        "video/x-vnd.on2.vp9" -> "VP9"
        "video/av01" -> "AV1"
        "video/mp4v-es" -> "MPEG-4"
        "video/3gpp" -> "H.263"
        "video/dolby-vision" -> "Dolby Vision"
        "audio/mp4a-latm" -> "AAC"
        "audio/mpeg" -> "MP3"
        "audio/opus" -> "Opus"
        "audio/vorbis" -> "Vorbis"
        "audio/flac" -> "FLAC"
        "audio/ac3" -> "AC3"
        "audio/eac3" -> "E-AC3"
        "audio/vnd.dts", "audio/vnd.dts.hd" -> "DTS"
        "audio/true-hd" -> "TrueHD"
        else -> mime.substringAfter('/').ifBlank { mime }
    }

    fun evaluate(
        videoMimes: List<String>,
        audioMimes: List<String>,
        hasVideoDecoder: (String) -> Boolean,
        hasAudioDecoder: (String) -> Boolean
    ): PlayabilityResult {
        if (videoMimes.isEmpty()) return PlayabilityResult(false, "Tidak ada trek video di berkas ini.")
        if (videoMimes.none(hasVideoDecoder)) {
            val names = videoMimes.distinct().joinToString(", ") { codecName(it) }
            return PlayabilityResult(false, "Codec video $names tidak didukung perangkat ini.")
        }
        if (audioMimes.isNotEmpty() && audioMimes.none(hasAudioDecoder)) {
            val names = audioMimes.distinct().joinToString(", ") { codecName(it) }
            return PlayabilityResult(true, "Codec audio $names tidak didukung: video diputar tanpa suara.")
        }
        return PlayabilityResult(true, null)
    }
}
