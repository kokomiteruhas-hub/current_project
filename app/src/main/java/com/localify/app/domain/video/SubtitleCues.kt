package com.localify.app.domain.video

import com.localify.app.domain.lyrics.KanjiReader
import com.localify.app.domain.lyrics.LyricsKaraoke
import com.localify.app.domain.lyrics.RomajiWords
import com.localify.app.domain.lyrics.Romanizer
import com.localify.app.domain.model.WordTiming

/**
 * Satu baris subtitle. Waktu dalam milidetik sejak awal video. [words] = waktu per kata (absolut, dari tag karaoke ASS \k/\kf/\K/\ko atau cap waktu
 * sebaris WebVTT) bila berkas memilikinya; kosong bila tidak ada. Gabungan teks [words] selalu sama dengan [text], jadi mode Karaoke hanya cara menggambar.
 */
data class SubtitleCue(val startMs: Long, val endMs: Long, val text: String, val words: List<WordTiming> = emptyList())

/** Format subtitle luar yang didukung. */
enum class SubtitleFormat(val stored: String, val label: String) {
    SRT("srt", "SRT"), VTT("vtt", "WebVTT"), ASS("ass", "SSA/ASS"), SAMI("smi", "SAMI");

    companion object {
        fun fromStored(v: String?): SubtitleFormat = entries.firstOrNull { it.stored == v } ?: SRT
    }
}

/**
 * Parser subtitle luar (SRT dan WebVTT), murni Kotlin tanpa Android. Toleran: BOM, CRLF, nomor urut opsional, koma atau titik pada
 * milidetik, jam opsional (VTT), tag HTML sederhana (`<i>`, `<b>`, `<font>`, `<c.warna>`, `<v Nama>`) dan kode gaya ASS dibuang.
 * Blok yang rusak dilewati, bukan menggagalkan seluruh berkas.
 */
object SubtitleParser {
    private val TIME = Regex("""(?:(\d{1,2}):)?(\d{2}):(\d{2})[,.](\d{1,3})\s*-->\s*(?:(\d{1,2}):)?(\d{2}):(\d{2})[,.](\d{1,3})""")
    private val HTML_TAG = Regex("""</?[a-zA-Z][^>]*>""")
    private val ASS_TAG = Regex("""\{\\[^}]*\}""")
    private val VTT_STAMP = Regex("""<(?:(\d{1,2}):)?(\d{2}):(\d{2})\.(\d{3})>""")

    /** Format ditebak dari isi: WEBVTT = VTT, [Script Info] atau [Events] + Dialogue: = SSA/ASS, <SAMI> = SAMI, selain itu SRT. */
    fun detect(text: String): SubtitleFormat {
        val t = text.removePrefix("﻿").trimStart()
        return when {
            t.startsWith("WEBVTT") -> SubtitleFormat.VTT
            t.startsWith("[Script Info]", ignoreCase = true) || (t.contains("[Events]", ignoreCase = true) && t.contains("Dialogue:")) -> SubtitleFormat.ASS
            t.contains("<SAMI", ignoreCase = true) -> SubtitleFormat.SAMI
            else -> SubtitleFormat.SRT
        }
    }

    fun parse(text: String): List<SubtitleCue> = when (detect(text)) {
        SubtitleFormat.ASS -> SubtitleParserAss.parse(text)
        SubtitleFormat.SAMI -> SubtitleParserSami.parse(text)
        else -> parseSrtVtt(text)
    }

    private fun parseSrtVtt(text: String): List<SubtitleCue> {
        val clean = text.removePrefix("﻿").replace("\r\n", "\n").replace('\r', '\n')
        val cues = ArrayList<SubtitleCue>()
        for (block in clean.split(Regex("\n{2,}"))) {
            val lines = block.trim('\n').split('\n')
            if (lines.firstOrNull()?.let { it.startsWith("NOTE") || it.startsWith("STYLE") || it.startsWith("REGION") } == true) continue
            val timeIdx = lines.indexOfFirst { TIME.containsMatchIn(it) }
            if (timeIdx < 0) continue
            val m = TIME.find(lines[timeIdx])!!.groupValues
            val start = toMs(m[1], m[2], m[3], m[4])
            val end = toMs(m[5], m[6], m[7], m[8])
            val raw = lines.drop(timeIdx + 1).joinToString("\n") { it.trim() }
            val body = raw.replace(VTT_STAMP, "").replace(ASS_TAG, "").replace(HTML_TAG, "").trim()
            if (body.isEmpty() || end < start) continue
            cues += SubtitleCue(start, end, body, vttWords(raw, start, end, body))
        }
        return cues.sortedBy { it.startMs }
    }

