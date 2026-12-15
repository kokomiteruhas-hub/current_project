package com.localify.app.feature.common

import androidx.compose.ui.graphics.Color
import com.localify.app.domain.lyrics.KaraokeState
import com.localify.app.domain.model.WordTiming
import org.junit.Assert.assertEquals
import org.junit.Test

class KaraokeTextTest {
    private val on = Color.White
    private val off = Color.Gray
    private val words = listOf(WordTiming(0, 100, "ab "), WordTiming(100, 200, "cdef"))

    /** Warna tiap karakter sesuai span, supaya tes tidak bergantung pada pemecahan span. */
    private fun colors(s: androidx.compose.ui.text.AnnotatedString): List<Color> =
        s.text.indices.map { i -> s.spanStyles.last { it.start <= i && i < it.end }.item.color }

    @Test fun textIsAlwaysSourceText() {
        for (st in listOf(KaraokeState(-1, 0f), KaraokeState(0, 0.4f), KaraokeState(1, 1f), KaraokeState(1, 0.5f))) {
            assertEquals("ab cdef", karaokeAnnotated(words, st, on, off).text)
        }
    }

    @Test fun jump_wordsUpToActiveAreOn() {
        val c = colors(karaokeAnnotated(words, KaraokeState(0, 1f), on, off))
        assertEquals(List(3) { on } + List(4) { off }, c)
        assertEquals(List(7) { off }, colors(karaokeAnnotated(words, KaraokeState(-1, 0f), on, off)))
    }

    @Test fun smooth_fillsLeftToRightInsideActiveWord() {
        val c = colors(karaokeAnnotated(words, KaraokeState(1, 0.5f), on, off))
        assertEquals(List(3) { on } + List(2) { on } + List(2) { off }, c)
        val edge = colors(karaokeAnnotated(words, KaraokeState(1, 0.375f), on, off))   // 1,5 karakter: 1 penuh, 1 setengah
        assertEquals(on, edge[3])
        assertEquals(androidx.compose.ui.graphics.lerp(off, on, 0.5f), edge[4])
        assertEquals(off, edge[5])
    }
}
