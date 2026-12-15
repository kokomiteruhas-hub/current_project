package com.localify.app.domain.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KanjiReadingsTest {

    private fun kana(s: String) = KanjiReadings.toKana(s)
    private fun romaji(s: String) = Romanizer.romanize(s, KanjiReadings)

    @Test fun words_matchLongestFirst() {
        assertEquals("りそう", kana("理想"))
        assertEquals("おもいで", kana("思い出"))
        assertEquals("ときどき", kana("時々"))
    }

    @Test fun singleKanji_usesKunStemBeforeOkurigana() {
        assertEquals("つよく", kana("強く"))
        assertEquals("ゆずれない", kana("譲れない"))
        assertEquals("ねがい", kana("願い"))
    }

    @Test fun adjacentUnlistedKanji_useOnReading() {
        assertEquals("あいじょう", kana("愛情"))
    }

    @Test fun unknownKanji_isKeptAsIs() {
        assertEquals("龍と", kana("龍と"))
    }

    @Test fun nonKanjiText_isUntouched() {
        assertEquals("So I guess がんばれ 123", kana("So I guess がんばれ 123"))
    }

    @Test fun spaceIsInsertedBeforeKanjiThatFollowsKana() {
        assertEquals("ゆずれない りそう を", kana("譲れない理想を"))
        // Kanji yang langsung mengikuti kanji (gabungan) tidak dipisah.
        assertEquals("あいじょう", kana("愛情"))
    }

    // Baris dari lagu uji pengguna ("Against."): hasil romaji perkiraan, bukan bacaan resmi.
    @Test fun lyricsSample_lines() {
        assertEquals("yuzurenai risou wo", romaji("譲れない理想を"))
        assertEquals("oimotomerumono wa", romaji("追い求めるものは"))
        assertEquals("kodoku ga niau", romaji("孤独が似合う"))
        assertEquals("kimi to deawanakereba", romaji("君と出会わなければ"))
        assertEquals("negainotameni", romaji("願いのために"))
        assertEquals("omoi wo furiharatte", romaji("想いを振り払って"))
        assertEquals("nareaiyorimo", romaji("慣れ合いよりも"))
        assertEquals("kizutsuku unmei demo", romaji("傷つく運命でも"))
        assertEquals("kitto todoku tokimade", romaji("きっと届く時まで"))
    }

    @Test fun particlesAfterKanjiAreSeparated_andHaBecomesWa() {
        assertEquals("mirai wa onajinanoni", romaji("未来は同じなのに"))
        // Batas diketahui: は sesudah okurigana (出会い+は) tidak dikenali sebagai partikel, tetap "ha".
        assertEquals("deaihaitsumo Ironic", romaji("出会いはいつも Ironic"))
        assertEquals("futari no Story", romaji("二人のStory"))
        assertEquals("kokoro Fearless", romaji("心Fearless"))
    }

    @Test fun okuriganaStartingWithParticleLetterIsNotSplit() {
        assertEquals("あがる", kana("上がる"))
        assertEquals("しにたい", kana("死にたい"))
    }

    @Test fun readingDependsOnFollowingKana() {
        assertEquals("ugokidasu", romaji("動き出す"))
        assertEquals("dasu", romaji("出す"))
        assertEquals("setsunaihodo", romaji("切ないほど"))
        assertEquals("kiru", romaji("切る"))
        assertEquals("okonau", romaji("行う"))
        assertEquals("iku", romaji("行く"))
        assertEquals("daita", romaji("抱いた"))
    }

    @Test fun lyricsSample_moreLines() {
        assertEquals("kodoku ga niau", romaji("孤独が似合う"))
        assertEquals("osaekomu risei", romaji("抑えこむ理性"))
        assertEquals("heikousen de…", romaji("平行線で…"))
        assertEquals("semegiau youna kankei de", romaji("せめぎ合う様な関係で"))
        assertEquals("furikaerazunisou Against.", romaji("振り返らずにそう Against."))
    }

    @Test fun dictionaryIsNotEmptyAndRomanizerWorksWithoutIt() {
        assertTrue(kana("世界").isNotEmpty())
        assertEquals("世界", Romanizer.romanize("世界"))
    }
}
