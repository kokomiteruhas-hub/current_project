package com.localify.app.domain.video

import com.localify.app.domain.model.WordTiming

/**
 * Parser SSA/ASS (teks saja): bagian [Events], urutan kolom dari baris Format, baris Dialogue; kode gaya {\...} dibuang, \N dan \n menjadi baris baru,
 * \h menjadi spasi. Gaya penuh (posisi, warna, animasi) tidak ditiru. Baris Comment dan blok rusak dilewati.
 */
object SubtitleParserAss {
    private val ASS_TAG = Regex("""\{[^}]*\}""")
    private val TIME = Regex("""(\d+):(\d{1,2}):(\d{1,2})[.,](\d{1,3})""")

    /** Gambar vektor ({\p1} dan seterusnya): isinya perintah gambar, bukan teks. */
    private val VECTOR = Regex("""\\p\s*[1-9]""")

    /** Teks yang diposisikan bebas (tanda/teks di layar), bukan dialog. */
    private val POSITIONED = Regex("""\\(pos|move)\s*\(""")

    /** Nama gaya lagu pembuka/penutup, tanda, karaoke, dan kredit. */
    private val NON_DIALOGUE_STYLE = Regex("""(?i)(^|[\s_\-.])(op|ed|opening|ending|sign|signs|song|karaoke|kfx|insert|credits?|staff|logo|typeset\w*)\d*([\s_\-.]|$)""")

    private class Entry(val cue: SubtitleCue, val style: String, val positioned: Boolean)

    fun parse(text: String): List<SubtitleCue> {
        val lines = text.removePrefix("﻿").replace("\r\n", "\n").replace('\r', '\n').split('\n')
        var inEvents = false
        var cols = listOf("layer", "start", "end", "style", "name", "marginl", "marginr", "marginv", "effect", "text")
        val out = ArrayList<Entry>()
        for (raw in lines) {
            val line = raw.trim()
            if (line.startsWith("[")) { inEvents = line.equals("[Events]", ignoreCase = true); continue }
            if (!inEvents) continue
            if (line.startsWith("Format:", ignoreCase = true)) { cols = line.substringAfter(':').split(',').map { it.trim().lowercase() }; continue }
            if (!line.startsWith("Dialogue:", ignoreCase = true)) continue
            val fields = line.substringAfter(':').trimStart().split(',', limit = cols.size)
            val iStart = cols.indexOf("start"); val iEnd = cols.indexOf("end"); val iText = cols.indexOf("text")
            if (iStart < 0 || iEnd < 0 || iText < 0 || fields.size <= iText) continue
            val start = toMs(fields[iStart]) ?: continue
            val end = toMs(fields[iEnd]) ?: continue
            val tags = ASS_TAG.findAll(fields[iText]).joinToString("") { it.value }
            if (VECTOR.containsMatchIn(tags)) continue
            val body = clean(fields[iText].replace(ASS_TAG, "")).trim()
            if (body.isEmpty() || end < start) continue
            val style = cols.indexOf("style").let { if (it >= 0) fields.getOrNull(it)?.trim().orEmpty() else "" }
            out += Entry(SubtitleCue(start, end, body, karaokeWords(fields[iText], start, body)), style, POSITIONED.containsMatchIn(tags))
        }
        // Buang lagu, tanda, dan teks berposisi hanya bila dialog masih tersisa; berkas yang seluruhnya bergaya itu tetap tampil.
        var list: List<Entry> = out
        list.filter { !NON_DIALOGUE_STYLE.containsMatchIn(it.style) }.takeIf { it.isNotEmpty() }?.let { list = it }
        list.filter { !it.positioned }.takeIf { it.isNotEmpty() && it.size * 10 >= list.size * 7 }?.let { list = it }
        // Layer bayangan/garis tepi mengulang teks yang sama pada waktu yang sama.
        return list.map { it.cue }.distinct().sortedBy { it.startMs }
    }

    private fun clean(s: String) = s.replace("\\N", "\n").replace("\\n", "\n").replace("\\h", " ")

    /** Tag karaoke: \k, \K, \kf, \ko + durasi dalam sentimeter. \kt dan tag lain tidak cocok (wajib diikuti angka). */
    private val KARAOKE = Regex("""\\(?:kf|ko|[kK])(\d+)""")
    private val BLOCK = Regex("""\{[^}]*\}""")

