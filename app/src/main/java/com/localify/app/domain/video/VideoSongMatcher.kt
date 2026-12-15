package com.localify.app.domain.video

import com.localify.app.domain.lyrics.LrcParser
import com.localify.app.domain.model.LyricsDocument

/** Lagu calon pasangan video. [key] = kunci kanonik lagu (atau id bila belum ada). */
data class SongCandidate(val key: String, val title: String, val artist: String?, val durationMs: Long)

/**
 * Mengusulkan lagu untuk sebuah video (opsi C: usulan otomatis lalu dikonfirmasi pengguna). Murni, tanpa Android.
 * Judul dinormalkan (huruf kecil, tanpa ekstensi, tanda kurung, kata pengisi "official video" dll.). Cocok bila judul lagu sama
 * dengan judul video, atau judul video memuat "artis - judul"; durasi, bila keduanya diketahui, harus berselisih paling banyak
 * [DURATION_TOLERANCE_MS].
 */
object VideoSongMatcher {
    const val DURATION_TOLERANCE_MS = 5_000L

    private val BRACKETS = Regex("""[\(\[\{][^)\]}]*[)\]}]""")
    private val FILLER = Regex("""\b(official|music|video|mv|pv|lyrics?|lyric|audio|hd|hq|4k|1080p|720p|full|ver|version|tv size|tv ver)\b""")
    private val NON_WORD = Regex("""[^\p{L}\p{N}]+""")
    /** Alamat situs pengunduh di judul, mis. "y2mate.com - ", "www.site.net". */
    private val SITE = Regex("""\b(?:www\.)?[a-z0-9-]+\.(?:com|net|org|co|id|io|me|tv|cc|to|app)\b""")
    private val EXT = Regex("""\.[A-Za-z0-9]{2,4}$""")

    fun normalize(s: String): String =
        s.replace(EXT, "").lowercase().replace(SITE, " ").replace(BRACKETS, " ").replace(FILLER, " ").replace(NON_WORD, " ").trim().replace(Regex("""\s+"""), " ")

    /** Skor 0..100, 0 = tidak cocok. */
    fun score(videoTitle: String, videoDurationMs: Long, song: SongCandidate): Int {
        val v = normalize(videoTitle)
        val t = normalize(song.title)
        if (v.isEmpty() || t.isEmpty()) return 0
        val a = song.artist?.let(::normalize).orEmpty()
        var s = when {
            v == t -> 80
            a.isNotEmpty() && (v == "$a $t" || v == "$t $a") -> 90
            t.length >= 4 && (v.endsWith(" $t") || v.startsWith("$t ") || v.contains(" $t ")) && a.isNotEmpty() && v.contains(a) -> 85
            // Judul saling memuat tidak cukup sendirian; hanya diterima bila durasi keduanya diketahui dan cocok (dicek di bawah).
            t.length >= 4 && videoDurationMs > 0 && song.durationMs > 0 && (v.contains(t) || t.contains(v)) -> 70
            else -> return 0
        }
        if (videoDurationMs > 0 && song.durationMs > 0) {
            val diff = kotlin.math.abs(videoDurationMs - song.durationMs)
            if (diff > DURATION_TOLERANCE_MS) return 0
            s += if (diff <= 1_500) 10 else 5
        }
        return s.coerceAtMost(100)
    }

    /** Usulan terbaik, mengabaikan [excludedKeys] (yang pernah ditolak). Skor sama: lagu pertama dalam daftar. */
    fun suggest(videoTitle: String, videoDurationMs: Long, songs: List<SongCandidate>, excludedKeys: Set<String> = emptySet()): SongCandidate? =
        songs.asSequence().filter { it.key !in excludedKeys }
            .map { it to score(videoTitle, videoDurationMs, it) }
            .filter { it.second > 0 }
            .maxByOrNull { it.second }?.first
}

/** Mengubah lirik tersinkron menjadi baris subtitle: tiap baris tampil sampai baris berikutnya (maks. [MAX_LINE_MS]). */
object LyricsCues {
    const val MAX_LINE_MS = 8_000L

    fun fromDocument(doc: LyricsDocument?): List<SubtitleCue> {
        if (doc == null || !doc.isSynced) return emptyList()
        val lines = doc.lines.sortedBy { it.timeMs }
        val out = ArrayList<SubtitleCue>()
        for ((i, l) in lines.withIndex()) {
            if (l.text.isBlank()) continue
            val next = lines.getOrNull(i + 1)?.timeMs
            val end = if (next != null) minOf(next, l.timeMs + MAX_LINE_MS) else l.timeMs + MAX_LINE_MS
            if (end > l.timeMs) out += SubtitleCue(l.timeMs, end, l.text.trim())
        }
        return out
    }

    fun fromLrc(text: String): List<SubtitleCue> = fromDocument(LrcParser.parse(text))
}
