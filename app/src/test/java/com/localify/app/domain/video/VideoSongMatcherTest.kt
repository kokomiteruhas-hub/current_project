package com.localify.app.domain.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoSongMatcherTest {
    private val songs = listOf(
        SongCandidate("k1", "Hikari no Torikago", "Ten", 200_000),
        SongCandidate("k2", "Other Song", "Ten", 200_000),
        SongCandidate("k3", "Hikari no Torikago", "Cover", 260_000)
    )

    @Test fun normalizeStripsNoise() {
        assertEquals("hikari no torikago", VideoSongMatcher.normalize("Hikari no Torikago (Official Video) [HD].mp4"))
    }

    @Test fun exactTitleAndDuration_matches() {
        assertEquals("k1", VideoSongMatcher.suggest("Hikari no Torikago.mp4", 201_000, songs)?.key)
    }

    @Test fun durationFarOff_rejected() {
        assertNull(VideoSongMatcher.suggest("Hikari no Torikago", 400_000, songs))
    }

    @Test fun artistDashTitle_matches() {
        assertEquals("k1", VideoSongMatcher.suggest("Ten - Hikari no Torikago [Official MV]", 200_500, songs)?.key)
    }

    @Test fun unknownDuration_stillMatchesByTitle() {
        assertEquals("k1", VideoSongMatcher.suggest("hikari no torikago", 0, songs)?.key)
    }

    @Test fun excludedKeysSkipped() {
        assertEquals("k3", VideoSongMatcher.suggest("Hikari no Torikago", 0, songs, setOf("k1"))?.key)
    }

    @Test fun siteDomainPrefixIsIgnored() {
        assertEquals("k1", VideoSongMatcher.suggest("y2mate.com - Hikari no Torikago", 200_000, songs)?.key)
    }

    @Test fun containedTitle_needsMatchingDuration() {
        assertEquals("k1", VideoSongMatcher.suggest("Hikari no Torikago TV size ending theme", 200_500, songs)?.key)
        assertNull(VideoSongMatcher.suggest("Hikari no Torikago TV size ending theme", 0, songs))
        assertNull(VideoSongMatcher.suggest("Hikari no Torikago TV size ending theme", 300_000, songs))
    }

    @Test fun wordsLikeToOrCoAreNotTreatedAsSites() {
        assertEquals("hikari no torikago", VideoSongMatcher.normalize("Hikari no Torikago"))
        assertEquals("kimi to boku", VideoSongMatcher.normalize("Kimi to Boku"))
        assertEquals("judul lagu", VideoSongMatcher.normalize("y2mate.com - Judul Lagu"))
    }

    @Test fun unrelated_noSuggestion() {
        assertNull(VideoSongMatcher.suggest("Holiday vlog", 200_000, songs))
        assertNull(VideoSongMatcher.suggest("", 0, songs))
    }

    @Test fun lyricsToCues_endsAtNextLine_andCapsLast() {
        val cues = LyricsCues.fromLrc("[00:01.00]Satu\n[00:03.00]Dua\n[00:20.00]Tiga")
        assertEquals(3, cues.size)
        assertEquals(SubtitleCue(1000, 3000, "Satu"), cues[0])
        assertEquals(3000L + LyricsCues.MAX_LINE_MS, cues[1].endMs)
        assertEquals(20_000L + LyricsCues.MAX_LINE_MS, cues[2].endMs)
    }

    @Test fun unsyncedLyrics_noCues() {
        assertTrue(LyricsCues.fromLrc("hanya teks\ntanpa waktu").isEmpty())
    }
}
