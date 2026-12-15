package com.localify.app.domain.ai

import com.localify.app.domain.model.WordTiming
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction

/**
 * Menyusun waktu per kata dari token Whisper (8.8). Waktu token hanya perkiraan, jadi hasilnya divalidasi ketat:
 * bila ada yang janggal fungsi mengembalikan null dan baris itu tetap memakai waktu per baris (tidak ada waktu per
 * kata yang salah ikut tersimpan).
 */
object LyricsWords {
    /** Toleransi waktu token di luar rentang segmen (token heuristik kadang sedikit melewati batas). */
    const val RANGE_TOLERANCE_MS = 1_500L

    private class Unit(val startMs: Long, val endMs: Long, val text: String)

    /**
     * @param cleanedText teks baris final (sudah dibersihkan [LyricsPostProcessor]); gabungan kata harus sama
     * dengannya (spasi diabaikan).
     */
    fun build(segment: RawSegment, cleanedText: String): List<WordTiming>? {
        val tokens = segment.tokens
        if (tokens.isEmpty()) return null
        // Validasi dasar: waktu tidak negatif, urutan awal tidak turun, dan dekat rentang segmen.
        var prevStart = Long.MIN_VALUE
        for (t in tokens) {
            if (t.startMs < 0L || t.endMs < t.startMs || t.startMs < prevStart) return null
            prevStart = t.startMs
        }
        if (tokens.first().startMs < segment.startMs - RANGE_TOLERANCE_MS) return null
        if (tokens.last().endMs > segment.endMs + RANGE_TOLERANCE_MS) return null

        val units = mergeToUnits(segment) ?: return null
        val words = groupIntoWords(units)
        if (words.isEmpty()) return null
        if (words.size > 1 && words.all { it.startMs == words.first().startMs }) return null

        // Teks kata harus sama dengan teks baris (spasi diabaikan); bila tidak, jangan simpan waktu per kata.
        val joined = words.joinToString("") { it.text }
        if (stripSpaces(joined) != stripSpaces(cleanedText)) return null

        val result = ArrayList<WordTiming>(words.size)
        words.forEachIndexed { i, w ->
            var text = w.text
            if (i == 0) text = text.trimStart()
            if (i == words.lastIndex) text = text.trimEnd()
            if (text.isNotEmpty()) result += WordTiming(w.startMs, null, text)
        }
        if (result.isEmpty()) return null
        val last = words.last()
        if (last.endMs > last.startMs) result[result.lastIndex] = result.last().copy(endMs = last.endMs)
        return result
    }

    /** Menggabungkan token sampai byte-nya membentuk UTF-8 utuh (satu karakter bisa terpotong antar token). */
    private fun mergeToUnits(segment: RawSegment): List<Unit>? {
        val units = ArrayList<Unit>()
        val buffer = ByteArrayOutputStream()
        var groupStart = 0L
        var groupEnd = 0L
        for (t in segment.tokens) {
            if (buffer.size() == 0) groupStart = t.startMs
            buffer.write(t.bytes)
            groupEnd = t.endMs
            val text = decodeStrict(buffer.toByteArray()) ?: continue
            buffer.reset()
            units += Unit(groupStart, groupEnd, text)
        }
        if (buffer.size() != 0) return null   // byte tersisa yang tak pernah utuh: data meragukan
        return units
    }

    private fun decodeStrict(bytes: ByteArray): String? = try {
        Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes))
            .toString()
    } catch (e: CharacterCodingException) {
        null
    }

    private class RawWord(var startMs: Long, var endMs: Long, var text: String)

    private fun groupIntoWords(units: List<Unit>): List<RawWord> {
        val words = ArrayList<RawWord>()
        for (u in units) {
            val text = u.text.replace("♪", "").replace("♫", "").replace(WHITESPACE, " ")
            if (text.isBlank()) continue
            val prev = words.lastOrNull()
            if (prev != null && attachesToPrevious(prev.text, text)) {
                prev.text += text
                prev.endMs = u.endMs
            } else {
                words += RawWord(u.startMs, u.endMs, text)
            }
        }
        // Awal kata tidak boleh turun (jaga bila token berdurasi nol saling menimpa).
        var floor = 0L
        for (w in words) {
            if (w.startMs < floor) w.startMs = floor
            floor = w.startMs
        }
        return words
    }

    /**
     * Potongan sub-kata Latin dan tanda baca menempel ke kata sebelumnya; karakter lain (kana, kanji, hangul)
     * berdiri sendiri, begitu juga potongan yang diawali spasi.
     */
    private fun attachesToPrevious(prev: String, next: String): Boolean {
        val first = next.first()
        if (first == ' ') return false
        if (first in PUNCTUATION) return true
        val last = prev.last()
        return isLatinAlnum(last) && isLatinAlnum(first)
    }

    private fun isLatinAlnum(c: Char) = c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9'

    private fun stripSpaces(s: String) = s.filterNot { it.isWhitespace() }

    private val WHITESPACE = Regex("\\s+")
    private const val PUNCTUATION = ".,!?;:…、。！？)\"'」』"
}
