package com.localify.app.data.scanner

import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.localify.app.data.local.LocalifyDatabase
import com.localify.app.data.local.entity.Favorite
import com.localify.app.data.local.entity.Folder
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

/**
 * Alur sink dengan URI palsu: ekstraksi metadata gagal (readable=false) sehingga lagu tetap dicatat dengan nama
 * file, durasi 0. Cukup untuk menguji baru/berubah/hilang/dipindah/duplikat tanpa file audio sungguhan.
 */
@RunWith(AndroidJUnit4::class)
class AudioLibrarySinkTest {
    private lateinit var db: LocalifyDatabase
    private lateinit var sink: AudioLibrarySink
    private var folderId = 0L

    private val safPrefix = "content://com.android.externalstorage.documents/tree/primary%3AMusic/document/primary%3AMusic%2F"

    @Before fun setUp() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        db = Room.inMemoryDatabaseBuilder(context, LocalifyDatabase::class.java).allowMainThreadQueries().build()
        sink = AudioLibrarySink(
            context, db, db.songDao(), db.artistDao(), db.albumDao(), db.lyricsDao(), db.folderRuleDao(),
            MetadataExtractor(context), ArtworkStore(context), db.videoSongLinkDao(), db.tagOverrideDao()
        )
        runBlocking { folderId = db.folderDao().insert(Folder(treeUri = "content://tree", displayName = "Musik")) }
    }

    @After fun tearDown() = db.close()

    private fun file(dir: String, name: String, size: Long = 100, mod: Long = 1) = AudioFile(
        uri = Uri.parse("$safPrefix$dir%2F$name"), displayName = name, mimeType = "audio/mpeg",
        sizeBytes = size, lastModified = mod, parentId = "primary:Music/$dir"
    )

    private fun walk(vararg files: AudioFile) = WalkResult(files.toList(), emptyList())

    @Test fun firstScan_addsFilesWithCanonicalKey() = runBlocking {
        val r = sink.sync(folderId, walk(file("Rock", "a.mp3"), file("Rock", "b.mp3")), { _, _ -> })
        assertEquals(2, r.added)
        val songs = db.songDao().getByFolder(folderId)
        assertEquals(setOf("primary|music/rock/a.mp3", "primary|music/rock/b.mp3"), songs.map { it.canonicalKey }.toSet())
        assertTrue(songs.all { it.sourceFlags == 1 && !it.isExcluded })
    }

    @Test fun rescanUnchanged_changesNothing() = runBlocking {
        val files = walk(file("Rock", "a.mp3"))
        sink.sync(folderId, files, { _, _ -> })
        val r = sink.sync(folderId, files, { _, _ -> })
        assertEquals(0, r.added)
        assertEquals(0, r.updated)
        assertEquals(0, r.markedMissing)
    }

    @Test fun changedFile_isUpdated_keepingIdAndDateAdded() = runBlocking {
        sink.sync(folderId, walk(file("Rock", "a.mp3")), { _, _ -> })
        val before = db.songDao().getByFolder(folderId).single()
        val r = sink.sync(folderId, walk(file("Rock", "a.mp3", size = 200, mod = 9)), { _, _ -> })
        assertEquals(1, r.updated)
        val after = db.songDao().getByFolder(folderId).single()
        assertEquals(before.id, after.id)
        assertEquals(before.dateAdded, after.dateAdded)
        assertEquals(200L, after.sizeBytes)
    }

    @Test fun removedFile_isMarkedMissing_notDeleted_favoriteKept() = runBlocking {
        sink.sync(folderId, walk(file("Rock", "a.mp3"), file("Rock", "b.mp3")), { _, _ -> })
        val a = db.songDao().getByFolder(folderId).first { it.title == "a" }
        db.favoriteDao().add(Favorite(a.id))
        val r = sink.sync(folderId, walk(file("Rock", "b.mp3")), { _, _ -> })
        assertEquals(1, r.markedMissing)
        assertTrue(db.songDao().getById(a.id)!!.isMissing)
        assertEquals(listOf(a.id), db.favoriteDao().getIds())
    }

    @Test fun missingFileThatReturns_isRestored() = runBlocking {
        sink.sync(folderId, walk(file("Rock", "a.mp3")), { _, _ -> })
        sink.sync(folderId, walk(), { _, _ -> })
        sink.sync(folderId, walk(file("Rock", "a.mp3")), { _, _ -> })
        assertFalse(db.songDao().getByFolder(folderId).single().isMissing)
    }

    @Test fun movedFile_newRowCreatedInSameScan_oldMarkedMissing() = runBlocking {
        sink.sync(folderId, walk(file("Rock", "a.mp3")), { _, _ -> })
        val old = db.songDao().getByFolder(folderId).single()
        val r = sink.sync(folderId, walk(file("Pop", "a.mp3")), { _, _ -> })
        // Sebelum perbaikan urutan: file baru dilewati sebagai duplikat dan baru muncul di pindai berikutnya.
        assertEquals(1, r.added)
        assertEquals(0, r.duplicatesSkipped)
        assertEquals(1, r.markedMissing)
        assertTrue(db.songDao().getById(old.id)!!.isMissing)
        val moved = db.songDao().getByFolder(folderId).first { !it.isMissing }
        assertEquals("primary|music/pop/a.mp3", moved.canonicalKey)
    }

    @Test fun copyInAnotherFolder_whileOriginalStays_isStillSkippedAsDuplicate() = runBlocking {
        sink.sync(folderId, walk(file("Rock", "a.mp3")), { _, _ -> })
        val r = sink.sync(folderId, walk(file("Rock", "a.mp3"), file("Backup", "a.mp3")), { _, _ -> })
        assertEquals(0, r.added)
        assertEquals(1, r.duplicatesSkipped)
        assertEquals(1, db.songDao().getByFolder(folderId).size)
    }

    @Test fun rescanOfChangedFile_keepsExcludedFlag() = runBlocking {
        sink.sync(folderId, walk(file("Rock", "a.mp3")), { _, _ -> })
        val id = db.songDao().getByFolder(folderId).single().id
        db.songDao().setExcluded(listOf(id), true)
        sink.sync(folderId, walk(file("Rock", "a.mp3", size = 300, mod = 4)), { _, _ -> })
        val after = db.songDao().getById(id)!!
        assertTrue(after.isExcluded)
        assertNotNull(after.canonicalKey)
        assertEquals(300L, after.sizeBytes)
    }

    @Test fun progress_reportsTotals() = runBlocking {
        val seen = ArrayList<Pair<Int, Int>>()
        sink.sync(folderId, walk(file("Rock", "a.mp3"), file("Rock", "b.mp3")), { s, t -> seen += s to t })
        assertEquals(0 to 2, seen.first())
        assertEquals(2 to 2, seen.last())
    }

    // ---- Phase 9.0-S4: MediaStore + penggabungan ----

    private fun store(id: Long, dir: String, name: String, size: Long = 100, durationMs: Long = 1000) =
        com.localify.app.domain.scanner.DiscoveredMedia(
            kind = com.localify.app.domain.scanner.MediaKind.AUDIO,
            source = com.localify.app.domain.scanner.SourceFlags.MEDIASTORE,
            volume = "primary", relativePath = "Music/$dir/", displayName = name, mimeType = "audio/mpeg",
            sizeBytes = size, modifiedMs = 1000, durationMs = durationMs,
            uri = "content://media/external/audio/media/$id", mediaStoreId = id
        )

    @Test fun mediaStoreOnlySong_isAdded_withKeyAndNoFolder() = runBlocking {
        val r = sink.syncMediaStore(listOf(store(11, "Rock", "a.mp3")), true) { _, _ -> }
        assertEquals(1, r.added)
        val s = db.songDao().getById(com.localify.app.data.scanner.sha1Hex("ck:primary|music/rock/a.mp3"))!!
        assertEquals("content://media/external/audio/media/11", s.uri)
        assertEquals(11L, s.mediaStoreId)
        assertEquals(2, s.sourceFlags)
        assertEquals(null, s.folderId)
        assertEquals("primary", s.volumeName)
    }

    @Test fun safThenMediaStore_sameFile_noDuplicate_idAndUriKept() = runBlocking {
        sink.sync(folderId, walk(file("Rock", "a.mp3")), { _, _ -> })
        val before = db.songDao().getByFolder(folderId).single()
        val r = sink.syncMediaStore(listOf(store(11, "Rock", "a.mp3")), true) { _, _ -> }
        assertEquals(0, r.added)
        val all = db.songDao().getMergeRows()
        assertEquals(1, all.size)
        val after = db.songDao().getById(before.id)!!
        assertEquals(before.uri, after.uri)
        assertEquals(11L, after.mediaStoreId)
        assertEquals(3, after.sourceFlags)
    }

    @Test fun mediaStoreThenSaf_sameFile_merges_noExtraRow() = runBlocking {
        sink.syncMediaStore(listOf(store(11, "Rock", "a.mp3")), true) { _, _ -> }
        val r = sink.sync(folderId, walk(file("Rock", "a.mp3")), { _, _ -> })
        assertEquals(0, r.added)
        assertEquals(0, r.duplicatesSkipped)
        val rows = db.songDao().getMergeRows()
        assertEquals(1, rows.size)
        assertEquals(3, rows.single().sourceFlags)
        assertEquals("content://media/external/audio/media/11", rows.single().uri)
        // Pindai SAF berikutnya tetap tidak menandai baris gabungan hilang.
        sink.sync(folderId, walk(file("Rock", "a.mp3")), { _, _ -> })
        assertFalse(db.songDao().getById(rows.single().id)!!.isMissing)
    }

    @Test fun mediaStoreOnlySong_disappears_isMarkedMissing_notDeleted() = runBlocking {
        sink.syncMediaStore(listOf(store(11, "Rock", "a.mp3")), true) { _, _ -> }
        val id = db.songDao().getMergeRows().single().id
        db.favoriteDao().add(Favorite(id))
        val r = sink.syncMediaStore(emptyList(), true) { _, _ -> }
        assertEquals(1, r.markedMissing)
        assertTrue(db.songDao().getById(id)!!.isMissing)
        assertEquals(listOf(id), db.favoriteDao().getIds())
        // Muncul lagi -> pulih.
        sink.syncMediaStore(listOf(store(11, "Rock", "a.mp3")), true) { _, _ -> }
        assertFalse(db.songDao().getById(id)!!.isMissing)
    }

    @Test fun incompleteEnumeration_marksNothingMissing() = runBlocking {
        sink.syncMediaStore(listOf(store(11, "Rock", "a.mp3")), true) { _, _ -> }
        val r = sink.syncMediaStore(emptyList(), false) { _, _ -> }
        assertEquals(0, r.markedMissing)
        assertFalse(db.songDao().getMergeRows().single().isMissing)
    }

    @Test fun safRow_notSeenByMediaStore_staysAndOnlyLosesStoreBit() = runBlocking {
        sink.sync(folderId, walk(file("Rock", "a.mp3")), { _, _ -> })
        sink.syncMediaStore(listOf(store(11, "Rock", "a.mp3")), true) { _, _ -> }
        sink.syncMediaStore(emptyList(), true) { _, _ -> }
        val row = db.songDao().getMergeRows().single()
        assertFalse(row.isMissing)
        assertEquals(1, row.sourceFlags)
    }

    @Test fun mediaStoreItemWithSameTitleDurationSize_asExistingRow_isSkippedAsDuplicate() = runBlocking {
        // Baris SAF: judul "a", durasi 0 (metadata tak terbaca), ukuran 100. Item MediaStore lain lokasi, durasi 0, ukuran 100.
        sink.sync(folderId, walk(file("Rock", "a.mp3")), { _, _ -> })
        val r = sink.syncMediaStore(listOf(store(12, "Backup", "a.mp3", durationMs = 0)), true) { _, _ -> }
        assertEquals(0, r.added)
        assertEquals(1, r.duplicatesSkipped)
        assertEquals(1, db.songDao().getMergeRows().size)
    }

    // ---- Phase 9.0-S5a: aturan folder ----

    private fun applier() = FolderRuleApplier(db, db.songDao(), db.videoDao(), db.folderRuleDao())

    private suspend fun addRule(path: String, scope: Int = 3) {
        db.folderRuleDao().insert(com.localify.app.data.local.entity.FolderRuleEntity(path = path, scope = scope, label = path))
    }

    @Test fun newSafFileInExcludedFolder_isNotAdded() = runBlocking {
        addRule("music/rekaman/")
        val r = sink.sync(folderId, walk(file("Rekaman", "memo.mp3"), file("Rock", "a.mp3")), { _, _ -> })
        assertEquals(1, r.added)
        assertEquals(1, r.excludedByRules)
        assertEquals(listOf("a"), db.songDao().getByFolder(folderId).map { it.title })
    }

    @Test fun applier_excludesExistingRows_andRestoresWhenRuleRemoved() = runBlocking {
        sink.sync(folderId, walk(file("Rock", "a.mp3"), file("Rekaman", "memo.mp3")), { _, _ -> })
        val memo = db.songDao().getByFolder(folderId).first { it.title == "memo" }
        db.favoriteDao().add(Favorite(memo.id))
        addRule("music/rekaman/")
        assertEquals(1, applier().reevaluate())
        assertTrue(db.songDao().getById(memo.id)!!.isExcluded)
        assertEquals(listOf("a"), db.songDao().observeAll().first().map { it.title })
        // Baris dan favorit utuh.
        assertEquals(listOf(memo.id), db.favoriteDao().getIds())

        val ruleId = db.folderRuleDao().getAll().single().id
        db.folderRuleDao().delete(ruleId)
        assertEquals(1, applier().reevaluate())
        assertFalse(db.songDao().getById(memo.id)!!.isExcluded)
    }

    @Test fun applier_secondRun_changesNothing() = runBlocking {
        sink.sync(folderId, walk(file("Rekaman", "memo.mp3")), { _, _ -> })
        addRule("music/rekaman/")
        applier().reevaluate()
        assertEquals(0, applier().reevaluate())
    }

    @Test fun mediaStoreItemInExcludedFolder_isNotAdded() = runBlocking {
        addRule("music/rekaman/")
        val r = sink.syncMediaStore(listOf(store(11, "Rekaman", "memo.mp3"), store(12, "Rock", "a.mp3")), true) { _, _ -> }
        assertEquals(1, r.added)
        assertEquals(1, r.excludedByRules)
    }

    @Test fun audioOnlyRule_doesNotAffectVideoScopeRules() = runBlocking {
        addRule("music/rekaman/", scope = 2) // hanya video
        sink.sync(folderId, walk(file("Rekaman", "memo.mp3")), { _, _ -> })
        assertEquals(0, applier().reevaluate())
        assertFalse(db.songDao().getByFolder(folderId).single().isExcluded)
    }

    @Test fun repository_addRule_duplicate_isRejected_andPreviewCounts() = runBlocking {
        sink.sync(folderId, walk(file("Rekaman", "memo.mp3"), file("Rock", "a.mp3")), { _, _ -> })
        val repo = com.localify.app.data.repository.LocalFolderRuleRepository(db.folderRuleDao(), db.songDao(), applier(), db)
        val rule = com.localify.app.domain.scanner.FolderRuleMatcher.createRule(null, "Music/Rekaman", 3)!!
        assertEquals(1, repo.preview(rule))
        assertTrue(repo.addRule(rule))
        assertFalse(repo.addRule(rule))
        assertEquals(listOf("a"), db.songDao().observeAll().first().map { it.title })
        repo.removeRule(db.folderRuleDao().getAll().single().id)
        assertEquals(2, db.songDao().observeAll().first().size)
    }

    @Test fun preset_enableDisable_roundTrip() = runBlocking {
        sink.sync(folderId, walk(file("Download", "x.mp3")), { _, _ -> })
        // Lokasi file uji: music/download/ -> preset "download" (path "download") tidak cocok; pakai preset recordings untuk path lain.
        val repo = com.localify.app.data.repository.LocalFolderRuleRepository(db.folderRuleDao(), db.songDao(), applier(), db)
        repo.setPreset("recordings", true)
        assertEquals(4, db.folderRuleDao().countByPreset("recordings"))
        repo.setPreset("recordings", false)
        assertEquals(0, db.folderRuleDao().countByPreset("recordings"))
    }
}
