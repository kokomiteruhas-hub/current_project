package com.localify.app.domain.lyrics

import org.junit.Assert.assertEquals
import org.junit.Test

class RomanizerTest {

    private fun r(s: String) = Romanizer.romanize(s)

    // ---- Korea ----
    @Test fun korean_basic() {
        assertEquals("saranghae", r("사랑해"))
        assertEquals("annyeonghaseyo", r("안녕하세요"))
        assertEquals("hanguk", r("한국"))
        assertEquals("naneun", r("나는"))
        assertEquals("jip", r("집"))
        assertEquals("dal", r("달"))
    }

    @Test fun korean_liaison() {
        assertEquals("sarangeul", r("사랑을"))
        assertEquals("hangugeo", r("한국어"))
        assertEquals("isseoyo", r("있어요"))
        assertEquals("ilgeo", r("읽어"))
        assertEquals("gapsi", r("값이"))
        assertEquals("ara", r("알아"))
        assertEquals("naje", r("낮에"))
    }

    @Test fun korean_hieutIsSilentBeforeVowel() {
        assertEquals("joa", r("좋아"))
        assertEquals("mani", r("많이"))
    }

    @Test fun korean_nasalizationAndLateral() {
        assertEquals("gamsahamnida", r("감사합니다"))
        assertEquals("meongneun", r("먹는"))
        assertEquals("gungmul", r("국물"))
        assertEquals("dongnip", r("독립"))
        assertEquals("silla", r("신라"))
    }

    @Test fun korean_palatalizationAndAspiration() {
        assertEquals("gachi", r("같이"))
        assertEquals("guji", r("굳이"))
        assertEquals("jota", r("좋다"))
        assertEquals("joko", r("좋고"))
    }

    @Test fun korean_tensificationIsNotMarked() {
        assertEquals("hakgyo", r("학교"))
    }

    // ---- Jepang ----
    @Test fun kana_basic() {
        assertEquals("arigatou", r("ありがとう"))
        assertEquals("sakura", r("さくら"))
        assertEquals("katakana", r("カタカナ"))
        assertEquals("konnichiwa", r("こんにちは"))
    }

    @Test fun kana_combinations() {
        assertEquals("kyou", r("きょう"))
        assertEquals("shashin", r("しゃしん"))
        assertEquals("cha", r("ちゃ"))
        assertEquals("ja", r("じゃ"))
        assertEquals("ryokou", r("りょこう"))
    }

    @Test fun kana_smallTsuDoublesConsonant() {
        assertEquals("gakkou", r("がっこう"))
        assertEquals("matcha", r("まっちゃ"))
        assertEquals("ippai", r("いっぱい"))
        assertEquals("zasshi", r("ざっし"))
    }

    @Test fun kana_nBeforeVowelGetsApostrophe() {
        assertEquals("shin'ai", r("しんあい"))
        assertEquals("kin'youbi", r("きんようび"))
        assertEquals("hon", r("ほん"))
    }

    @Test fun kana_woParticleIsSeparated() {
        assertEquals("watashi wo miru", r("わたしをみる"))
        assertEquals("hoshi wo", r("ほしを"))
        assertEquals("wo", r("を"))
    }

    @Test fun kana_longVowelMarkAndForeignSounds() {
        assertEquals("koohii", r("コーヒー"))
        assertEquals("paatii", r("パーティー"))
        assertEquals("fan", r("ファン"))
        assertEquals("vaiorin", r("ヴァイオリン"))
        assertEquals("sheku", r("シェク"))
    }

    // ---- Campuran dan tepi ----
    @Test fun latinAndNumbersAreKept() {
        assertEquals("So I guess tsuyoku 123", r("So I guess つよく 123"))
    }

    @Test fun kanjiIsLeftAsIs() {
        assertEquals("kimi to 出会u", r("きみ と 出会う"))
        assertEquals("譲renai", r("譲れない"))
    }

    @Test fun punctuationIsMapped() {
        assertEquals("ai, ai.", r("あい、あい。"))
    }

    @Test fun emptyAndBlank() {
        assertEquals("", r(""))
        assertEquals("  ", r("  "))
    }
}
