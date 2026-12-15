package com.localify.app.domain.video

import kotlin.math.abs
import kotlin.math.roundToInt

data class InfoRow(val label: String, val value: String)
data class InfoSection(val title: String, val rows: List<InfoRow>)

/** Teks bagian informasi untuk disalin: judul, lalu "label: nilai" per baris. */
fun List<InfoSection>.toPlainText(): String = joinToString("\n\n") { s ->
    s.title + "\n" + s.rows.joinToString("\n") { it.label + ": " + it.value }
}

/**
 * Pemformat informasi video (murni, tanpa Android): bitrate, ukuran, rasio, frame rate, profil/level codec, dan
 * konstanta warna. Konstanta mengikuti `MediaCodecInfo.CodecProfileLevel` dan `MediaFormat.COLOR_*` Android.
 */
object VideoInfoFormat {
    private fun dec(x: Double, digits: Int): String = "%.${digits}f".format(java.util.Locale.US, x).replace('.', ',')

    fun bitrate(bps: Long): String = when {
        bps <= 0 -> "tidak tersedia"
        bps >= 1_000_000 -> dec(bps / 1_000_000.0, 2) + " Mbps"
        else -> (bps / 1000.0).roundToInt().toString() + " kbps"
    }

    /** "14 MB (14.532.115 byte)". */
    fun fileSize(bytes: Long): String {
        if (bytes <= 0) return "tidak diketahui"
        val human = when {
            bytes >= 1_073_741_824L -> dec(bytes / 1_073_741_824.0, 2) + " GB"
            bytes >= 1_048_576L -> dec(bytes / 1_048_576.0, 1) + " MB"
            else -> dec(bytes / 1024.0, 1) + " KB"
        }
        return human + " (" + "%,d".format(java.util.Locale.US, bytes).replace(',', '.') + " byte)"
    }

    fun duration(ms: Long): String {
        if (ms <= 0) return "tidak diketahui"
        val total = ms / 1000
        val h = total / 3600; val m = (total % 3600) / 60; val s = total % 60
        val clock = if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
        return "$clock (${ms} ms)"
    }

    private val KNOWN_RATIOS = listOf(
        16.0 / 9 to "16:9", 9.0 / 16 to "9:16", 4.0 / 3 to "4:3", 3.0 / 4 to "3:4", 21.0 / 9 to "21:9", 9.0 / 21 to "9:21",
        16.0 / 10 to "16:10", 10.0 / 16 to "10:16", 1.0 to "1:1", 5.0 / 4 to "5:4", 4.0 / 5 to "4:5", 2.39 to "2.39:1", 2.35 to "2.35:1"
    )

    /** Rasio tampil: nama rasio umum bila dekat (toleransi 1,5%), selalu disertai nilai desimal; mis. "16:9 (1,78)". */
    fun aspectRatio(width: Float, height: Float): String {
        if (width <= 0f || height <= 0f) return "tidak diketahui"
        val r = (width / height).toDouble()
        val near = KNOWN_RATIOS.minByOrNull { abs(it.first - r) / it.first }?.takeIf { abs(it.first - r) / it.first < 0.015 }
        return (near?.second?.plus(" ") ?: "") + "(" + dec(r, 2) + ")"
    }

    fun frameRate(fps: Float, approximate: Boolean = false): String {
        if (fps <= 0f) return "tidak tersedia"
        val value = if (abs(fps - fps.roundToInt()) < 0.01f) fps.roundToInt().toString() else dec(fps.toDouble(), 2)
        return (if (approximate) "≈ " else "") + value + " fps"
    }

    fun channels(count: Int): String = when (count) {
        0 -> "tidak diketahui"
        1 -> "mono"
        2 -> "stereo"
        6 -> "5.1 (6 kanal)"
        8 -> "7.1 (8 kanal)"
        else -> "$count kanal"
    }

    fun sampleRate(hz: Int): String = if (hz <= 0) "tidak diketahui" else dec(hz / 1000.0, 1).removeSuffix(",0") + " kHz"

    // ---- Profil / level codec ----
    private val AVC_PROFILES = mapOf(
        1 to "Baseline", 2 to "Main", 4 to "Extended", 8 to "High", 16 to "High 10", 32 to "High 4:2:2", 64 to "High 4:4:4",
        65536 to "Constrained Baseline", 524288 to "Constrained High"
    )
    private val AVC_LEVELS = mapOf(
        1 to "1", 2 to "1b", 4 to "1.1", 8 to "1.2", 16 to "1.3", 32 to "2", 64 to "2.1", 128 to "2.2", 256 to "3", 512 to "3.1",
        1024 to "3.2", 2048 to "4", 4096 to "4.1", 8192 to "4.2", 16384 to "5", 32768 to "5.1", 65536 to "5.2", 131072 to "6",
        262144 to "6.1", 524288 to "6.2"
    )
    private val HEVC_PROFILES = mapOf(1 to "Main", 2 to "Main 10", 4 to "Main Still Picture", 4096 to "Main 10 HDR10", 8192 to "Main 10 HDR10+")
    private val HEVC_LEVELS = mapOf(
        1 to "1", 4 to "2", 16 to "2.1", 64 to "3", 256 to "3.1", 1024 to "4", 4096 to "4.1", 16384 to "5", 65536 to "5.1",
        262144 to "5.2", 1048576 to "6", 4194304 to "6.1", 16777216 to "6.2"
    )
    private val VP9_PROFILES = mapOf(1 to "Profile 0", 2 to "Profile 1", 4 to "Profile 2", 8 to "Profile 3")
    private val AV1_PROFILES = mapOf(1 to "Main 8-bit", 2 to "Main 10-bit")

    /** "High, level 4.1" bila dikenal; nilai mentah bila tidak; kosong bila codec tidak memberi profil. */
    fun profileLevel(mime: String, profile: Int, level: Int): String {
        if (profile <= 0 && level <= 0) return ""
        val m = mime.lowercase()
        val (p, l) = when (m) {
            "video/avc" -> AVC_PROFILES[profile] to AVC_LEVELS[level]
            "video/hevc" -> HEVC_PROFILES[profile] to (HEVC_LEVELS[level] ?: HEVC_LEVELS[level shr 1])
            "video/x-vnd.on2.vp9" -> VP9_PROFILES[profile] to null
            "video/av01" -> AV1_PROFILES[profile] to null
            else -> null to null
        }
        val pText = p ?: if (profile > 0) "profil $profile" else null
        val lText = l?.let { "level $it" } ?: if (level > 0) "level (kode $level)" else null
        return listOfNotNull(pText, lText).joinToString(", ")
    }

    fun colorStandard(v: Int): String = when (v) {
        1 -> "BT.709"; 2 -> "BT.601 (PAL)"; 4 -> "BT.601 (NTSC)"; 6 -> "BT.2020"; else -> ""
    }

    fun colorTransfer(v: Int): String = when (v) {
        1 -> "Linear"; 3 -> "SDR (BT.709)"; 6 -> "PQ / HDR10 (ST 2084)"; 7 -> "HLG"; else -> ""
    }

    fun colorRange(v: Int): String = when (v) { 1 -> "Penuh (full)"; 2 -> "Terbatas (limited)"; else -> "" }

    /** HDR bila fungsi transfer PQ atau HLG, atau codec Dolby Vision. */
    fun isHdr(mime: String, transfer: Int): Boolean = transfer == 6 || transfer == 7 || mime.equals("video/dolby-vision", ignoreCase = true)

    fun rotation(deg: Int): String = if (deg == 0) "0° (tegak)" else "$deg°"
}
