package com.localify.app.domain.lyrics

/** Rata teks lirik pada layar Now Playing (berlaku untuk semua lagu). */
enum class LyricsAlign(val stored: String) {
    START("start"),
    CENTER("center"),
    END("end");

    companion object {
        /** Nilai tersimpan kosong atau tidak dikenal -> tengah (tampilan bawaan). */
        fun fromStored(value: String?): LyricsAlign = values().firstOrNull { it.stored == value } ?: CENTER
    }
}

/** Hitungan waktu tampilan lirik. Hanya memengaruhi tampilan; teks LRC tidak pernah diubah. */
object LyricsTiming {
    const val MAX_OFFSET_MS = 30_000L
    const val STEP_FINE_MS = 100L
    const val STEP_COARSE_MS = 500L

    fun clampOffset(ms: Long): Long = ms.coerceIn(-MAX_OFFSET_MS, MAX_OFFSET_MS)

    fun parseOffset(stored: String?): Long = clampOffset(stored?.toLongOrNull() ?: 0L)

    /** Posisi untuk mencari baris aktif. Offset positif = lirik muncul lebih lambat. */
    fun effectivePosition(positionMs: Long, offsetMs: Long): Long = positionMs - offsetMs

    /** Tujuan seek saat baris diketuk, supaya cocok dengan saat baris itu tampil. */
    fun seekTarget(lineTimeMs: Long, offsetMs: Long): Long = (lineTimeMs + offsetMs).coerceAtLeast(0L)

    fun formatOffset(ms: Long): String {
        if (ms == 0L) return "0 dtk"
        val sign = if (ms > 0) "+" else "-"
        val a = kotlin.math.abs(ms)
        return sign + (a / 1000) + "," + ((a % 1000) / 100) + " dtk"
    }
}

/** Mode tampilan lirik. Kedua mode memakai data lirik yang sama; mengganti mode tidak mengubah lirik atau timestamp. */
enum class LyricsMode(val stored: String) {
    NORMAL("normal"),
    KARAOKE("karaoke");

    companion object {
        /** Nilai tersimpan kosong atau tidak dikenal -> Biasa (tampilan bawaan). */
        fun fromStored(value: String?): LyricsMode = values().firstOrNull { it.stored == value } ?: NORMAL
    }
}

/** Aturan Karaoke (sorotan per kata). Murni dan dapat dites tanpa UI. */
object LyricsKaraoke {
    /** Ada waktu per kata sungguhan (dari AI atau .lrc enhanced): tersinkron dan ada baris dengan kata bertanda waktu. */
    fun isAvailable(doc: com.localify.app.domain.model.LyricsDocument?): Boolean =
        doc != null && doc.isSynced && doc.hasWordTiming

    /** Karaoke dapat dipilih untuk lirik tersinkron apa pun; tanpa waktu per kata dipakai perkiraan ([EstimatedWords]). */
    fun canUse(doc: com.localify.app.domain.model.LyricsDocument?): Boolean =
        doc != null && doc.isSynced && doc.lines.isNotEmpty()

    /** Indeks kata aktif: kata terakhir dengan waktu <= [effectivePositionMs]; -1 bila belum ada yang dimulai. */
    fun activeWordIndex(words: List<com.localify.app.domain.model.WordTiming>, effectivePositionMs: Long): Int {
        var result = -1
        for (i in words.indices) {
            if (words[i].startMs <= effectivePositionMs) result = i else break
        }
        return result
    }
}


/**
 * Waktu per kata PERKIRAAN untuk lirik yang hanya punya waktu per baris (mis. .lrc biasa). Waktu baris dibagi
 * menurut bobot bunyi, jadi tetap tebakan: kata yang ditahan lama atau jeda di tengah baris akan meleset.
 *
 * Bobot: kana 1 (kana kecil menyatu dengan kana sebelumnya), kanji 2, hangul 1, kata Latin = jumlah suku kata,
 * tanda baca 0 (menempel ke unit sebelumnya), spasi di tengah baris menambah jeda kecil, dan unit terakhir
 * diberi bobot tambahan karena akhir baris sering ditahan.
 */
