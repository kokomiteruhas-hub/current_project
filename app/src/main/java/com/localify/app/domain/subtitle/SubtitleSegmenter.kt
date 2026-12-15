package com.localify.app.domain.subtitle

import com.localify.app.domain.ai.LyricsPostProcessor
import com.localify.app.domain.ai.RawSegment
import com.localify.app.domain.ai.RawToken
import com.localify.app.domain.model.WordTiming
import com.localify.app.domain.video.SubtitleCue

/** Satu potongan audio: [ownStartMs, ownEndMs) milik potongan ini; audio diambil sampai [audioEndMs] (ekor tumpang tindih agar kalimat di batas tidak terpotong). */
data class AudioChunk(val index: Int, val ownStartMs: Long, val ownEndMs: Long, val audioEndMs: Long)

/**
 * Segmentasi audio video dan penyusunan cue subtitle dari hasil Whisper. Murni (tanpa Android) agar dites di JVM. Membersihkan teks dan menyaring halusinasi lewat
 * [LyricsPostProcessor] (dipakai ulang, tidak diubah); waktu per kata lewat LyricsWords di dalamnya.
 */
object SubtitleSegmenter {
    /** Satu potongan = satu jendela Whisper 30 dtk (25 dtk milik sendiri + 5 dtk ekor): tiap potongan adalah panggilan Whisper baru. Satu panggilan panjang terbukti bisa terjebak loop halusinasi sampai akhir panggilan (lihat HANDOVER). */
    const val OVERLAP_MS = 5_000L
    const val MIN_CHUNK_MS = 10_000L
    const val MIN_CUE_MS = 800L
    const val MAX_CUE_MS = 7_000L
    const val MAX_CUE_CHARS = 80
    private val NON_SPEECH = Regex("^[\\[(\\uFF08\\u3010].*[\\])\\uFF09\\u3011][.!]?$")

    /** Membagi [totalMs] menjadi potongan berukuran [chunkMs] (minimal [MIN_CHUNK_MS]); potongan terakhir lebih pendek. Kosong bila [totalMs] <= 0. */
    fun plan(totalMs: Long, chunkMs: Long): List<AudioChunk> {
        if (totalMs <= 0) return emptyList()
        val size = chunkMs.coerceAtLeast(MIN_CHUNK_MS)
        val out = ArrayList<AudioChunk>()
        var start = 0L
        var i = 0
        while (start < totalMs) {
            val end = minOf(totalMs, start + size)
            out += AudioChunk(i++, start, end, minOf(totalMs, end + OVERLAP_MS))
            start = end
        }
        return out
    }

    /**
     * Keluaran Whisper yang macet dalam loop (halusinasi berulang): tiga segmen berurutan bernormalisasi sama, atau (minimal 4 segmen) satu teks mendominasi >= 60%.
     * Dipakai untuk mengulang potongan itu per irisan pendek (panggilan baru) sebelum hasilnya disaring.
     */
    fun isDegenerate(segments: List<RawSegment>): Boolean {
        val keys = segments.map { s -> s.text.filter { it.isLetterOrDigit() }.lowercase() }.filter { it.isNotEmpty() }
        if (keys.size < 3) return false
        var run = 1
        for (i in 1 until keys.size) { run = if (keys[i] == keys[i - 1]) run + 1 else 1; if (run >= 3) return true }
        return keys.size >= 4 && keys.groupingBy { it }.eachCount().maxOf { it.value } * 10 >= keys.size * 6
    }

    /** Waktu relatif potongan -> absolut video. */
    fun shift(segments: List<RawSegment>, offsetMs: Long): List<RawSegment> = segments.map { s ->
        RawSegment(s.startMs + offsetMs, s.endMs + offsetMs, s.text, s.tokens.map { RawToken(it.startMs + offsetMs, it.endMs + offsetMs, it.bytes) })
    }

    /** Menghapus karakter yang merusak format ASS ({ } \) dan kontrol; spasi dirapatkan. Dipakai sebelum cue dibuat agar penulis tidak perlu mengubah teks. */
    fun sanitize(text: String): String = text.replace('{', '(').replace('}', ')').replace("\\", "")
        .filter { it == '\n' || !it.isISOControl() }.replace(Regex("[ \\t]+"), " ").trim()

