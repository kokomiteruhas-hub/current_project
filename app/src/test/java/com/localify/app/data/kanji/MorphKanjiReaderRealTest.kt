package com.localify.app.data.kanji

import com.localify.app.domain.lyrics.MorphKanjiReader
import com.localify.app.domain.lyrics.Romanizer
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/** Uji nyata dengan kamus asli; hanya jalan bila LOCALIFY_KUROMOJI_JAR menunjuk ke kuromoji-ipadic-0.9.0.jar. */
class MorphKanjiReaderRealTest {
    private fun reader(): MorphKanjiReader {
        val path = System.getenv("LOCALIFY_KUROMOJI_JAR")
        assumeTrue(path != null && File(path).isFile)
        return MorphKanjiReader(KuromojiMorphTokenizer.load(File(path!!)))
    }

    private fun r(line: String) = Romanizer.romanize(line, reader())

    @Test fun lyricsLines() {
        val rd = reader()
        fun rom(s: String) = Romanizer.romanize(s, rd)
        assertEquals("yuzurenai risou wo", rom("譲れない理想を"))
        assertEquals("kodoku ga niau", rom("孤独が似合う"))
        assertEquals("kimi to deawanakereba", rom("キミと出会わなければ"))
        assertEquals("mirai wa onajinanoni", rom("たどり着きたい未来は同じなのに").substringAfter("tadoritsukitai "))
        assertEquals("futari no Story", rom("二人のStory").trim())
    }

    /** Karaoke + Romaji: waktu per kata dipetakan ke romaji dengan kamus lengkap; gabungan kata harus sama dengan romaji utuh. */
    @Test fun romajiWords_followWholeLineRomaji_forLyricLines() {
        val rd = reader()
        val rom: (String) -> String = { Romanizer.romanize(it, rd) }
        val lines = listOf(
            "譲れない理想を", "孤独が似合う", "キミと出会わなければ", "想いを振り払って", "傷つく運命でも",
            "二人のStory 切ないほど", "未来は同じなのに", "心Fearless 誇らせ Change the world"
        )
        for (line in lines) {
            val words = com.localify.app.domain.lyrics.EstimatedWords.estimate(line, 0L, 6_000L)!!
            val mapped = com.localify.app.domain.lyrics.RomajiWords.map(words, rom)!!
            val whole = words.joinToString("") { it.text }
            assertEquals(line, rom(whole).trimStart(), mapped.joinToString("") { it.text })
            org.junit.Assert.assertTrue("$line: hanya ${mapped.size} kata", mapped.size >= 2)
            val starts = mapped.map { it.startMs }
            assertEquals(line, starts.sorted(), starts)
        }
    }
}
