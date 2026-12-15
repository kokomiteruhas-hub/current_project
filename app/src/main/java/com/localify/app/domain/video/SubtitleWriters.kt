package com.localify.app.domain.video

import com.localify.app.domain.model.WordTiming
import kotlin.math.roundToLong

/**
 * Penulis subtitle: ASS dengan tag karaoke \kf per kata (terbaca lagi oleh parser ASS yang sama) dan SRT. Murni. Setiap baris ASS diverifikasi dengan membacanya
 * kembali lewat [SubtitleParserAss]; bila hasilnya berbeda (teks atau jumlah kata) baris itu ditulis tanpa tag karaoke, jadi teks tidak pernah rusak.
 * Teks cue harus sudah bebas { } \ (SubtitleSegmenter.sanitize); baris baru ditulis \N di ASS.
 */
object SubtitleWriters {
    private const val ASS_HEAD = "[Script Info]\nTitle: Localify AI Subtitle\nScriptType: v4.00+\n\n[V4+ Styles]\n" +
        "Format: Name, Fontname, Fontsize, PrimaryColour, SecondaryColour, OutlineColour, BackColour, Bold, Italic, Underline, StrikeOut, ScaleX, ScaleY, Spacing, Angle, BorderStyle, Outline, Shadow, Alignment, MarginL, MarginR, MarginV, Encoding\n" +
        "Style: Default,Arial,20,&H00FFFFFF,&H000000FF,&H00000000,&H00000000,0,0,0,0,100,100,0,0,1,2,0,2,10,10,10,1\n\n" +
        "[Events]\nFormat: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text\n"

    fun ass(cues: List<SubtitleCue>): String {
        val sb = StringBuilder(ASS_HEAD)
        for (c in cues.sortedBy { it.startMs }) sb.append(assLine(c)).append('\n')
        return sb.toString()
    }

    /**
     * SRT standar: nomor urut 1..n, "HH:MM:SS,mmm --> HH:MM:SS,mmm", teks, baris kosong. Urutan menurut waktu mulai; waktu dipertahankan, hanya dijaga tetap sah
     * (tidak negatif, akhir tidak sebelum awal). Baris kosong di dalam teks dibuang (akan memutus blok) dan cue tanpa teks dilewati, jadi nomor tetap berurutan. Kata/karaoke tidak ditulis.
     */
    fun srt(cues: List<SubtitleCue>): String {
        val sb = StringBuilder()
        var n = 0
        for (c in cues.sortedBy { it.startMs }) {
            val text = c.text.replace("\r\n", "\n").replace('\r', '\n').lines().map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n")
            if (text.isEmpty()) continue
            val start = c.startMs.coerceAtLeast(0L)
            val end = maxOf(c.endMs, start)
            sb.append(++n).append('\n').append(srtTime(start)).append(" --> ").append(srtTime(end)).append('\n').append(text).append("\n\n")
        }
        return sb.toString()
    }

    /** Satu baris Dialogue. Dengan kata: tag \kf per kata (spasi ikut kata sebelumnya, jeda sebagai \k kosong); diverifikasi, jika gagal tanpa tag. */
    fun assLine(c: SubtitleCue): String {
        val prefix = "Dialogue: 0,${assTime(c.startMs)},${assTime(c.endMs)},Default,,0,0,0,,"
        val plain = prefix + c.text.replace("\n", "\\N")
        if (c.words.isEmpty() || c.words.joinToString("") { it.text } != c.text) return plain
        val words = spacesToPrevious(c.words)
        val sb = StringBuilder(prefix)
        var cursor = 0L
        var prevEnd = 0L
        for (w in words) {
            val s = maxOf(prevEnd, ((w.startMs - c.startMs) / 10.0).roundToLong())
            val e = maxOf(s, (((w.endMs ?: w.startMs) - c.startMs) / 10.0).roundToLong())
            if (s > cursor) sb.append("{\\k").append(s - cursor).append('}')
            sb.append("{\\kf").append(e - s).append('}').append(w.text.replace("\n", "\\N"))
            cursor = e; prevEnd = e
        }
        val line = sb.toString()
        val back = SubtitleParserAss.parse(ASS_HEAD + line + "\n").singleOrNull() ?: return plain
        return if (back.text == c.text && back.words.size == words.size && back.words.joinToString("") { it.text } == c.text) line else plain
    }

    /** Spasi di awal sebuah kata dipindah ke ujung kata sebelumnya; gabungan teks tidak berubah. */
    internal fun spacesToPrevious(words: List<WordTiming>): List<WordTiming> {
        val out = words.map { it.text }.toMutableList()
        for (i in 1 until out.size) {
            val t = out[i]
            val lead = t.takeWhile { it == ' ' }
            if (lead.isNotEmpty()) { out[i - 1] = out[i - 1] + lead; out[i] = t.substring(lead.length) }
        }
        return words.indices.filter { out[it].isNotEmpty() }.map { words[it].copy(text = out[it]) }
    }

    private fun assTime(ms: Long): String {
        val cs = (ms / 10.0).roundToLong().coerceAtLeast(0)
        return "%d:%02d:%02d.%02d".format(cs / 360_000, cs / 6_000 % 60, cs / 100 % 60, cs % 100)
    }

    private fun srtTime(ms: Long): String {
        val t = ms.coerceAtLeast(0)
        return "%02d:%02d:%02d,%03d".format(t / 3_600_000, t / 60_000 % 60, t / 1000 % 60, t % 1000)
    }
}
