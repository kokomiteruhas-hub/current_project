package com.localify.app.domain.audio

import kotlin.math.pow

/** Cara memakai tag ReplayGain: mati, per lagu, atau per album. */
enum class ReplayGainMode(val stored: String, val label: String) {
    OFF("off", "Mati"), TRACK("track", "Per lagu"), ALBUM("album", "Per album");

    companion object { fun fromStored(v: String?): ReplayGainMode = entries.firstOrNull { it.stored == v } ?: OFF }
}

/**
 * Smart Volume: menyamakan kenyaringan antar lagu dari tag ReplayGain. Volume pemutar tidak bisa melebihi 100 persen, jadi gain
 * hanya meredam; [headroomDb] adalah ruang yang disisihkan agar lagu yang pelan (gain positif) juga bisa dinaikkan relatif.
 */
data class ReplayGainSettings(val mode: ReplayGainMode = ReplayGainMode.OFF, val headroomDb: Int = 0) {
    companion object {
        val HEADROOM_OPTIONS = listOf(0, 3, 6, 9)
        fun fromStored(mode: String?, headroom: String?) = ReplayGainSettings(
            ReplayGainMode.fromStored(mode), headroom?.toIntOrNull()?.takeIf { it in HEADROOM_OPTIONS } ?: 0
        )
    }
}

object ReplayGain {
    private val DB = Regex("""([+\-−]?\s*\d+(?:[.,]\d+)?)""")

    /** "-6.50 dB", "+3.2dB", "−4,1 dB" -> dB; null bila tidak terbaca. */
    fun parseDb(text: String?): Float? {
        val m = DB.find(text ?: return null) ?: return null
        return m.groupValues[1].replace("−", "-").replace(" ", "").replace(',', '.').toFloatOrNull()
    }

    /**
     * Faktor volume 0..1. Gain yang tidak ada dianggap 0 dB; mode album memakai gain lagu bila gain album tidak ada.
     * dB akhir = min(gain - headroom, 0).
     */
    fun factor(settings: ReplayGainSettings, trackDb: Float?, albumDb: Float?): Float {
        if (settings.mode == ReplayGainMode.OFF) return 1f
        val gain = when (settings.mode) {
            ReplayGainMode.ALBUM -> albumDb ?: trackDb
            else -> trackDb
        } ?: 0f
        val db = minOf(gain - settings.headroomDb, 0f)
        return 10.0.pow(db / 20.0).toFloat().coerceIn(0.03f, 1f)
    }
}
