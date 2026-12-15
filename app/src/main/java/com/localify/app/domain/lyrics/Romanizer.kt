package com.localify.app.domain.lyrics

/**
 * Romanisasi saat tampil: hangul (Revised Romanization), hiragana/katakana (Hepburn).
 * Fungsi murni tanpa Android, dipakai ulang untuk subtitle video (Phase 9). Teks Latin, angka, dan karakter lain
 * dibiarkan. Kanji tidak ditangani di sini (bagian terpisah: lihat kamus kanji); kanji yang tersisa tampil apa adanya.
 *
 * Batas yang diketahui: を selalu "wo" (dipisah spasi); は di ujung potongan kana dibaca partikel "wa" (kecuali
 * こんにちは/こんばんは), は di tengah potongan tetap "ha", dan へ tetap "he" kecuali dipisah oleh KanjiReadings
 * (tanpa konteks tata bahasa penuh); bunyi tegang
 * Korea tidak ditandai (sesuai RR), dan vokal panjang Jepang ditulis berulang (toukyou, koohii), bukan makron.
 */
object Romanizer {

    /** [kanji] opsional: bila ada, kanji diubah ke kana lebih dulu; tanpa itu kanji tampil apa adanya. */
    fun romanize(source: String, kanji: KanjiReader? = null): String {
        val text = kanji?.toKana(source) ?: source
        val out = StringBuilder()
        var i = 0
        while (i < text.length) {
            val c = text[i]
            when {
                isHangul(c) -> {
                    var j = i
                    while (j < text.length && isHangul(text[j])) j++
                    out.append(romanizeHangul(text.substring(i, j)))
                    i = j
                }
                isKana(c) -> {
                    var j = i
                    while (j < text.length && isKana(text[j])) j++
                    out.append(romanizeKana(text.substring(i, j)))
                    i = j
                }
                else -> {
                    out.append(PUNCTUATION[c] ?: c.toString())
                    i++
                }
            }
        }
        // Spasi sesudah tanda baca Jepang tidak perlu di ujung baris.
        return out.toString().replace(Regex("([,.]) $"), "$1")
    }

    // ---------- Hangul ----------

    private fun isHangul(c: Char) = c in '가'..'힣'

    private const val LEADS = "ㄱㄲㄴㄷㄸㄹㅁㅂㅃㅅㅆㅇㅈㅉㅊㅋㅌㅍㅎ"
    private val LEAD_ROM = arrayOf("g", "kk", "n", "d", "tt", "r", "m", "b", "pp", "s", "ss", "", "j", "jj", "ch", "k", "t", "p", "h")
    private val VOWEL_ROM = arrayOf(
        "a", "ae", "ya", "yae", "eo", "e", "yeo", "ye", "o", "wa", "wae",
        "oe", "yo", "u", "wo", "we", "wi", "yu", "eu", "ui", "i"
    )
    private val TAILS = arrayOf(
        "", "ㄱ", "ㄲ", "ㄳ", "ㄴ", "ㄵ", "ㄶ", "ㄷ", "ㄹ", "ㄺ", "ㄻ", "ㄼ", "ㄽ", "ㄾ", "ㄿ", "ㅀ",
        "ㅁ", "ㅂ", "ㅄ", "ㅅ", "ㅆ", "ㅇ", "ㅈ", "ㅊ", "ㅋ", "ㅌ", "ㅍ", "ㅎ"
    )
    private const val VOWEL_I = 20

    private class Syl(var lead: Char, val vowel: Int, val rawTail: String) {
        var fin: Char? = null
    }

    /** Bunyi akhir suku kata bila diikuti konsonan atau akhir kata. */
    private fun finalSound(t: String): Char = when (t) {
        "ㄱ", "ㄲ", "ㅋ", "ㄳ", "ㄺ" -> 'ㄱ'
        "ㄴ", "ㄵ", "ㄶ" -> 'ㄴ'
        "ㄷ", "ㅅ", "ㅆ", "ㅈ", "ㅊ", "ㅌ", "ㅎ" -> 'ㄷ'
        "ㄹ", "ㄼ", "ㄽ", "ㄾ", "ㅀ" -> 'ㄹ'
        "ㅁ", "ㄻ" -> 'ㅁ'
        "ㅂ", "ㅍ", "ㅄ", "ㄿ" -> 'ㅂ'
        else -> 'ㅇ'
    }