    /** Waktu per kata dari cap waktu sebaris (<00:01.250>); kosong bila tidak ada atau gabungan katanya tidak sama dengan [body]. */
    private fun vttWords(raw: String, start: Long, end: Long, body: String): List<WordTiming> {
        val stamps = VTT_STAMP.findAll(raw).toList()
        if (stamps.isEmpty()) return emptyList()
        val pieces = ArrayList<Pair<Long, String>>()
        var from = start
        var pos = 0
        for (m in stamps) {
            pieces += from to raw.substring(pos, m.range.first)
            from = toMs(m.groupValues[1], m.groupValues[2], m.groupValues[3], m.groupValues[4]); pos = m.range.last + 1
        }
        pieces += from to raw.substring(pos)
        val timed = pieces.mapIndexed { i, (t, txt) -> Triple(t, pieces.getOrNull(i + 1)?.first ?: end, txt.replace(ASS_TAG, "").replace(HTML_TAG, "")) }
        return SubtitleKaraoke.finish(timed, body)
    }

    private fun toMs(h: String, m: String, s: String, ms: String): Long =
        (h.toLongOrNull() ?: 0L) * 3_600_000 + m.toLong() * 60_000 + s.toLong() * 1000 + ms.padEnd(3, '0').take(3).toLong()
}

object SubtitleTimeline {
    /**
     * Baris yang tampil pada [positionMs] setelah digeser [offsetMs] (offset positif = subtitle muncul lebih lambat,
     * sama dengan geser waktu lirik). Mengembalikan semua baris yang tumpang tindih. [cues] harus terurut menurut awal.
     */
    fun active(cues: List<SubtitleCue>, positionMs: Long, offsetMs: Long = 0L): List<SubtitleCue> {
        val t = positionMs - offsetMs
        // Cari batas atas: baris pertama yang mulai SETELAH t.
        var lo = 0
        var hi = cues.size
        while (lo < hi) { val mid = (lo + hi) ushr 1; if (cues[mid].startMs <= t) lo = mid + 1 else hi = mid }
        val out = ArrayList<SubtitleCue>()
        var i = lo - 1
        // Mundur untuk baris yang tumpang tindih. Baris panjang (mis. tanda di layar) tetap harus terlihat walau banyak baris pendek
        // dimulai sesudahnya, jadi pemindaian berhenti menurut waktu (MAX_LOOKBACK_MS) dengan batas jumlah agar tetap murah.
        var scanned = 0
        while (i >= 0 && scanned < MAX_SCAN && cues[i].startMs >= t - MAX_LOOKBACK_MS) {
            if (cues[i].endMs > t) out += cues[i]
            i--; scanned++
        }
        return out.sortedBy { it.startMs }
    }

    private const val MAX_LOOKBACK_MS = 120_000L
    private const val MAX_SCAN = 400
}

/** Helper murni mode Karaoke: memilih kata aktif dari posisi pemutar. Tidak menyentuh teks atau waktu cue. */
object SubtitleKaraoke {
    /** Indeks kata terakhir yang sudah mulai pada [positionMs] (setelah geser [offsetMs]); -1 bila belum ada. */
    fun activeWordIndex(words: List<WordTiming>, positionMs: Long, offsetMs: Long = 0L): Int = LyricsKaraoke.activeWordIndex(words, positionMs - offsetMs)

    /** Merapikan potongan (mulai, akhir, teks) menjadi kata: spasi ujung dibuang, kata kosong dilewati, dan hasilnya dibuang bila gabungannya tidak sama dengan [body]. */
    internal fun finish(timed: List<Triple<Long, Long, String>>, body: String): List<WordTiming> {
        val list = timed.toMutableList()
        if (list.isNotEmpty()) list[0] = list[0].copy(third = list[0].third.trimStart())
        if (list.isNotEmpty()) list[list.lastIndex] = list.last().copy(third = list.last().third.trimEnd())
        val words = list.filter { it.third.isNotEmpty() }.map { (s, e, t) -> WordTiming(s, maxOf(s, e), t) }
        return if (words.isNotEmpty() && words.joinToString("") { it.text } == body) words else emptyList()
    }
}

/**
 * Romaji untuk subtitle, sama dengan Romaji AI Lirik: [Romanizer.romanize] dipakai untuk SEMUA cue (kana = Hepburn, hangul = Revised Romanization, teks Latin dan
 * kanji yang tidak terbaca dibiarkan apa adanya). Baris romaji hanya ditampilkan bila hasilnya berbeda dari teks asli, jadi teks Latin dan kanji-saja tidak diberi baris tambahan.
 */
/** Gaya Romaji subtitle video. Nilai tersimpan di video_subtitle_romanize: "1" = di bawah teks asli (nilai lama tetap berlaku), "2" = ganti teks asli, selain itu mati. */
enum class RomajiStyle(val stored: String) {
    OFF("0"), BELOW("1"), REPLACE("2");

    companion object { fun fromStored(v: String?): RomajiStyle = entries.firstOrNull { it.stored == v } ?: OFF }
}

