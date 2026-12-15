package com.localify.app.domain.lyrics

/**
 * Pembaca kanji berbasis pemecah kata (kamus lengkap opsional, FU-37). Mengubah kanji menjadi hiragana dari bacaan
 * pemecah kata, lalu menggabung token dengan spasi menurut jenis kata:
 * - partikel dipisah dari kata benda ("risou wo", "kodoku ga"); は dan へ yang berjenis partikel dibaca wa dan e;
 * - kata bantu dan imbuhan (助動詞, 接続助詞 seperti て/ば, 動詞 非自立, 接尾) menempel ke kata sebelumnya;
 * - Latin dan kana/kanji dipisah spasi; tanda baca tidak diberi spasi.
 * Bila pemecah kata gagal atau bacaan token kosong, dipakai [fallback] (kamus kecil) untuk bagian itu.
 */
class MorphKanjiReader(
    private val tokenizer: MorphTokenizer,
    private val fallback: KanjiReader = KanjiReadings
) : KanjiReader {

    private enum class Kind { JP, LATIN, SYMBOL }

    override fun toKana(text: String): String {
        val src = substitute(text)
        val tokens = try {
            tokenizer.tokenize(src)
        } catch (e: Exception) {
            return fallback.toKana(text)
        }
        val sb = StringBuilder(src.length * 2)
        var prevKind: Kind? = null
        for (t in tokens) {
            if (t.surface.isBlank()) {
                sb.append(t.surface)
                prevKind = null
                continue
            }
            val kind = kindOf(t)
            if (prevKind != null && prevKind != Kind.SYMBOL && kind != Kind.SYMBOL &&
                !(prevKind == Kind.JP && kind == Kind.JP && attachesToPrevious(t))
            ) {
                sb.append(' ')
            }
            sb.append(pieceOf(t, kind))
            prevKind = kind
        }
        return sb.toString()
    }

    private fun kindOf(t: MorphToken): Kind = when {
        t.pos == "記号" -> Kind.SYMBOL
        t.readingKatakana != null -> Kind.JP
        t.surface.any { it.isCjkOrKana() } -> Kind.JP
        t.surface.all { it.code < 128 && (it.isLetterOrDigit() || it == '\'' || it == '-' || it == '.') } &&
            t.surface.any { it.isLetterOrDigit() } -> Kind.LATIN
        else -> Kind.SYMBOL
    }

    private fun pieceOf(t: MorphToken, kind: Kind): String {
        if (kind != Kind.JP) return t.surface
        val reading = t.readingKatakana ?: return fallback.toKana(t.surface)
        // Partikel は dan へ dibaca wa dan e (bukan ha dan he).
        if (t.pos == "助詞") {
            if (t.surface == "は") return "わ"
            if (t.surface == "へ") return "え"
        }
        return toHiragana(reading)
    }

    private fun attachesToPrevious(t: MorphToken): Boolean =
        t.pos == "助動詞" ||
            (t.pos == "助詞" && (t.pos2 == "接続助詞" || t.pos2 == "並立助詞" || t.surface == "って")) ||
            (t.pos == "動詞" && t.pos2 == "非自立") ||
            (t.pos2 == "接尾" && t.surface != "そう")

    private fun Char.isCjkOrKana(): Boolean = this in '぀'..'ヿ' || this in '一'..'鿿'

    private fun toHiragana(katakana: String): String = buildString(katakana.length) {
        for (c in katakana) append(if (c in 'ァ'..'ヶ') (c.code - 0x60).toChar() else c)
    }

    /**
     * Kata yang sering salah dibaca pemecah kata (angka + 人 dipecah dan dibaca "ni nin") diganti kana lebih dulu.
     * Daftar kecil; tambahkan hanya bila ditemukan kasus nyata.
     */
    private fun substitute(text: String): String {
        var s = text
        for ((word, kana) in SUBSTITUTIONS) if (word in s) s = s.replace(word, kana)
        return s
    }

    private companion object {
        val SUBSTITUTIONS = listOf(
            "一人" to "ひとり",
            "二人" to "ふたり",
            "三人" to "さんにん",
            "四人" to "よにん"
        )
    }
}