    /** Pemisahan patah akhir sebelum vokal: (tetap di suku kata ini, pindah ke suku berikutnya). */
    private fun liaisonSplit(t: String): Pair<Char?, Char?> = when (t) {
        "ㄳ" -> 'ㄱ' to 'ㅅ'
        "ㄵ" -> 'ㄴ' to 'ㅈ'
        "ㄶ" -> 'ㄴ' to null
        "ㄺ" -> 'ㄹ' to 'ㄱ'
        "ㄻ" -> 'ㄹ' to 'ㅁ'
        "ㄼ" -> 'ㄹ' to 'ㅂ'
        "ㄽ" -> 'ㄹ' to 'ㅅ'
        "ㄾ" -> 'ㄹ' to 'ㅌ'
        "ㄿ" -> 'ㄹ' to 'ㅍ'
        "ㅀ" -> 'ㄹ' to null
        "ㅄ" -> 'ㅂ' to 'ㅅ'
        "ㅇ" -> 'ㅇ' to null
        "ㅎ" -> null to null
        else -> null to t[0]
    }

    private fun finalLetters(c: Char?): String = when (c) {
        'ㄱ' -> "k"; 'ㄴ' -> "n"; 'ㄷ' -> "t"; 'ㄹ' -> "l"; 'ㅁ' -> "m"; 'ㅂ' -> "p"; 'ㅇ' -> "ng"
        else -> ""
    }

    private fun romanizeHangul(run: String): String {
        val syls = run.map { ch ->
            val s = ch.code - 0xAC00
            Syl(LEADS[s / 588], (s % 588) / 28, TAILS[s % 28])
        }
        for (i in syls.indices) {
            val cur = syls[i]
            val raw = cur.rawTail
            if (raw.isEmpty()) continue
            val next = syls.getOrNull(i + 1)
            if (next == null) {
                cur.fin = finalSound(raw)
            } else if (next.lead == 'ㅇ') {
                val (stay, move) = liaisonSplit(raw)
                cur.fin = stay
                if (move != null) {
                    var m = move
                    if (next.vowel == VOWEL_I) m = if (m == 'ㄷ') 'ㅈ' else if (m == 'ㅌ') 'ㅊ' else m
                    next.lead = m
                }
            } else if ((raw == "ㅎ" || raw == "ㄶ" || raw == "ㅀ") && next.lead in "ㄱㄷㅈ") {
                next.lead = when (next.lead) { 'ㄱ' -> 'ㅋ'; 'ㄷ' -> 'ㅌ'; else -> 'ㅊ' }
                cur.fin = when (raw) { "ㄶ" -> 'ㄴ'; "ㅀ" -> 'ㄹ'; else -> null }
            } else {
                var f = finalSound(raw)
                if (f in "ㄱㄷㅂ") {
                    if (next.lead == 'ㄴ' || next.lead == 'ㅁ') f = nasal(f)
                    else if (next.lead == 'ㄹ') { f = nasal(f); next.lead = 'ㄴ' }
                } else if ((f == 'ㅁ' || f == 'ㅇ') && next.lead == 'ㄹ') {
                    next.lead = 'ㄴ'
                } else if (f == 'ㄴ' && next.lead == 'ㄹ') {
                    f = 'ㄹ'
                } else if (f == 'ㄹ' && next.lead == 'ㄴ') {
                    next.lead = 'ㄹ'
                }
                cur.fin = f
            }
        }
        val sb = StringBuilder()
        for (i in syls.indices) {
            val s = syls[i]
            val lead = if (s.lead == 'ㄹ' && syls.getOrNull(i - 1)?.fin == 'ㄹ') "l" else LEAD_ROM[LEADS.indexOf(s.lead)]
            sb.append(lead).append(VOWEL_ROM[s.vowel]).append(finalLetters(s.fin))
        }
        return sb.toString()
    }

    private fun nasal(f: Char): Char = when (f) { 'ㄱ' -> 'ㅇ'; 'ㄷ' -> 'ㄴ'; else -> 'ㅁ' }

    // ---------- Kana ----------

    private fun isKana(c: Char) = c in 'ぁ'..'ゟ' || (c in '゠'..'ヿ' && c != '・')

    private val BASE: Map<Char, String> = buildMap {
        val rows = listOf(
            "あa", "いi", "うu", "えe", "おo",
            "かka", "きki", "くku", "けke", "こko",
            "さsa", "しshi", "すsu", "せse", "そso",
            "たta", "ちchi", "つtsu", "てte", "とto",
            "なna", "にni", "ぬnu", "ねne", "のno",
            "はha", "ひhi", "ふfu", "へhe", "ほho",
            "まma", "みmi", "むmu", "めme", "もmo",
            "やya", "ゆyu", "よyo",
            "らra", "りri", "るru", "れre", "ろro",
            "わwa", "ゐi", "ゑe", "をo", "んn",
            "がga", "ぎgi", "ぐgu", "げge", "ごgo",
            "ざza", "じji", "ずzu", "ぜze", "ぞzo",
            "だda", "ぢji", "づzu", "でde", "どdo",
            "ばba", "びbi", "ぶbu", "べbe", "ぼbo",
            "ぱpa", "ぴpi", "ぷpu", "ぺpe", "ぽpo",
            "ゔvu"
        )
        for (r in rows) put(r[0], r.substring(1))
    }
    private val SMALL_Y = mapOf('ゃ' to 'a', 'ゅ' to 'u', 'ょ' to 'o')
    private val SMALL_V = mapOf('ぁ' to 'a', 'ぃ' to 'i', 'ぅ' to 'u', 'ぇ' to 'e', 'ぉ' to 'o')
    private val SMALL_PREFIX = mapOf(
        'ふ' to "f", 'う' to "w", 'て' to "t", 'で' to "d", 'と' to "t", 'ど' to "d", 'し' to "sh", 'じ' to "j",
        'ち' to "ch", 'つ' to "ts", 'ゔ' to "v", 'い' to "y", 'く' to "kw", 'ぐ' to "gw"
    )