object SubtitleRomaji {
    /** Satu baris Romaji siap tampil: teks romaji dan waktu per kata (waktu sumber, via [RomajiWords.map]; kosong bila tak ada waktu kata atau pemetaan gagal). null bila tak ada baris romaji. */
    fun view(text: String, words: List<WordTiming>, reader: KanjiReader): Pair<String, List<WordTiming>>? {
        val line = line(text, reader) ?: return null
        val mapped = if (words.isEmpty()) emptyList() else words(words, reader).orEmpty()
        return (if (mapped.isNotEmpty()) mapped.joinToString("") { it.text } else line) to mapped
    }

    /** Romaji teks, atau null bila hasilnya kosong atau sama dengan teks asli (setelah trim). */
    fun line(text: String, reader: KanjiReader): String? =
        Romanizer.romanize(text, reader).trim().takeIf { it.isNotEmpty() && it != text.trim() }

    /** Waktu per kata yang dipetakan ke teks romaji lewat [RomajiWords.map] (gabungannya sama dengan romaji utuh); null bila tidak ada baris romaji atau pemetaan gagal. */
    fun words(words: List<WordTiming>, reader: KanjiReader): List<WordTiming>? {
        if (words.isEmpty() || line(words.joinToString("") { it.text }, reader) == null) return null
        return RomajiWords.map(words) { Romanizer.romanize(it, reader) }
    }
}

/** Membaca byte berkas subtitle menjadi teks: BOM UTF-8/UTF-16, UTF-16 tanpa BOM (banyak byte nol), UTF-8 yang sah, selain itu Windows-1252. */
object SubtitleText {
    fun decode(bytes: ByteArray): String {
        if (bytes.size >= 2) {
            val b0 = bytes[0].toInt() and 0xFF; val b1 = bytes[1].toInt() and 0xFF
            if (b0 == 0xFF && b1 == 0xFE) return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
            if (b0 == 0xFE && b1 == 0xFF) return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
        }
        if (bytes.size >= 4) {
            val sample = minOf(bytes.size, 200)
            var evenZero = 0; var oddZero = 0
            for (k in 0 until sample) if (bytes[k].toInt() == 0) { if (k % 2 == 0) evenZero++ else oddZero++ }
            if (oddZero * 3 >= sample && evenZero == 0) return String(bytes, Charsets.UTF_16LE)
            if (evenZero * 3 >= sample && oddZero == 0) return String(bytes, Charsets.UTF_16BE)
        }
        return try {
            Charsets.UTF_8.newDecoder().onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
                .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT).decode(java.nio.ByteBuffer.wrap(bytes)).toString()
        } catch (e: java.nio.charset.CharacterCodingException) {
            String(bytes, charset("windows-1252"))
        }
    }
}

/** Gaya subtitle global (satu pengaturan untuk semua video). */
data class SubtitleStyle(
    val sizeSp: Int = 18,
    val color: SubtitleColor = SubtitleColor.WHITE,
    val background: SubtitleBackground = SubtitleBackground.SOFT,
    /** Jarak dari tepi bawah video sebagai persen tinggi (2..30). */
    val bottomPercent: Int = 8,
    val font: SubtitleFont = SubtitleFont.SANS
) {
    companion object {
        val SIZES = listOf(14, 18, 22, 28)

        fun fromStored(size: String?, color: String?, bg: String?, bottom: String?, font: String? = null) = SubtitleStyle(
            sizeSp = size?.toIntOrNull()?.takeIf { it in 10..40 } ?: 18,
            color = SubtitleColor.entries.firstOrNull { it.stored == color } ?: SubtitleColor.WHITE,
            background = SubtitleBackground.entries.firstOrNull { it.stored == bg } ?: SubtitleBackground.SOFT,
            bottomPercent = bottom?.toIntOrNull()?.coerceIn(2, 30) ?: 8,
            font = SubtitleFont.entries.firstOrNull { it.stored == font } ?: SubtitleFont.SANS
        )
    }
}

/** Keluarga huruf subtitle: font bawaan Android (tanpa berkas font tambahan). */
enum class SubtitleFont(val stored: String, val label: String) {
    SANS("sans", "Sans"), SERIF("serif", "Serif"), MONO("mono", "Monospace"), CASUAL("casual", "Santai")
}

enum class SubtitleColor(val stored: String, val label: String, val argb: Long) {
    WHITE("white", "Putih", 0xFFFFFFFF), YELLOW("yellow", "Kuning", 0xFFFFE54C), CYAN("cyan", "Biru muda", 0xFF7FE9FF)
}

enum class SubtitleBackground(val stored: String, val label: String, val alpha: Float) {
    NONE("none", "Tanpa", 0f), SOFT("soft", "Lembut", 0.45f), SOLID("solid", "Pekat", 0.85f)
}
