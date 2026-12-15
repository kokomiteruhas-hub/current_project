package com.localify.app.domain.lyrics

import com.localify.app.domain.model.WordTiming

/**
 * Memetakan waktu per kata ke teks romaji, supaya Karaoke tetap menyorot kata demi kata saat Romaji menyala.
 *
 * Romaji tidak bisa dibuat per kata secara terpisah (bacaan kanji dan spasi bergantung pada kalimat utuh), jadi
 * seluruh teks kata digabung dan di-romaji-kan sekali, lalu batas tiap kata dicari lewat romaji dari awalan teks
 * sampai batas itu: awalan romaji yang sama dengan romaji utuh menentukan posisi batas di romaji utuh. Bila awalan
 * berubah di ujungnya (mis. partikel は yang jadi "wa" hanya di ujung), batas jatuh sedikit lebih awal; hasilnya
 * tetap gabungan romaji utuh yang sama.
 */
object RomajiWords {
    /**
     * @return kata dengan teks romaji (gabungannya sama dengan romaji teks utuh), atau null bila romaji kosong.
     * Kata yang romajinya kosong (mis. hanya tanda baca yang melebur) dibuang.
     */
    fun map(words: List<WordTiming>, romanize: (String) -> String): List<WordTiming>? {
        if (words.isEmpty()) return null
        val whole = words.joinToString("") { it.text }
        if (whole.isBlank()) return null
        val full = romanize(whole)
        if (full.isBlank()) return null

        val result = ArrayList<WordTiming>(words.size)
        var consumed = 0   // jumlah karakter teks asli yang sudah dilewati
        var prevPos = 0    // posisi di romaji utuh
        words.forEachIndexed { i, w ->
            consumed += w.text.length
            val pos = if (i == words.lastIndex) {
                full.length
            } else {
                commonPrefixLength(romanize(whole.substring(0, consumed)), full).coerceIn(prevPos, full.length)
            }
            var piece = full.substring(prevPos, pos)
            prevPos = pos
            if (result.isEmpty()) piece = piece.trimStart()
            if (piece.isNotEmpty()) result += w.copy(text = piece)
        }
        return result.takeIf { it.isNotEmpty() }
    }

    private fun commonPrefixLength(a: String, b: String): Int {
        val n = minOf(a.length, b.length)
        var i = 0
        while (i < n && a[i] == b[i]) i++
        return i
    }
}
