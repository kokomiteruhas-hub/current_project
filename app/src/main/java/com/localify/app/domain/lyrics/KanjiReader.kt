package com.localify.app.domain.lyrics

/**
 * Mengubah kanji menjadi hiragana (bacaan) dan membiarkan karakter lain. Dipisah dari [Romanizer] agar sumber
 * bacaan dapat diganti (kamus kecil sekarang, pustaka morfologi di kemudian hari) tanpa mengubah Romanizer.
 */
fun interface KanjiReader {
    fun toKana(text: String): String
}
