package com.localify.app.domain.ai

import com.localify.app.domain.model.LyricLine
import com.localify.app.domain.model.LyricsDocument

/** Satu potongan hasil pengenalan suara. Waktu dalam milidetik. */
data class RawSegment(
    val startMs: Long,
    val endMs: Long,
    val text: String,
    /** Waktu per token (8.8); kosong bila waktu per token tidak dihitung. */
    val tokens: List<RawToken> = emptyList()
)

/**
 * Satu token teks Whisper dengan waktunya (milidetik). [bytes] adalah byte UTF-8 mentah: satu karakter
 * multi-byte (kana, kanji, hangul) bisa terpotong antar token, jadi penggabungan ke teks dilakukan kemudian.
 */
class RawToken(val startMs: Long, val endMs: Long, val bytes: ByteArray)

/**
 * Mengubah potongan mentah Whisper menjadi LyricsDocument per baris (tanpa waktu per kata).
 * Aturan sederhana dan hati-hati; daftar halusinasi hanya mencocokkan SELURUH isi segmen.
 */
object LyricsPostProcessor {
    /** Baris identik berturut-turut yang boleh dipertahankan; selebihnya dianggap pengulangan macet. */
    const val MAX_CONSECUTIVE_REPEATS = 3

    private val BRACKETED = Regex("^[\\[(].*[\\])]$")
    private val WHITESPACE = Regex("\\s+")

    private val MARKERS = setOf(
        "music", "applause", "laughter", "blankaudio", "silence", "singing", "noise", "instrumental"
    )

    // Sudah dinormalkan (huruf kecil, hanya huruf/angka).
    private val HALLUCINATIONS = setOf(
        "thanksforwatching",
        "thankyouforwatching",
        "pleasesubscribe",
        "subtitlesbytheamaraorgcommunity",
        "\u3054\u8996\u8074\u3042\u308a\u304c\u3068\u3046\u3054\u3056\u3044\u307e\u3057\u305f"
    )

    fun toDocument(segments: List<RawSegment>): LyricsDocument {
        val lines = ArrayList<LyricLine>()
        var lastKey: String? = null
        var run = 0
        for (seg in segments.sortedBy { it.startMs }) {
            val text = clean(seg.text) ?: continue
            val key = normalize(text)
            if (key.isEmpty() || key in HALLUCINATIONS) continue
            if (key == lastKey) {
                run++
                if (run > MAX_CONSECUTIVE_REPEATS) continue
            } else {
                lastKey = key
                run = 1
            }
            lines.add(LyricLine(timeMs = maxOf(seg.startMs, 0L), text = text, words = LyricsWords.build(seg, text)))
        }
        return LyricsDocument(lines = lines, isSynced = true)
    }

    private fun clean(raw: String): String? {
        val text = raw.replace("\u266A", " ").replace("\u266B", " ")
            .replace(WHITESPACE, " ").trim()
        if (text.isEmpty()) return null
        if (text.length >= 2 && BRACKETED.matches(text)) {
            if (normalize(text.substring(1, text.length - 1)) in MARKERS) return null
        }
        return text
    }

    private fun normalize(s: String): String {
        val sb = StringBuilder()
        for (ch in s) if (Character.isLetterOrDigit(ch)) sb.append(ch.lowercaseChar())
        return sb.toString()
    }
}
