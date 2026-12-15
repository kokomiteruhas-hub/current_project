package com.localify.app.domain.lyrics

import com.localify.app.domain.model.LyricLine
import com.localify.app.domain.model.LyricsDocument
import com.localify.app.domain.model.WordTiming

/**
 * Parser LRC lokal. Mendukung `[mm:ss.xx]`, `[mm:ss.xxx]`, `[mm:ss]`, banyak timestamp per baris,
 * tag `[offset:+/-ms]`, tag header (`[ti:]`, `[ar:]`, ... disimpan di header), dan waktu per kata `<mm:ss.xx>`.
 * Tanpa timestamp sama sekali -> dokumen tidak tersinkron (teks biasa).
 */
object LrcParser {
    private val TIMESTAMP_PREFIX = Regex("""^\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")
    private val OFFSET = Regex("""^\[offset:\s*([+-]?\d+)\s*]""", RegexOption.IGNORE_CASE)
    private val METADATA = Regex("""^\[[A-Za-z]+:.*]$""")
    private val HEADER_TAG = Regex("""\[([A-Za-z]+):([^\]]*)]""")
    private val WORD_TAG = Regex("""<(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?>""")

    fun parse(raw: String): LyricsDocument {
        var offset = 0L
        val header = LinkedHashMap<String, String>()
        val timed = ArrayList<LyricLine>()
        val plain = ArrayList<String>()
        for (rawLine in raw.removePrefix("\uFEFF").lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            val offsetMatch = OFFSET.find(line)
            if (offsetMatch != null) {
                offset = offsetMatch.groupValues[1].toLongOrNull() ?: 0L
                continue
            }
            val times = ArrayList<Long>()
            var rest = line
            while (true) {
                val m = TIMESTAMP_PREFIX.find(rest) ?: break
                times += toMillis(m.groupValues[1], m.groupValues[2], m.groupValues[3])
                rest = rest.substring(m.value.length)
            }
            if (times.isEmpty()) {
                if (METADATA.matches(line)) {
                    HEADER_TAG.findAll(line).forEach { header[it.groupValues[1]] = it.groupValues[2].trim() }
                    continue
                }
                plain += WORD_TAG.replace(line, "").trim()
            } else {
                val content = WORD_TAG.replace(rest, "").trim()
                val words = parseWords(rest.trimStart(), offset)
                // Offset positif = lirik muncul lebih awal (konvensi LRC).
                times.forEach { timed += LyricLine((it - offset).coerceAtLeast(0L), content, words) }
            }
        }
        return if (timed.isNotEmpty()) {
            LyricsDocument(timed.sortedBy { it.timeMs }, isSynced = true, header = header, offsetMs = offset)
        } else {
            LyricsDocument(plain.map { LyricLine(0L, it) }, isSynced = false, header = header)
        }
    }

    /** Kata hanya dibaca bila isi baris diawali tag kata. Tag penutup tanpa teks = akhir kata terakhir. */
    private fun parseWords(content: String, offset: Long): List<WordTiming>? {
        val tags = WORD_TAG.findAll(content).toList()
        if (tags.isEmpty() || tags.first().range.first != 0) return null
        val words = ArrayList<WordTiming>()
        tags.forEachIndexed { i, m ->
            val start = (toMillis(m.groupValues[1], m.groupValues[2], m.groupValues[3]) - offset).coerceAtLeast(0L)
            val end = if (i + 1 < tags.size) tags[i + 1].range.first else content.length
            var seg = content.substring(m.range.last + 1, end)
            if (i == tags.size - 1) {
                seg = seg.trimEnd()
                if (seg.isEmpty()) {
                    if (words.isNotEmpty()) words[words.lastIndex] = words.last().copy(endMs = start)
                    return@forEachIndexed
                }
            }
            if (seg.isNotEmpty()) words += WordTiming(start, null, seg)
        }
        return words.takeIf { it.isNotEmpty() }
    }

    private fun toMillis(minutes: String, seconds: String, fraction: String): Long {
        val fractionMs = if (fraction.isEmpty()) 0L else fraction.padEnd(3, '0').take(3).toLong()
        return minutes.toLong() * 60_000L + seconds.toLong() * 1_000L + fractionMs
    }
}

/** Indeks baris aktif: baris terakhir dengan waktu <= [positionMs]; -1 bila belum ada. */
fun currentLineIndex(lines: List<LyricLine>, positionMs: Long): Int {
    var low = 0
    var high = lines.size - 1
    var result = -1
    while (low <= high) {
        val mid = (low + high) ushr 1
        if (lines[mid].timeMs <= positionMs) {
            result = mid
            low = mid + 1
        } else {
            high = mid - 1
        }
    }
    return result
}
