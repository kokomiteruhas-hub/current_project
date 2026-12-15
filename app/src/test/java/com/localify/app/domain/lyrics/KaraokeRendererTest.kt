package com.localify.app.domain.lyrics

import com.localify.app.domain.model.WordTiming
import org.junit.Assert.assertEquals
import org.junit.Test

class KaraokeRendererTest {
    private val words = listOf(WordTiming(1000, 1400, "ab "), WordTiming(1400, 2000, "cd"))
    private val noEnd = listOf(WordTiming(1000, null, "ab "), WordTiming(1400, null, "cd"))

    @Test fun fromStored_defaultsToJump() {
        assertEquals(KaraokeRenderer.JUMP, KaraokeRenderer.fromStored(null))
        assertEquals(KaraokeRenderer.JUMP, KaraokeRenderer.fromStored("x"))
        assertEquals(KaraokeRenderer.SMOOTH, KaraokeRenderer.fromStored("smooth"))
    }

    @Test fun jump_matchesOldActiveWordIndex_withFullFraction() {
        for (p in listOf(0L, 999, 1000, 1200, 1400, 1999, 5000)) {
            val s = KaraokeFill.state(words, p, KaraokeRenderer.JUMP)
            assertEquals(LyricsKaraoke.activeWordIndex(words, p), s.active)
            assertEquals(if (s.active < 0) 0f else 1f, s.fraction, 0f)
        }
    }

    @Test fun smooth_progressAcrossWord_andBounds() {
        assertEquals(KaraokeState(-1, 0f), KaraokeFill.state(words, 999, KaraokeRenderer.SMOOTH))
        assertEquals(0f, KaraokeFill.state(words, 1000, KaraokeRenderer.SMOOTH).fraction, 1e-6f)
        assertEquals(0.5f, KaraokeFill.state(words, 1200, KaraokeRenderer.SMOOTH).fraction, 1e-6f)
        // Tepat saat kata berikutnya dimulai: kata baru aktif dengan fraksi 0, bukan sisa kata lama.
        assertEquals(KaraokeState(1, 0f), KaraokeFill.state(words, 1400, KaraokeRenderer.SMOOTH))
        assertEquals(KaraokeState(1, 1f), KaraokeFill.state(words, 2000, KaraokeRenderer.SMOOTH))
        assertEquals(KaraokeState(1, 1f), KaraokeFill.state(words, 9000, KaraokeRenderer.SMOOTH))
    }

    @Test fun smooth_endCappedByNextStart() {
        val w = listOf(WordTiming(1000, 3000, "a"), WordTiming(1500, 2000, "b"))
        assertEquals(KaraokeState(0, 0.8f), KaraokeFill.state(w, 1400, KaraokeRenderer.SMOOTH).let { KaraokeState(it.active, Math.round(it.fraction * 10) / 10f) })
        assertEquals(1, KaraokeFill.state(w, 1500, KaraokeRenderer.SMOOTH).active)
    }

    @Test fun smooth_realEndIsPreferred_overNextStart() {
        val w = listOf(WordTiming(1000, 1200, "a"), WordTiming(1400, null, "b"))
        assertEquals(1f, KaraokeFill.state(w, 1200, KaraokeRenderer.SMOOTH).fraction, 1e-6f)   // asli 1200, bukan 1400
        assertEquals(0.5f, KaraokeFill.state(w, 1100, KaraokeRenderer.SMOOTH).fraction, 1e-6f)
    }

    @Test fun smooth_missingEnd_usesNextWordStart_andSourceUntouched() {
        val before = noEnd.map { it.copy() }
        assertEquals(KaraokeState(0, 0.25f), KaraokeFill.state(noEnd, 1100, KaraokeRenderer.SMOOTH))
        assertEquals(KaraokeState(0, 0.5f), KaraokeFill.state(noEnd, 1200, KaraokeRenderer.SMOOTH))
        assertEquals(before, noEnd)                      // WordTiming sumber tidak berubah
        assertEquals(null, noEnd[0].endMs)
    }

    @Test fun smooth_lastWordWithoutEnd_isJump() {
        assertEquals(KaraokeState(1, 1f), KaraokeFill.state(noEnd, 1500, KaraokeRenderer.SMOOTH))
    }

    @Test fun smooth_invalidOrUnorderedNext_isJump() {
        val same = listOf(WordTiming(1000, null, "a"), WordTiming(1000, null, "b"))
        assertEquals(KaraokeState(1, 1f), KaraokeFill.state(same, 1100, KaraokeRenderer.SMOOTH))   // sama: kata kedua aktif, terakhir -> JUMP
        val back = listOf(WordTiming(1000, null, "a"), WordTiming(900, null, "b"))
        assertEquals(KaraokeState(1, 1f), KaraokeFill.state(back, 1100, KaraokeRenderer.SMOOTH))   // tidak berurutan: kata aktif terakhir -> JUMP
        val far = listOf(WordTiming(1000, null, "a"), WordTiming(1000 + KaraokeFill.MAX_ESTIMATE_MS + 1, null, "b"))
        assertEquals(KaraokeState(0, 1f), KaraokeFill.state(far, 2000, KaraokeRenderer.SMOOTH))     // jeda terlalu panjang
    }

    @Test fun smooth_withInvalidEnd_fallsBackToJump() {
        val bad = listOf(WordTiming(1000, 1000, "a"), WordTiming(1200, 900, "b"))
        assertEquals(KaraokeState(0, 1f), KaraokeFill.state(bad, 1100, KaraokeRenderer.SMOOTH))
        assertEquals(KaraokeState(1, 1f), KaraokeFill.state(bad, 1300, KaraokeRenderer.SMOOTH))
    }

    @Test fun emptyWords_noActive() {
        assertEquals(KaraokeState(-1, 0f), KaraokeFill.state(emptyList(), 1000, KaraokeRenderer.SMOOTH))
    }
}
