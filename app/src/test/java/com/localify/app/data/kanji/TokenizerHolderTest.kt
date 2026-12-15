package com.localify.app.data.kanji

import com.localify.app.domain.lyrics.KanjiDictionaryCatalog
import com.localify.app.domain.lyrics.MorphToken
import com.localify.app.domain.lyrics.MorphTokenizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class TokenizerHolderTest {
    private val fake = MorphTokenizer { listOf(MorphToken(it, null, "")) }

    @Test fun loadsOnceAndReusesTheInstance() {
        var calls = 0
        val holder = TokenizerHolder { calls++; fake }
        val a = holder.get()
        val b = holder.get()
        assertSame(a, b)
        assertEquals(1, calls)
    }

    @Test fun nullResultIsRemembered_untilRelease() {
        var calls = 0
        val holder = TokenizerHolder { calls++; null }
        assertNull(holder.get())
        assertNull(holder.get())
        assertEquals(1, calls)
        holder.release()
        assertNull(holder.get())
        assertEquals(2, calls)
    }

    @Test fun release_reloadsOnNextGet() {
        var calls = 0
        val holder = TokenizerHolder { calls++; fake }
        holder.get()
        holder.release()
        assertNotNull(holder.get())
        assertEquals(2, calls)
    }

    @Test fun loaderExceptionBecomesNull_notACrash() {
        val holder = TokenizerHolder { throw IllegalStateException("rusak") }
        assertNull(holder.get())
        val oom = TokenizerHolder { throw OutOfMemoryError("kamus besar") }
        assertNull(oom.get())
    }

    @Test fun catalogSpecIsWellFormed() {
        val s = KanjiDictionaryCatalog.IPADIC
        assertEquals(64, s.sha256.length)
        assertTrue(s.sha256.all { it in '0'..'9' || it in 'a'..'f' })
        assertEquals(13_343_016L, s.sizeBytes)
        assertTrue(s.fileName.endsWith(".jar"))
    }
}
