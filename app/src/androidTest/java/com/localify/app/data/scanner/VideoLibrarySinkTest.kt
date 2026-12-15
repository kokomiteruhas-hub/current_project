package com.localify.app.data.scanner

import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.localify.app.data.local.LocalifyDatabase
import com.localify.app.data.local.entity.FolderRuleEntity
import com.localify.app.data.local.entity.Folder
import com.localify.app.domain.scanner.DiscoveredMedia
import com.localify.app.domain.scanner.MediaKind
import com.localify.app.domain.scanner.SourceFlags
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Library Video dengan URI palsu: ekstraksi metadata gagal (durasi 0) tetapi video tetap dicatat dengan nama file. */
@RunWith(AndroidJUnit4::class)
class VideoLibrarySinkTest {
    private lateinit var db: LocalifyDatabase
    private lateinit var sink: VideoLibrarySink
    private lateinit var applier: FolderRuleApplier
    private var folderId = 0L

    private val prefix = "content://com.android.externalstorage.documents/tree/primary%3AMovies/document/primary%3AMovies%2F"

    @Before fun setUp() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        db = Room.inMemoryDatabaseBuilder(context, LocalifyDatabase::class.java).allowMainThreadQueries().build()
        sink = VideoLibrarySink(db, db.videoDao(), db.folderRuleDao(), VideoMetadataExtractor(context), com.localify.app.data.scanner.VideoKeyMigrator(db.subtitleDao(), db.videoBookmarkDao(), db.videoSongLinkDao(), db.settingsDao()))
        applier = FolderRuleApplier(db, db.songDao(), db.videoDao(), db.folderRuleDao())
        runBlocking { folderId = db.folderDao().insert(Folder(treeUri = "content://tree", displayName = "Film")) }
    }

    @After fun tearDown() = db.close()

    private fun file(dir: String, name: String, size: Long = 100, mod: Long = 1) = AudioFile(
        uri = Uri.parse("$prefix$dir%2F$name"), displayName = name, mimeType = "video/mp4",
        sizeBytes = size, lastModified = mod, parentId = "primary:Movies/$dir"
    )

    private fun store(id: Long, dir: String, name: String, w: Int = 1920, h: Int = 1080) = DiscoveredMedia(
        kind = MediaKind.VIDEO, source = SourceFlags.MEDIASTORE, volume = "primary", relativePath = "Movies/$dir/",
        displayName = name, mimeType = "video/mp4", sizeBytes = 100, modifiedMs = 1000, durationMs = 60_000,
        uri = "content://media/external/video/media/$id", mediaStoreId = id, width = w, height = h
    )

    @Test fun firstScan_addsVideos_withKeyAndFolder() = runBlocking {
        val r = sink.sync(folderId, listOf(file("Trip", "a.mp4"), file("Trip", "b.mp4")))
        assertEquals(2, r.added)
        val rows = db.videoDao().getByFolder(folderId)
        assertEquals(setOf("primary|movies/trip/a.mp4", "primary|movies/trip/b.mp4"), rows.map { it.canonicalKey }.toSet())
        assertTrue(rows.all { it.sourceFlags == 1 && it.folderId == folderId && it.title in setOf("a", "b") })
    }

    @Test fun rescanUnchanged_changesNothing() = runBlocking {
        val files = listOf(file("Trip", "a.mp4"))
        sink.sync(folderId, files)
        val r = sink.sync(folderId, files)
        assertEquals(0, r.added); assertEquals(0, r.updated); assertEquals(0, r.markedMissing)
    }

    @Test fun changedFile_keepsLastPositionAndExcludedFlag() = runBlocking {
        sink.sync(folderId, listOf(file("Trip", "a.mp4")))
        val id = db.videoDao().getByFolder(folderId).single().id
        db.videoDao().updatePosition(id, 42_000)
        db.videoDao().setExcluded(listOf(id), true)
        val r = sink.sync(folderId, listOf(file("Trip", "a.mp4", size = 999, mod = 7)))
        assertEquals(1, r.updated)
        val after = db.videoDao().getById(id)!!
        assertEquals(42_000L, after.lastPositionMs)
        assertTrue(after.isExcluded)
        assertEquals(999L, after.sizeBytes)
    }

    @Test fun removedFile_isMarkedMissing_notDeleted_positionKept() = runBlocking {
        sink.sync(folderId, listOf(file("Trip", "a.mp4")))
        val id = db.videoDao().getByFolder(folderId).single().id
        db.videoDao().updatePosition(id, 5_000)
        val r = sink.sync(folderId, emptyList())
        assertEquals(1, r.markedMissing)
        val row = db.videoDao().getById(id)!!
        assertTrue(row.isMissing)
        assertEquals(5_000L, row.lastPositionMs)
        // Kembali: pulih, posisi tetap.
        sink.sync(folderId, listOf(file("Trip", "a.mp4")))
        assertFalse(db.videoDao().getById(id)!!.isMissing)
        assertEquals(5_000L, db.videoDao().getById(id)!!.lastPositionMs)
    }

    @Test fun mediaStoreOnly_isAdded_withSizeFromStore() = runBlocking {
        val r = sink.syncMediaStore(listOf(store(7, "Trip", "a.mp4")), true)
        assertEquals(1, r.added)
        val v = db.videoDao().getById(sha1Hex("v:primary|movies/trip/a.mp4"))!!
        assertEquals(1920, v.width); assertEquals(1080, v.height); assertEquals(60_000L, v.durationMs)
        assertEquals(2, v.sourceFlags); assertEquals(7L, v.mediaStoreId)
    }

    @Test fun safThenMediaStore_sameVideo_isLinked_notDuplicated() = runBlocking {
        sink.sync(folderId, listOf(file("Trip", "a.mp4")))
        val before = db.videoDao().getByFolder(folderId).single()
        val r = sink.syncMediaStore(listOf(store(7, "Trip", "a.mp4")), true)
        assertEquals(0, r.added)
        val rows = db.videoDao().getMergeRows()
        assertEquals(1, rows.size)
        assertEquals(3, rows.single().sourceFlags)
        assertEquals(before.uri, db.videoDao().getById(before.id)!!.uri)
    }

    @Test fun mediaStoreThenSaf_sameVideo_merges() = runBlocking {
        sink.syncMediaStore(listOf(store(7, "Trip", "a.mp4")), true)
        val r = sink.sync(folderId, listOf(file("Trip", "a.mp4")))
        assertEquals(0, r.added)
        val rows = db.videoDao().getMergeRows()
        assertEquals(1, rows.size)
        assertEquals(3, rows.single().sourceFlags)
        // Pindai SAF kedua tidak menandai baris gabungan hilang.
        sink.sync(folderId, listOf(file("Trip", "a.mp4")))
        assertFalse(db.videoDao().getById(rows.single().id)!!.isMissing)
    }

    @Test fun mediaStoreVideoDisappears_isMissing_incompleteMarksNothing() = runBlocking {
        sink.syncMediaStore(listOf(store(7, "Trip", "a.mp4")), true)
        sink.syncMediaStore(emptyList(), false)
        assertFalse(db.videoDao().getMergeRows().single().isMissing)
        val r = sink.syncMediaStore(emptyList(), true)
        assertEquals(1, r.markedMissing)
        assertTrue(db.videoDao().getMergeRows().single().isMissing)
    }

    @Test fun videoRule_skipsNewVideo_butAudioOnlyRuleDoesNot() = runBlocking {
        db.folderRuleDao().insert(FolderRuleEntity(path = "movies/private/", scope = 2, label = "p"))
        db.folderRuleDao().insert(FolderRuleEntity(path = "movies/audioonly/", scope = 1, label = "a"))
        val r = sink.sync(folderId, listOf(file("Private", "x.mp4"), file("AudioOnly", "y.mp4"), file("Trip", "z.mp4")))
        assertEquals(2, r.added)
        assertEquals(1, r.excludedByRules)
    }

    @Test fun applier_excludesAndRestoresExistingVideos() = runBlocking {
        sink.sync(folderId, listOf(file("Private", "x.mp4"), file("Trip", "z.mp4")))
        val ruleId = db.folderRuleDao().insert(FolderRuleEntity(path = "movies/private/", scope = 3, label = "p"))
        assertEquals(1, applier.reevaluate())
        assertEquals(listOf("z"), db.videoDao().observeAll().first().map { it.title })
        db.folderRuleDao().delete(ruleId)
        assertEquals(1, applier.reevaluate())
        assertEquals(2, db.videoDao().observeAll().first().size)
    }

    @Test fun missingRowFromOldRoot_isRelinkedToNewRoot_keepingIdAndPosition() = runBlocking {
        sink.sync(folderId, listOf(file("Trip", "a.mp4")))
        val id = db.videoDao().getByFolder(folderId).single().id
        db.videoDao().updatePosition(id, 9_000)
        sink.sync(folderId, emptyList()) // root lama hilang
        val folder2 = db.folderDao().insert(Folder(treeUri = "content://tree2", displayName = "Film2"))
        val newUri = Uri.parse("content://com.android.externalstorage.documents/tree/primary%3A/document/primary%3AMovies%2FTrip%2Fa.mp4")
        val r = sink.sync(folder2, listOf(AudioFile(newUri, "a.mp4", "video/mp4", 100, 1, "primary:Movies/Trip")))
        assertEquals(0, r.added)
        assertEquals(1, r.updated)
        val row = db.videoDao().getById(id)!!
        assertEquals(newUri.toString(), row.uri)
        assertEquals(folder2, row.folderId)
        assertFalse(row.isMissing)
        assertEquals(9_000L, row.lastPositionMs)
        assertNotNull(row.canonicalKey)
        assertEquals(1, db.videoDao().getMergeRows().size)
    }

    @Test fun markPlayed_countsAndStamps_andRescanKeepsIt() = runBlocking {
        sink.sync(folderId, listOf(file("Trip", "a.mp4")))
        val id = db.videoDao().getByFolder(folderId).single().id
        db.videoDao().markPlayed(id, 1234L)
        db.videoDao().markPlayed(id, 5678L)
        db.videoDao().updatePosition(id, 42_000)
        sink.sync(folderId, listOf(file("Trip", "a.mp4", size = 999, mod = 7)))
        val v = db.videoDao().getById(id)!!
        assertEquals(2, v.playCount)
        assertEquals(5678L, v.lastPlayedAt)
        assertEquals(42_000L, v.lastPositionMs)
    }

    @Test fun getByIds_returnsRequestedRows() = runBlocking {
        sink.sync(folderId, listOf(file("Trip", "a.mp4"), file("Trip", "b.mp4"), file("Trip", "c.mp4")))
        val ids = db.videoDao().getByFolder(folderId).map { it.id }
        assertEquals(2, db.videoDao().getByIds(ids.take(2)).size)
    }

    @Test fun playability_isStored_andResetWhenFileChanges() = runBlocking {
        sink.sync(folderId, listOf(file("Trip", "a.mp4")))
        val id = db.videoDao().getByFolder(folderId).single().id
        db.videoDao().updatePlayability(id, false, "Codec video AV1 tidak didukung perangkat ini.")
        assertFalse(db.videoDao().getById(id)!!.playable)
        sink.sync(folderId, listOf(file("Trip", "a.mp4", size = 5, mod = 3)))
        assertTrue(db.videoDao().getById(id)!!.playable)
    }
}
