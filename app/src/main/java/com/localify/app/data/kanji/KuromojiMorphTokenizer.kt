package com.localify.app.data.kanji

import com.atilika.kuromoji.TokenBase
import com.atilika.kuromoji.TokenizerBase
import com.atilika.kuromoji.viterbi.TokenFactory
import com.atilika.kuromoji.viterbi.ViterbiNode
import com.atilika.kuromoji.dict.Dictionary
import com.atilika.kuromoji.util.ResourceResolver
import com.localify.app.domain.lyrics.MorphToken
import com.localify.app.domain.lyrics.MorphTokenizer
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.zip.ZipFile

/**
 * Membaca data kamus langsung dari berkas jar yang diimpor pengguna (kuromoji-ipadic-0.9.0.jar), tanpa mengekstrak.
 * Nama sumber yang diminta Kuromoji (mis. "tokenInfoDictionary.bin") dipetakan ke entri jar di [prefix].
 */
class JarResourceResolver(
    private val zip: ZipFile,
    private val prefix: String = IPADIC_PREFIX
) : ResourceResolver {
    @Throws(IOException::class)
    override fun resolve(resourceName: String): InputStream {
        val entry = zip.getEntry(prefix + resourceName)
            ?: throw IOException("Sumber kamus tidak ditemukan di jar: " + resourceName)
        return zip.getInputStream(entry)
    }

    companion object {
        const val IPADIC_PREFIX = "com/atilika/kuromoji/ipadic/"
    }
}

/** Token mentah Kuromoji; fitur diambil lewat getAllFeaturesArray (indeks ipadic: 0 = jenis kata, 7 = bacaan). */
private class RawToken(
    wordId: Int,
    surface: String,
    type: ViterbiNode.Type,
    position: Int,
    dictionary: Dictionary
) : TokenBase(wordId, surface, type, position, dictionary)

private class IpadicTokenizer private constructor(builder: Builder) : TokenizerBase() {
    init {
        configure(builder)
    }

    fun tokens(text: String): List<TokenBase> = createTokenList<TokenBase>(text)

    class Builder(resolverIn: ResourceResolver) : TokenizerBase.Builder() {
        init {
            totalFeatures = TOTAL_FEATURES
            readingFeature = READING_FEATURE
            partOfSpeechFeature = PART_OF_SPEECH_FEATURE
            resolver = resolverIn
            // Sama dengan bawaan kuromoji-ipadic (hanya dipakai pada mode SEARCH/EXTENDED).
            penalties = listOf(2, 3000, 7, 1700)
            tokenFactory = TokenFactory<RawToken> { wordId, surface, type, position, dictionary ->
                RawToken(wordId, surface, type, position, dictionary)
            }
        }

        @Suppress("UNCHECKED_CAST")
        override fun <T : TokenizerBase> build(): T = IpadicTokenizer(this) as T

        fun buildTokenizer(): IpadicTokenizer = build()
    }
}

private const val TOTAL_FEATURES = 9
private const val READING_FEATURE = 7
private const val PART_OF_SPEECH_FEATURE = 0

/**
 * Pemecah kata Jepang berbasis Kuromoji dengan kamus ipadic dari jar impor. Seluruh kamus dimuat ke memori saat
 * [load] (berkas jar ditutup sesudahnya), sehingga objek ini tidak memegang berkas.
 */
class KuromojiMorphTokenizer private constructor(
    private val tokenizer: IpadicTokenizer
) : MorphTokenizer {

    @Synchronized
    override fun tokenize(text: String): List<MorphToken> =
        tokenizer.tokens(text).map { t ->
            val f = t.allFeaturesArray
            MorphToken(
                surface = t.surface,
                readingKatakana = f.getOrNull(READING_FEATURE)?.takeIf { it.isNotEmpty() && it != "*" },
                pos = f.getOrNull(PART_OF_SPEECH_FEATURE).orEmpty(),
                pos2 = f.getOrNull(1)?.takeIf { it != "*" }.orEmpty()
            )
        }

    companion object {
        /** Memuat kamus dari [jar]; melempar [IOException] atau [RuntimeException] bila berkas bukan kamus yang valid. */
        @Throws(IOException::class)
        fun load(jar: File): KuromojiMorphTokenizer {
            ZipFile(jar).use { zip ->
                val builder = IpadicTokenizer.Builder(JarResourceResolver(zip))
                return KuromojiMorphTokenizer(builder.buildTokenizer())
            }
        }
    }
}