    private const val WO = "\u0000wo"
    private const val WA = "\u0000wa"

    private fun toHiragana(c: Char): Char =
        if (c in 'ァ'..'ヶ') (c.code - 0x60).toChar() else c

    private fun romanizeKana(run: String): String {
        val kana = run.map { toHiragana(it) }.toMutableList()
        // は di ujung potongan kana dibaca partikel "wa" (dipisah spasi); sapaan こんにちは/こんばんは menyatu.
        val endsWithHa = kana.lastOrNull() == 'は'
        val greeting = endsWithHa && (run.endsWith("にちは") || run.endsWith("ばんは"))
        if (greeting) kana[kana.lastIndex] = 'わ'
        // Tahap 1: pecah menjadi potongan romaji, penanda khusus untuk っ (geminasi), ん, dan ー.
        val pieces = ArrayList<String>()
        var i = 0
        while (i < kana.size) {
            val c = kana[i]
            val nextC = kana.getOrNull(i + 1)
            when {
                c == 'っ' -> { pieces.add("*"); i++ }
                c == 'ー' -> { pieces.add("-"); i++ }
                c == 'を' -> { pieces.add(WO); i++ }
                c == 'は' && i == kana.lastIndex -> { pieces.add(WA); i++ }
                c == 'ん' -> { pieces.add("n"); i++ }
                c == 'ゎ' -> { pieces.add("wa"); i++ }
                BASE.containsKey(c) && nextC != null && SMALL_Y.containsKey(nextC) -> {
                    val b = BASE.getValue(c)
                    val v = SMALL_Y.getValue(nextC)
                    pieces.add(
                        if (b.endsWith("shi") || b.endsWith("chi") || b == "ji") b.dropLast(1) + v
                        else b.dropLast(1) + "y" + v
                    )
                    i += 2
                }
                BASE.containsKey(c) && nextC != null && SMALL_V.containsKey(nextC) -> {
                    val prefix = SMALL_PREFIX[c]
                    pieces.add(if (prefix != null) prefix + SMALL_V.getValue(nextC) else BASE.getValue(c) + SMALL_V.getValue(nextC))
                    i += 2
                }
                BASE.containsKey(c) -> { pieces.add(BASE.getValue(c)); i++ }
                SMALL_Y.containsKey(c) -> { pieces.add("y" + SMALL_Y.getValue(c)); i++ }
                SMALL_V.containsKey(c) -> { pieces.add(SMALL_V.getValue(c).toString()); i++ }
                else -> { pieces.add(c.toString()); i++ }
            }
        }
        // Tahap 2: terapkan geminasi, apostrof setelah ん, dan pemanjangan vokal.
        val sb = StringBuilder()
        var geminate = false
        for ((idx, p) in pieces.withIndex()) {
            when (p) {
                "*" -> geminate = true
                "-" -> if (sb.isNotEmpty() && sb.last() in "aiueo") sb.append(sb.last())
                WA -> {
                    geminate = false
                    if (sb.isNotEmpty() && sb.last() != ' ') sb.append(' ')
                    sb.append("wa")
                }
                WO -> {
                    // を selalu partikel: dipisah dengan spasi agar romaji terbaca ("risou o").
                    geminate = false
                    if (sb.isNotEmpty() && sb.last() != ' ') sb.append(' ')
                    sb.append("wo")
                    if (idx != pieces.lastIndex) sb.append(' ')
                }
                "n" -> {
                    sb.append('n')
                    val nxt = pieces.getOrNull(idx + 1)
                    if (nxt != null && nxt.isNotEmpty() && (nxt[0] in "aiueoy")) sb.append('\'')
                }
                else -> {
                    if (geminate && p.isNotEmpty() && p[0] !in "aiueo") {
                        if (p.startsWith("ch")) sb.append('t') else sb.append(p[0])
                    }
                    geminate = false
                    sb.append(p)
                }
            }
        }
        return sb.toString()
    }

    private val PUNCTUATION: Map<Char, String> = mapOf(
        '、' to ", ", '。' to ". ", '・' to " ", '「' to "\"", '」' to "\"", '『' to "\"", '』' to "\"",
        '！' to "!", '？' to "?", '　' to " ", '〜' to "~", '～' to "~"
    )
}
