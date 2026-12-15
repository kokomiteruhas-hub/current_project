package com.localify.app.domain.lyrics

/**
 * Satu token hasil pemecah kata Jepang. [readingKatakana] null bila bacaan tidak tersedia (kata tak dikenal, simbol).
 * [pos] adalah jenis kata tingkat 1 (mis. 名詞, 動詞, 助詞, 助動詞), [pos2] tingkat 2 (mis. 接続助詞, 非自立, 接尾).
 */
data class MorphToken(val surface: String, val readingKatakana: String?, val pos: String, val pos2: String = "")

/** Pemecah kata Jepang (kamus lengkap opsional, FU-37). Domain tidak tahu pustaka di baliknya. */
fun interface MorphTokenizer {
    fun tokenize(text: String): List<MorphToken>
}