    /** Cue dari segmen Whisper (waktu sudah absolut). Teks kosong/halusinasi dibuang; cue panjang dipecah di batas kata bila waktu kata ada. */
    fun toCues(segments: List<RawSegment>): List<SubtitleCue> {
        val out = ArrayList<SubtitleCue>()
        for (seg in segments.sortedBy { it.startMs }) {
            val line = LyricsPostProcessor.toDocument(listOf(seg)).lines.firstOrNull() ?: continue
            val text = sanitize(line.text)
            if (text.isEmpty() || NON_SPEECH.matches(text)) continue // penanda bukan ucapan ([Music], [끝], (tepuk tangan)) tidak jadi subtitle
            val start = seg.startMs.coerceAtLeast(0L)
            val end = maxOf(seg.endMs, start + MIN_CUE_MS)
            val words = absoluteWords(line.words, start, end, text)
            out += split(SubtitleCue(start, end, text, words))
        }
        return out
    }

    /**
     * Menggabungkan cue satu potongan ke hasil sejauh ini: hanya cue yang MULAI di [ownStartMs, ownEndMs) dan tidak tumpang tindih dengan cue terakhir yang sudah diterima;
     * pengulangan teks identik berturut-turut dibatasi seperti pada lirik.
     */
    fun merge(accepted: List<SubtitleCue>, chunkCues: List<SubtitleCue>, ownStartMs: Long, ownEndMs: Long): List<SubtitleCue> {
        val out = ArrayList(accepted)
        for (c in chunkCues.sortedBy { it.startMs }) {
            if (c.startMs < ownStartMs || c.startMs >= ownEndMs) continue
            val last = out.lastOrNull()
            if (last != null && c.startMs < last.endMs) continue
            if (last != null && repeats(out, c.text) >= LyricsPostProcessor.MAX_CONSECUTIVE_REPEATS) continue
            out += c
        }
        return out
    }

    private fun repeats(list: List<SubtitleCue>, text: String): Int {
        var n = 0
        for (i in list.indices.reversed()) { if (list[i].text.equals(text, ignoreCase = true)) n++ else break }
        return n
    }

    /** Kata absolut dengan akhir terisi; kosong bila gabungannya tidak sama dengan [text] (invarian cue). */
    private fun absoluteWords(words: List<WordTiming>?, start: Long, end: Long, text: String): List<WordTiming> {
        if (words.isNullOrEmpty()) return emptyList()
        val clean = words.map { it.copy(text = sanitize(it.text.replace('\n', ' ')).let { t -> t }) }
        // sanitize() memangkas spasi ujung: pulihkan spasi pembatas antarkata dari teks asli kata.
        val spaced = words.mapIndexed { i, w ->
            val core = clean[i].text
            val lead = if (i > 0 && w.text.firstOrNull()?.isWhitespace() == true) " " else ""
            w.copy(text = lead + core)
        }.filter { it.text.isNotEmpty() }
        if (spaced.isEmpty() || spaced.joinToString("") { it.text } != text) return emptyList()
        return spaced.mapIndexed { i, w ->
            val s = w.startMs.coerceIn(start, end)
            val e = (spaced.getOrNull(i + 1)?.startMs ?: end).coerceIn(s, end)
            WordTiming(s, e, w.text)
        }
    }

    private fun split(cue: SubtitleCue): List<SubtitleCue> {
        if ((cue.text.length <= MAX_CUE_CHARS && cue.endMs - cue.startMs <= MAX_CUE_MS) || cue.words.size < 2) {
            return listOf(if (cue.endMs - cue.startMs > 10_000L && cue.words.isEmpty()) cue.copy(endMs = cue.startMs + 10_000L) else cue)
        }
        val groups = ArrayList<MutableList<WordTiming>>()
        var cur = ArrayList<WordTiming>()
        for (w in cue.words) {
            val chars = cur.sumOf { it.text.length } + w.text.length
            val ms = w.endMs!! - (cur.firstOrNull()?.startMs ?: w.startMs)
            if (cur.isNotEmpty() && (chars > MAX_CUE_CHARS || ms > MAX_CUE_MS)) { groups += cur; cur = ArrayList() }
            cur += w
        }
        if (cur.isNotEmpty()) groups += cur
        return groups.mapIndexed { gi, g ->
            val words = g.toMutableList()
            if (words.isNotEmpty()) words[0] = words[0].copy(text = words[0].text.trimStart())
            val text = words.joinToString("") { it.text }
            val next = groups.getOrNull(gi + 1)?.first()?.startMs
            val end = maxOf(g.last().endMs!!, g.first().startMs + MIN_CUE_MS).let { if (next != null) minOf(it, maxOf(next, g.first().startMs + 1)) else it }
            SubtitleCue(g.first().startMs, maxOf(end, g.first().startMs + 1), text, words)
        }.filter { it.text.isNotEmpty() }
    }
}
