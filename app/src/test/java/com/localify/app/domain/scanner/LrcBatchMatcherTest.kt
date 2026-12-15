package com.localify.app.domain.scanner

import org.junit.Assert.assertEquals
import org.junit.Test

class LrcBatchMatcherTest {
    private fun song(id: String, base: String, title: String = base) = MatchSong(id, base.lowercase(), title)
    private fun lrc(name: String) = LrcEntry("content://x/$name", name)

    @Test fun exactBaseName_matches_ignoringCase() {
        val r = LrcBatchMatcher.match(listOf(lrc("Lagu Satu.LRC")), listOf(song("s1", "lagu satu")))
        assertEquals(listOf("s1"), r.matched.map { it.second })
    }

    @Test fun fallbackToTitle_whenBaseNameDiffers() {
        val r = LrcBatchMatcher.match(listOf(lrc("Judul Asli.lrc")), listOf(song("s1", "track01", title = "Judul Asli")))
        assertEquals(listOf("s1"), r.matched.map { it.second })
    }

    @Test fun baseNameBeatsTitle() {
        val songs = listOf(song("s1", "a", title = "b"), song("s2", "b", title = "zzz"))
        val r = LrcBatchMatcher.match(listOf(lrc("b.lrc")), songs)
        assertEquals(listOf("s2"), r.matched.map { it.second })
    }

    @Test fun twoSongsWithSameBaseName_isAmbiguous() {
        val r = LrcBatchMatcher.match(listOf(lrc("a.lrc")), listOf(song("s1", "a"), song("s2", "a")))
        assertEquals(1, r.ambiguous.size)
        assertEquals(0, r.matched.size)
    }

    @Test fun twoFilesForSameSong_secondIsAmbiguous() {
        val r = LrcBatchMatcher.match(listOf(lrc("a.lrc"), lrc("A.LRC")), listOf(song("s1", "a")))
        assertEquals(1, r.matched.size)
        assertEquals(1, r.ambiguous.size)
    }

    @Test fun noSong_isUnmatched() {
        val r = LrcBatchMatcher.match(listOf(lrc("tidak ada.lrc")), listOf(song("s1", "a")))
        assertEquals(1, r.unmatched.size)
    }

    @Test fun nonLrcFile_isUnmatched() {
        val r = LrcBatchMatcher.match(listOf(lrc("a.txt")), listOf(song("s1", "a")))
        assertEquals(1, r.unmatched.size)
    }

    @Test fun songWithoutBaseName_matchesOnlyByTitle() {
        val r = LrcBatchMatcher.match(listOf(lrc("Judul.lrc")), listOf(MatchSong("s1", "", "Judul")))
        assertEquals(listOf("s1"), r.matched.map { it.second })
    }

    @Test fun baseNameFromKey() {
        assertEquals("a b", LrcBatchMatcher.songBaseNameFromKey("primary|music/rock/a b.mp3"))
        assertEquals("a", LrcBatchMatcher.songBaseNameFromKey("primary|a.flac"))
        assertEquals("", LrcBatchMatcher.songBaseNameFromKey(null))
    }

    @Test fun baseNameOfFile() {
        assertEquals("lagu.v2", LrcBatchMatcher.baseNameOf("Lagu.v2.lrc"))
        assertEquals("tanpa", LrcBatchMatcher.baseNameOf("tanpa"))
    }
}