object EstimatedWords {
    /** Panjang maksimum yang dibagi ke satu baris, agar jeda instrumental sesudah baris tidak ikut tersorot. */
    const val MAX_SPAN_MS = 7_000L
    /** Panjang baris terakhir (tanpa baris berikutnya). */
    const val LAST_LINE_SPAN_MS = 4_000L
    /** Bagian akhir rentang yang dibiarkan kosong (jeda napas) sebelum baris berikutnya. */
    private const val ACTIVE_FRACTION = 0.9
    private const val SPACE_PAUSE = 0.5
    private const val LAST_UNIT_EXTRA = 1.0

    fun estimate(text: String, startMs: Long, nextStartMs: Long?): List<com.localify.app.domain.model.WordTiming>? {
        val units = split(text)
        if (units.isEmpty()) return null
        val gap = if (nextStartMs == null) LAST_LINE_SPAN_MS else nextStartMs - startMs
        if (gap <= 0L) return null
        val span = (gap.coerceAtMost(MAX_SPAN_MS) * ACTIVE_FRACTION).toLong()
        val weights = units.mapIndexed { i, u -> u.weight + if (i == units.lastIndex) LAST_UNIT_EXTRA else 0.0 }
        val total = weights.sum()
        var cumulative = 0.0
        val result = ArrayList<com.localify.app.domain.model.WordTiming>(units.size)
        for (i in units.indices) {
            val start = startMs + (span * cumulative / total).toLong()
            cumulative += weights[i]
            val end = if (i == units.lastIndex) startMs + span else null
            result += com.localify.app.domain.model.WordTiming(start, end, units[i].text)
        }
        return result
    }

    internal class Unit(var text: String, var weight: Double)

    private fun isHiraKata(c: Char) = c in '぀'..'ヿ'
    private fun isKanji(c: Char) = c in '一'..'鿿'
    private fun isHangul(c: Char) = c in '가'..'힯'
    private fun isSmallKana(c: Char) = c in "ゃゅょぁぃぅぇぉゎャュョァィゥェォヮ"
    private fun isPunctuation(c: Char) = !c.isLetterOrDigit() && !c.isWhitespace()

    private fun syllables(word: String): Double {
        var groups = 0
        var inVowel = false
        for (ch in word.lowercase()) {
            val vowel = ch in "aeiouy"
            if (vowel && !inVowel) groups++
            inVowel = vowel
        }
        return groups.coerceAtLeast(1).toDouble()
    }

    /**
     * Kata Latin dipisah spasi (spasi ikut ke awal kata berikutnya); kana, kanji, dan hangul per karakter dengan
     * aturan di atas. Spasi di tengah baris menambah jeda pada unit sebelumnya.
     */
    internal fun split(text: String): List<Unit> {
        val units = ArrayList<Unit>()
        val latin = StringBuilder()
        var pendingSpace = false
        fun flushLatin() {
            if (latin.isNotEmpty()) {
                val w = latin.toString()
                units += Unit(w, syllables(w))
                latin.setLength(0)
            }
        }
        fun addUnit(s: String, weight: Double) {
            units += Unit((if (pendingSpace) " " else "") + s, weight)
            pendingSpace = false
        }
        for (c in text) {
            when {
                c.isWhitespace() -> {
                    flushLatin()
                    if (units.isNotEmpty()) units.last().weight += SPACE_PAUSE
                    pendingSpace = true
                }
                isSmallKana(c) && units.isNotEmpty() && latin.isEmpty() -> units.last().text += c
                isKanji(c) -> { flushLatin(); addUnit(c.toString(), 2.0) }
                isHiraKata(c) || isHangul(c) -> { flushLatin(); addUnit(c.toString(), 1.0) }
                isPunctuation(c) -> {
                    // Tanda baca menempel ke unit sebelumnya (atau ke kata Latin yang sedang disusun) tanpa bobot.
                    if (latin.isNotEmpty()) latin.append(c)
                    else if (units.isNotEmpty()) units.last().text += c
                    else latin.append(c)
                }
                else -> {
                    if (latin.isEmpty() && pendingSpace) { latin.append(' '); pendingSpace = false }
                    latin.append(c)
                }
            }
        }
        flushLatin()
        if (units.isNotEmpty()) units[0].text = units[0].text.trimStart()
        return units
    }
}
