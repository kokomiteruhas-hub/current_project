package com.localify.app.data.repository

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.localify.app.data.local.LocalifyDatabase
import com.localify.app.data.local.entity.Song
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class LyricsBatchRepositoryTest {
    private lateinit var context: Context
    private lateinit var db: LocalifyDatabase
    private lateinit var repo: LocalLyricsBatchRepository
    private val tmp = ArrayList<File>()

    @Before fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, LocalifyDatabase::class.java).allowMainThreadQueries().build()
        repo = LocalLyricsBatchRepository(context, db.songDao(), db.lyricsDao(), LocalLyricsRepository(context, db.lyricsDao()))
    }

    @After fun tearDown() { db.close(); tmp.forEach { it.delete() } }

    private fun lrcFile(name: String, text: String = "[00:01.00]satu\n[00:02.00]dua"): String {
        val dir = File(context.cacheDir, "lrcbatch").apply { mkdirs() }
        val f = File(dir, name).apply { writeText(text) }
        tmp += f
        return Uri.fromFile(f).toString()
    }

    private suspend fun addSong(id: String, key: String?, title: String, flags: Int = 2, path: String? = "music/rock/", missing: Boolean = false) {
        db.songDao().upsert(
            Song(
                id = id, title = title, uri = "content://media/external/audio/media/$id", canonicalKey = key,
                volumeName = if (path != null) "primary" else null, relativePath = path,
                sourceFlags = flags, isMissing = missing
            )
        )
    }

    @Test fun plan_matchesByFileBaseName_thenApplySavesOnce() = runBlocking {
        addSong("s1", "primary|music/rock/memo lagu.mp3", "Judul Lain")
        val uri = lrcFile("memo lagu.lrc")
        val plan = repo.plan(listOf(uri))
        assertEquals(1, plan.match.matched.size)
        assertEquals("s1", plan.match.matched.single().second)

        val r = repo.apply(plan)
        assertEquals(1, r.imported)
        val saved = db.lyricsDao().get("s1")
        assertNotNull(saved)
        assertEquals("MANUAL_IMPORT", saved!!.origin)

        // Kedua kali: lagu sudah punya lirik, tidak ditimpa.
        val again = repo.apply(repo.plan(listOf(uri)))
        assertEquals(0, again.imported)
        assertEquals(1, again.skippedHasLyrics)
    }

    @Test fun plan_reportsAmbiguousAndUnmatched() = runBlocking {
        addSong("s1", "primary|music/a/dup.mp3", "A", path = "music/a/")
        addSong("s2", "primary|music/b/dup.mp3", "B", path = "music/b/")
        val plan = repo.plan(listOf(lrcFile("dup.lrc"), lrcFile("tidak ada.lrc")))
        assertEquals(1, plan.match.ambiguous.size)
        assertEquals(1, plan.match.unmatched.size)
        assertEquals(0, repo.apply(plan).imported)
    }

    @Test fun missingSong_isNotAMatchTarget() = runBlocking {
        addSong("s1", "primary|music/rock/x.mp3", "X", missing = true)
        assertEquals(0, repo.plan(listOf(lrcFile("x.lrc"))).match.matched.size)
    }

    @Test fun invalidLrcContent_isCountedInvalid() = runBlocking {
        addSong("s1", "primary|music/rock/x.mp3", "X")
        val r = repo.apply(repo.plan(listOf(lrcFile("x.lrc", text = ""))))
        assertEquals(1, r.invalid)
        assertNull(db.lyricsDao().get("s1"))
    }

    @Test fun foldersNeedingAccess_listsOnlyMediaStoreOnlyRows() = runBlocking {
        addSong("m1", "primary|music/rock/a.mp3", "A", flags = 2)
        addSong("m2", "primary|music/rock/b.mp3", "B", flags = 2)
        addSong("both", "primary|music/pop/c.mp3", "C", flags = 3, path = "music/pop/")
        addSong("saf", "primary|music/jazz/d.mp3", "D", flags = 1, path = "music/jazz/")
        val dirs = repo.foldersNeedingAccess()
        assertEquals(listOf("music/rock/"), dirs.map { it.path })
        assertEquals(2, dirs.single().trackCount)
    }
}
