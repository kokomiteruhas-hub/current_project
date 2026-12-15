package com.localify.app.data.kanji

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

class KuromojiMorphTokenizerTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun zipOf(vararg entries: Pair<String, ByteArray>): File {
        val f = tmp.newFile("kamus.jar")
        ZipOutputStream(f.outputStream()).use { z ->
            for ((name, data) in entries) {
                z.putNextEntry(ZipEntry(name))
                z.write(data)
                z.closeEntry()
            }
        }
        return f
    }

    @Test fun resolver_mapsResourceNameToIpadicEntry() {
        val jar = zipOf("com/atilika/kuromoji/ipadic/tokenInfoDictionary.bin" to byteArrayOf(1, 2, 3))
        ZipFile(jar).use { zip ->
            val bytes = JarResourceResolver(zip).resolve("tokenInfoDictionary.bin").use { it.readBytes() }
            assertEquals(listOf<Byte>(1, 2, 3), bytes.toList())
        }
    }

    @Test fun resolver_missingEntryThrowsIoException() {
        val jar = zipOf("lain.txt" to byteArrayOf(1))
        ZipFile(jar).use { zip ->
            try {
                JarResourceResolver(zip).resolve("connectionCosts.bin")
                fail("seharusnya IOException")
            } catch (e: IOException) {
                assertTrue(e.message!!.contains("connectionCosts.bin"))
            }
        }
    }

    @Test fun load_rejectsJarThatIsNotADictionary() {
        val jar = zipOf("com/atilika/kuromoji/ipadic/tokenInfoDictionary.bin" to byteArrayOf(1, 2, 3))
        try {
            KuromojiMorphTokenizer.load(jar)
            fail("seharusnya gagal")
        } catch (e: Exception) {
            // IOException atau RuntimeException("Could not load dictionaries.") keduanya diterima.
        }
    }

    /** Uji nyata: hanya jalan bila LOCALIFY_KUROMOJI_JAR menunjuk ke kuromoji-ipadic-0.9.0.jar (tidak ada di repo). */
    @Test fun realDictionary_readsAndSegmentsLyrics() {
        val path = System.getenv("LOCALIFY_KUROMOJI_JAR")
        assumeTrue(path != null && File(path).isFile)
        val tk = KuromojiMorphTokenizer.load(File(path!!))
        val tokens = tk.tokenize("譲れない理想を追い求める者は")
        val joined = tokens.joinToString("|") { it.surface + "/" + it.readingKatakana + "/" + it.pos }
        assertTrue(joined, tokens.any { it.surface == "理想" && it.readingKatakana == "リソウ" && it.pos == "名詞" })
        assertTrue(joined, tokens.any { it.surface == "を" && it.readingKatakana == "ヲ" && it.pos == "助詞" })
        assertTrue(joined, tokens.any { it.surface == "は" && it.readingKatakana == "ハ" && it.pos == "助詞" })
        assertEquals("譲れない理想を追い求める者は", tokens.joinToString("") { it.surface })
        // Latin tidak punya bacaan.
        val latin = tk.tokenize("Against.")
        assertTrue(latin.all { it.readingKatakana == null })
    }
}
