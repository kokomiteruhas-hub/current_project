package com.localify.app.storage

import com.localify.app.data.storage.StorageFiles
import com.localify.app.domain.storage.StorageFormat
import com.localify.app.domain.storage.StorageUsage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class StorageFilesTest {
    @get:Rule val tmp = TemporaryFolder()
    private val now = 1_000_000_000_000L
    private val old = now - 10 * 60_000L

    private fun file(dir: File, name: String, size: Int, modified: Long = old): File {
        dir.mkdirs()
        return File(dir, name).apply { writeBytes(ByteArray(size)); setLastModified(modified) }
    }

    private class Env(val cache: File, val files: File, val db: File) { val sf = StorageFiles(cache, files, db) }
    private fun env() = Env(tmp.newFolder("cache"), tmp.newFolder("files"), tmp.newFolder("databases"))

    @Test fun measure_splitsByFolder() {
        val e = env()
        file(File(e.cache, "video_thumbs"), "a.jpg", 100); file(File(e.cache, "video_thumbs"), "b.jpg", 50)
        file(File(e.cache, "misc"), "x", 30); file(e.cache, "y", 20)
        file(File(e.files, "artwork"), "1.img", 400); file(File(e.files, "wallpapers"), "w.jpg", 700); file(File(e.files, "tag_backups"), "t", 10)
        file(e.db, "localify.db", 1000)
        val u = e.sf.measure()
        assertEquals(150L, u.videoThumbs); assertEquals(400L, u.songArtwork); assertEquals(700L, u.wallpapers)
        assertEquals(50L, u.cacheOther); assertEquals(10L, u.filesOther); assertEquals(1000L, u.database)
        assertEquals(1060L, u.other); assertEquals(150L + 400 + 700 + 1060, u.total)
    }

    @Test fun clearVideoThumbs_deletesOnlyThumbs() {
        val e = env()
        file(File(e.cache, "video_thumbs"), "a.jpg", 100); file(File(e.cache, "misc"), "x", 30)
        val art = file(File(e.files, "artwork"), "1.img", 400); val wall = file(File(e.files, "wallpapers"), "w.jpg", 700); val db = file(e.db, "localify.db", 1000)
        assertEquals(100L, e.sf.clearVideoThumbs())
        assertFalse(File(e.cache, "video_thumbs/a.jpg").exists()); assertTrue(File(e.cache, "misc/x").exists())
        assertTrue(art.exists()); assertTrue(wall.exists()); assertTrue(db.exists())
    }

    @Test fun clearOtherCache_keepsThumbsTagWorkRecentFiles_andNeverTouchesFilesDirOrDb() {
        val e = env()
        val thumb = file(File(e.cache, "video_thumbs"), "a.jpg", 100)
        val tagWork = file(File(e.cache, "tag_work"), "tmp", 60)
        val recent = file(File(e.cache, "misc"), "recent", 5, modified = now - 1_000L)
        file(File(e.cache, "misc"), "old", 30); file(e.cache, "loose", 20)
        val art = file(File(e.files, "artwork"), "1.img", 400); val wall = file(File(e.files, "wallpapers"), "w.jpg", 700); val db = file(e.db, "localify.db", 1000)
        assertEquals(50L, e.sf.clearOtherCache(now))
        assertTrue(thumb.exists()); assertTrue(tagWork.exists()); assertTrue(recent.exists())
        assertFalse(File(e.cache, "misc/old").exists()); assertFalse(File(e.cache, "loose").exists())
        assertTrue(art.exists()); assertTrue(wall.exists()); assertTrue(db.exists())
    }

    @Test fun missingFolders_measureZero_andClearZero() {
        val e = Env(File(tmp.root, "nocache"), File(tmp.root, "nofiles"), File(tmp.root, "nodb"))
        assertEquals(StorageUsage(), e.sf.measure())
        assertEquals(0L, e.sf.clearVideoThumbs()); assertEquals(0L, e.sf.clearOtherCache(now))
    }

    @Test fun fraction_andFormat() {
        val u = StorageUsage(videoThumbs = 50, songArtwork = 50)
        assertEquals(0.5f, u.fraction(50), 0.0001f); assertEquals(0f, StorageUsage().fraction(10), 0f)
        assertEquals("0 KB", StorageFormat.bytes(0)); assertEquals("12 KB", StorageFormat.bytes(12 * 1024L))
        assertEquals("128 MB", StorageFormat.bytes(128L * 1_048_576)); assertEquals("1,5 GB", StorageFormat.bytes(1_610_612_736L))
    }
}