    /**
     * Waktu per kata dari tag karaoke: tiap blok berisi tag \k membuka kata baru berdurasi tersebut, berurutan sejak awal baris; teks sebelum tag pertama menjadi
     * kata berdurasi nol. Kosong bila tidak ada tag atau gabungan katanya tidak sama dengan [body] (mis. \p, \N tak terduga).
     */
    private fun karaokeWords(raw: String, start: Long, body: String): List<WordTiming> {
        if (!KARAOKE.containsMatchIn(raw)) return emptyList()
        val timed = ArrayList<Triple<Long, Long, String>>()
        var cursor = start
        var dur = 0L
        val acc = StringBuilder()
        fun flush() {
            val e = cursor + dur
            if (acc.isNotEmpty()) timed += Triple(cursor, e, clean(acc.toString()))
            cursor = e; acc.clear()
        }
        var pos = 0
        for (m in BLOCK.findAll(raw)) {
            acc.append(raw, pos, m.range.first); pos = m.range.last + 1
            val k = KARAOKE.findAll(m.value).lastOrNull() ?: continue
            flush()
            dur = k.groupValues[1].toLong() * 10
        }
        acc.append(raw, pos, raw.length)
        flush()
        return SubtitleKaraoke.finish(timed, body)
    }

    private fun toMs(s: String): Long? {
        val m = TIME.find(s.trim()) ?: return null
        val g = m.groupValues
        // Sentimeter ASS ("0:00:01.50" = 1,5 dtk): satu atau dua digit berarti persepuluh atau perseratus.
        val frac = g[4].padEnd(3, '0').take(3).toLong().let { if (g[4].length == 2) g[4].toLong() * 10 else it }
        return g[1].toLong() * 3_600_000 + g[2].toLong() * 60_000 + g[3].toLong() * 1000 + frac
    }
}

/**
 * Parser SAMI (.smi): blok <SYNC Start=ms> berisi <P Class=...>teks. Bila ada beberapa kelas bahasa dipakai kelas dengan blok teks terbanyak. Teks kosong
 * (&nbsp;) menutup baris sebelumnya; akhir baris terakhir diberi 5 detik. Tag HTML dibuang, <br> menjadi baris baru.
 */
object SubtitleParserSami {
    private val SYNC = Regex("""<SYNC\s+Start\s*=\s*"?(\d+)"?[^>]*>""", RegexOption.IGNORE_CASE)
    private val P_CLASS = Regex("""<P\s+[^>]*Class\s*=\s*"?([A-Za-z0-9_-]+)"?[^>]*>""", RegexOption.IGNORE_CASE)
    private val BR = Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE)
    private val TAG = Regex("""<[^>]+>""")

    fun parse(text: String): List<SubtitleCue> {
        val clean = text.removePrefix("﻿").replace("\r\n", "\n").replace('\r', '\n')
        val syncs = SYNC.findAll(clean).toList()
        if (syncs.isEmpty()) return emptyList()
        data class Block(val start: Long, val cls: String?, val text: String)
        val blocks = syncs.mapIndexed { i, m ->
            val end = if (i + 1 < syncs.size) syncs[i + 1].range.first else clean.length
            val body = clean.substring(m.range.last + 1, end)
            val cls = P_CLASS.find(body)?.groupValues?.get(1)
            val txt = decode(body.replace(BR, "\n").replace(TAG, "")).trim()
            Block(m.groupValues[1].toLong(), cls, txt)
        }
        val chosen = blocks.filter { it.cls != null && it.text.isNotEmpty() }.groupingBy { it.cls }.eachCount().maxByOrNull { it.value }?.key
        val filtered = if (chosen == null) blocks else blocks.filter { it.cls == null || it.cls.equals(chosen, ignoreCase = true) }
        val out = ArrayList<SubtitleCue>()
        for ((i, b) in filtered.withIndex()) {
            if (b.text.isEmpty()) continue
            val end = filtered.getOrNull(i + 1)?.start ?: (b.start + 5_000)
            if (end > b.start) out += SubtitleCue(b.start, end, b.text)
        }
        return out.sortedBy { it.startMs }
    }

    private fun decode(s: String): String = s.replace("&nbsp;", " ").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&#39;", "'")
}
