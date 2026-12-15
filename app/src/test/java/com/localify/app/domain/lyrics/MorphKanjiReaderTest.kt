package com.localify.app.domain.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MorphKanjiReaderTest {

    private fun t(surface: String, reading: String?, pos: String, pos2: String = "") =
        MorphToken(surface, reading, pos, pos2)

    /** Tokenizer tiruan: mengembalikan token yang sudah disiapkan; mencatat teks masukan. */
    private class Scripted(private val tokens: List<MorphToken>) : MorphTokenizer {
        var lastInput: String? = null
        override fun tokenize(text: String): List<MorphToken> {
            lastInput = text
            return tokens
        }
    }

    private fun kana(tokens: List<MorphToken>, input: String = "x"): String =
        MorphKanjiReader(Scripted(tokens)).toKana(input)

    private fun romaji(tokens: List<MorphToken>, input: String = "x"): String =
        Romanizer.romanize(input, MorphKanjiReader(Scripted(tokens)))

    @Test fun particlesAreSeparatedFromNouns_andWoIsWo() {
        val tokens = listOf(
            t("譲れ", "ユズレ", "動詞", "自立"), t("ない", "ナイ", "助動詞"),
            t("理想", "リソウ", "名詞"), t("を", "ヲ", "助詞", "格助詞")
        )
        assertEquals("ゆずれない りそう を", kana(tokens))
        assertEquals("yuzurenai risou wo", romaji(tokens))
    }

    @Test fun haAndHeParticlesBecomeWaAndE() {
        val tokens = listOf(
            t("未来", "ミライ", "名詞"), t("は", "ハ", "助詞", "係助詞"),
            t("海", "ウミ", "名詞"), t("へ", "ヘ", "助詞", "格助詞")
        )
        assertEquals("みらい わ うみ え", kana(tokens))
    }

    @Test fun haInsideAWordStaysHa() {
        // 'は' bukan partikel (mis. bagian kata kerja) tidak diubah menjadi wa.
        val tokens = listOf(t("払う", "ハラウ", "動詞", "自立"), t("は", "ハ", "名詞", "一般"))
        assertEquals("はらう は", kana(tokens))
    }

    @Test fun auxiliariesAndConjunctiveParticlesAttachToPrevious() {
        val tokens = listOf(
            t("振り払っ", "フリハラッ", "動詞", "自立"), t("て", "テ", "助詞", "接続助詞"),
            t("傷つい", "キズツイ", "動詞", "自立"), t("た", "タ", "助動詞")
        )
        assertEquals("ふりはらって きずついた", kana(tokens))
    }

    @Test fun suffixAndNonIndependentVerbAttach() {
        val tokens = listOf(
            t("見", "ミ", "動詞", "自立"), t("て", "テ", "助詞", "接続助詞"), t("いる", "イル", "動詞", "非自立"),
            t("私", "ワタシ", "名詞", "代名詞"), t("たち", "タチ", "名詞", "接尾")
        )
        assertEquals("みている わたしたち", kana(tokens))
    }

    @Test fun parallelParticleAndTteAttach_soStaysSeparate() {
        val tokens = listOf(
            t("逃げ", "ニゲ", "動詞", "自立"), t("たり", "タリ", "助詞", "並立助詞"), t("し", "シ", "動詞", "自立"),
            t("ない", "ナイ", "助動詞"), t("そう", "ソウ", "名詞", "接尾"),
            t("傷つい", "キズツイ", "動詞", "自立"), t("た", "タ", "助動詞"), t("って", "ッテ", "助詞", "格助詞")
        )
        assertEquals("にげたり しない そう きずついたって", kana(tokens))
    }

    @Test fun symbolWithReadingGetsNoSpace() {
        val tokens = listOf(t("平行線", "ヘイコウセン", "名詞"), t("で", "デ", "助詞", "格助詞"), t("…", "…", "記号"))
        assertEquals("へいこうせん で…", kana(tokens))
    }

    @Test fun latinIsSeparatedFromJapanese_punctuationIsNot() {
        val tokens = listOf(
            t("心", "ココロ", "名詞"), t("Fearless", null, "名詞"),
            t(" ", null, "記号"), t("強く", "ツヨク", "形容詞"), t("…", null, "記号")
        )
        assertEquals("こころ Fearless つよく…", kana(tokens))
    }

    @Test fun blankTokensArePassedThrough() {
        val tokens = listOf(t("傷つく", "キズツク", "動詞"), t(" ", null, "記号"), t("運命", "ウンメイ", "名詞"))
        assertEquals("きずつく うんめい", kana(tokens))
    }

    @Test fun katakanaReadingBecomesHiragana_includingSmallKanaAndLongMark() {
        val tokens = listOf(t("コーヒー", "コーヒー", "名詞"), t("きっと", "キット", "副詞"))
        assertEquals("こーひー きっと", kana(tokens))
    }

    @Test fun wordsThatAreMisreadAreSubstitutedBeforeTokenizing() {
        val tok = Scripted(listOf(t("ふたり", "フタリ", "名詞")))
        MorphKanjiReader(tok).toKana("二人のStory")
        assertEquals("ふたりのStory", tok.lastInput)
    }

    @Test fun tokenizerFailureFallsBackToSmallDictionary() {
        val failing = MorphTokenizer { throw IllegalStateException("kamus rusak") }
        assertEquals(KanjiReadings.toKana("強く"), MorphKanjiReader(failing).toKana("強く"))
    }

    @Test fun unknownKanjiTokenUsesFallbackForThatToken() {
        val tokens = listOf(t("強", null, "名詞"), t("く", "ク", "助動詞"))
        val out = kana(tokens)
        assertTrue(out, out.startsWith("つよ"))
    }
}
