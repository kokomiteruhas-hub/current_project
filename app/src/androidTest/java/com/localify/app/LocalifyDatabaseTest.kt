package com.localify.app

import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.localify.app.data.local.LocalifyDatabase
import com.localify.app.data.local.entity.Album
import com.localify.app.data.local.entity.Artist
import com.localify.app.data.local.entity.Favorite
import com.localify.app.data.local.entity.Folder
import com.localify.app.data.local.entity.Lyrics
import com.localify.app.data.local.entity.PlayHistory
import com.localify.app.data.local.entity.Playlist
import com.localify.app.data.local.entity.Song
import com.localify.app.data.repository.escapeLike
import com.localify.app.playback.QueueManager
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import com.localify.app.domain.repository.ImportResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Pengujian database (Room in-memory): integritas relasi, regresi bug REPLACE, query Phase 2-5. */
@RunWith(AndroidJUnit4::class)
class LocalifyDatabaseTest {
    private lateinit var db: LocalifyDatabase

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), LocalifyDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After fun tearDown() = db.close()

    private fun song(
        id: String,
        title: String = "Lagu $id",
        uri: String = "content://$id",
        artistId: Long? = null,
        albumId: Long? = null,
        folderId: Long? = null,
        durationMs: Long = 1_000L,
        sizeBytes: Long = 10L
    ) = Song(
        id = id, title = title, artistId = artistId, albumId = albumId, folderId = folderId,
        uri = uri, durationMs = durationMs, sizeBytes = sizeBytes
    )

    @Test fun upsert_existingSong_keepsFavoriteAndPlaylistEntry() {
        runBlocking {
            db.songDao().upsert(song("a"))
            db.favoriteDao().add(Favorite("a"))
            val playlistId = db.playlistDao().insert(Playlist(name = "P"))
            db.playlistDao().appendSong(playlistId, "a")

            db.songDao().upsert(song("a", title = "Judul Baru")) // simulasi scan ulang

            assertEquals(listOf("a"), db.favoriteDao().getIds())
            assertEquals(1, db.songDao().observeByPlaylist(playlistId).first().size)
            assertEquals("Judul Baru", db.songDao().getById("a")?.title)
        }
    }

    @Test fun markMissing_keepsPlaylistAndFavorite() {
        runBlocking {
            db.songDao().upsert(song("a"))
            db.favoriteDao().add(Favorite("a"))
            val playlistId = db.playlistDao().insert(Playlist(name = "P"))
            db.playlistDao().appendSong(playlistId, "a")

            db.songDao().markMissing(listOf("a"))

            assertTrue(db.songDao().observeAll().first().single().isMissing)
            assertEquals(listOf("a"), db.favoriteDao().getIds())
            assertEquals(1, db.songDao().observeByPlaylist(playlistId).first().size)
        }
    }

    @Test fun deletePlaylist_doesNotDeleteSongs() {
        runBlocking {
            db.songDao().upsert(song("a"))
            val playlistId = db.playlistDao().insert(Playlist(name = "P"))
            db.playlistDao().appendSong(playlistId, "a")

            db.playlistDao().deleteById(playlistId)

            assertEquals(1, db.songDao().observeAll().first().size)
            assertTrue(db.songDao().observeByPlaylist(playlistId).first().isEmpty())
        }
    }

    @Test fun deleteFolder_setsSongFolderNull_keepsSong() {
        runBlocking {
            val folderId = db.folderDao().insert(Folder(treeUri = "content://tree", displayName = "Musik"))
            db.songDao().upsert(song("a", folderId = folderId))

            db.openHelper.writableDatabase.execSQL("DELETE FROM folders WHERE id = $folderId")

            val kept = db.songDao().getById("a")
            assertNotNull(kept)
            assertNull(kept?.folderId)
        }
    }

    @Test fun deleteSong_cascadesLyricsAndFavorite() {
        runBlocking {
            db.songDao().upsert(song("a"))
            db.favoriteDao().add(Favorite("a"))
            db.lyricsDao().upsert(Lyrics("a", "[00:01.00]x"))

            db.openHelper.writableDatabase.execSQL("DELETE FROM songs WHERE id = 'a'")

            assertNull(db.lyricsDao().get("a"))
            assertTrue(db.favoriteDao().getIds().isEmpty())
        }
    }

    @Test fun duplicateUri_withDifferentId_isIgnored() {
        runBlocking {
            db.songDao().upsert(song("a", uri = "content://sama"))
            db.songDao().upsert(song("b", uri = "content://sama"))
            db.openHelper.readableDatabase
                .query("SELECT id FROM songs WHERE uri = 'content://sama'")
                .use { c ->
                    assertEquals(1, c.count)
                    c.moveToFirst()
                    assertEquals("a", c.getString(0))
                }
        }
    }

    @Test fun search_escapedWildcard_matchesLiterally() {
        runBlocking {
            db.songDao().upsert(song("x1", title = "100% Pop"))
            db.songDao().upsert(song("x2", title = "100 Pop"))

            val hits = db.songDao().search(escapeLike("100%")).first()

            assertEquals(listOf("x1"), hits.map { it.id })
        }
    }

    @Test fun countDuplicates_matchesTitleDurationSize_excludingSelf() {
        runBlocking {
            db.songDao().upsert(song("a", title = "Lagu"))
            assertEquals(1, db.songDao().countDuplicates("b", "LAGU", 1_000L, 10L))
            assertEquals(0, db.songDao().countDuplicates("b", "LAGU", 1_000L, 99L))
            assertEquals(0, db.songDao().countDuplicates("a", "Lagu", 1_000L, 10L))
        }
    }

    @Test fun playHistory_drivesNeverPlayedAndStats() {
        runBlocking {
            db.songDao().upsert(song("a"))
            db.songDao().upsert(song("b"))
            db.playHistoryDao().insert(PlayHistory(songId = "a", playedAt = 5_000L))

            assertEquals(listOf("b"), db.songDao().observeNeverPlayed(10).first().map { it.id })
            assertEquals(1, db.playHistoryDao().observeTotalPlays(0L).first())
            assertEquals(0, db.playHistoryDao().observeTotalPlays(6_000L).first())
            val top = db.playHistoryDao().observeTopSongs(0L, 10).first().single()
            assertEquals("Lagu a", top.name)
            assertEquals(1, top.plays)
        }
    }

    @Test fun albumRows_countTracksAndJoinArtist() {
        runBlocking {
            val artistId = db.artistDao().insert(Artist(name = "Artis", normalizedName = "artis"))
            val albumId = db.albumDao().insert(Album(title = "Album", albumArtistId = artistId))
            db.songDao().upsert(song("a", artistId = artistId, albumId = albumId))
            db.songDao().upsert(song("b", artistId = artistId, albumId = albumId))

            val row = db.albumDao().observeRows().first().single()

            assertEquals(2, row.trackCount)
            assertEquals("Artis", row.artistName)
        }
    }

    @Test fun playlist_keepsInsertionOrder() {
        runBlocking {
            db.songDao().upsert(song("a"))
            db.songDao().upsert(song("b"))
            val playlistId = db.playlistDao().insert(Playlist(name = "P"))
            db.playlistDao().appendSong(playlistId, "b")
            db.playlistDao().appendSong(playlistId, "a")

            assertEquals(listOf("b", "a"), db.songDao().observeByPlaylist(playlistId).first().map { it.id })
        }
    }

    @Test fun queueManager_roundTripsQueueIndexPositionShuffleRepeat() {
        runBlocking {
            db.songDao().upsert(song("a"))
            db.songDao().upsert(song("b"))
            val manager = QueueManager(db, db.queueDao(), db.songDao(), db.settingsDao())

            manager.save(listOf("a", "b"), index = 1, positionMs = 4_321L, shuffle = true, repeatMode = 2)
            val saved = manager.load()

            assertNotNull(saved)
            assertEquals(listOf("a", "b"), saved!!.tracks.map { it.id })
            assertEquals(1, saved.index)
            assertEquals(4_321L, saved.positionMs)
            assertTrue(saved.shuffle)
            assertEquals(2, saved.repeatMode)
        }
    }
    @Test fun importFromUri_savesOriginManualImport() {
        runBlocking {
            db.songDao().upsert(song("s1"))
            val ctx = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext
            val file = java.io.File(ctx.cacheDir, "impor-uji.lrc")
            file.writeText("[00:01.00]baris satu\n[00:03.00]baris dua\n")
            val repo = com.localify.app.data.repository.LocalLyricsRepository(ctx, db.lyricsDao())
            assertTrue(repo.importFromUri("s1", android.net.Uri.fromFile(file).toString()))
            assertEquals("MANUAL_IMPORT", db.lyricsDao().get("s1")?.origin)
        }
    }
    @Test fun saveEdited_marksUserEditedAndKeepsBaseOrigin() {
        runBlocking {
            db.songDao().upsert(song("s2"))
            val ctx = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext
            val file = java.io.File(ctx.cacheDir, "edit-uji.lrc")
            file.writeText("[00:01.00]asli\n")
            val repo = com.localify.app.data.repository.LocalLyricsRepository(ctx, db.lyricsDao())
            repo.importFromUri("s2", android.net.Uri.fromFile(file).toString())
            assertTrue(repo.saveEdited("s2", "[00:01.00]sudah diedit\n"))
            val row = db.lyricsDao().get("s2")
            assertEquals("USER_EDITED", row?.origin)
            assertEquals("MANUAL_IMPORT", row?.baseOrigin)
            assertEquals("[00:01.00]sudah diedit\n", row?.lrcText)
        }
    }
    @Test fun getLrcText_returnsStoredRawText() {
        runBlocking {
            db.songDao().upsert(song("s3"))
            val ctx = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext
            val repo = com.localify.app.data.repository.LocalLyricsRepository(ctx, db.lyricsDao())
            assertEquals(null, repo.getLrcText("s3"))
            val file = java.io.File(ctx.cacheDir, "mentah-uji.lrc")
            file.writeText("[00:01.00]teks mentah\n")
            repo.importFromUri("s3", android.net.Uri.fromFile(file).toString())
            assertTrue(repo.getLrcText("s3")!!.contains("teks mentah"))
        }
    }
    @Test fun observeOrigin_followsSavedOrigin() {
        runBlocking {
            db.songDao().upsert(song("s4"))
            val ctx = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext
            val repo = com.localify.app.data.repository.LocalLyricsRepository(ctx, db.lyricsDao())
            assertEquals(null, repo.observeOrigin("s4").first())
            val file = java.io.File(ctx.cacheDir, "origin-uji.lrc")
            file.writeText("[00:01.00]asal\n")
            repo.importFromUri("s4", android.net.Uri.fromFile(file).toString())
            assertEquals("MANUAL_IMPORT", repo.observeOrigin("s4").first())
            repo.saveEdited("s4", "[00:01.00]diedit\n")
            assertEquals("USER_EDITED", repo.observeOrigin("s4").first())
        }
    }

    @Test fun exportLrc_writesStoredTextToUri() {
        runBlocking {
            db.songDao().upsert(song("s5"))
            val ctx = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext
            val repo = com.localify.app.data.repository.LocalLyricsRepository(ctx, db.lyricsDao())
            val kosong = java.io.File(ctx.cacheDir, "ekspor-kosong.lrc")
            assertEquals(false, repo.exportLrc("s5", android.net.Uri.fromFile(kosong).toString()))
            repo.saveEdited("s5", "[00:01.00]ekspor uji\n")
            val out = java.io.File(ctx.cacheDir, "hasil-ekspor.lrc")
            assertTrue(repo.exportLrc("s5", android.net.Uri.fromFile(out).toString()))
            assertEquals("[00:01.00]ekspor uji\n", out.readText())
        }
    }

    private fun lrcUri(ctx: android.content.Context, nama: String, isi: String): String {
        val f = java.io.File(ctx.cacheDir, nama)
        f.writeText(isi)
        return android.net.Uri.fromFile(f).toString()
    }

    @Test fun importWithRules_newAndManualRowsAreReplaced() {
        runBlocking {
            db.songDao().upsert(song("r1"))
            val ctx = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext
            val repo = com.localify.app.data.repository.LocalLyricsRepository(ctx, db.lyricsDao())
            assertEquals(ImportResult.INVALID, repo.importWithRules("r1", lrcUri(ctx, "r1-kosong.lrc", ""), false))
            assertEquals(ImportResult.IMPORTED, repo.importWithRules("r1", lrcUri(ctx, "r1-a.lrc", "[00:01.00]satu\n"), false))
            assertEquals(ImportResult.IMPORTED, repo.importWithRules("r1", lrcUri(ctx, "r1-b.lrc", "[00:01.00]dua\n"), false))
            val row = db.lyricsDao().get("r1")!!
            assertEquals("MANUAL_IMPORT", row.origin)
            assertTrue(row.lrcText.contains("dua"))
            assertEquals(null, row.backupLrcText)
        }
    }

    @Test fun importWithRules_userEditedNeedsConfirmationThenKeepsBackup() {
        runBlocking {
            db.songDao().upsert(song("r2"))
            val ctx = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext
            val repo = com.localify.app.data.repository.LocalLyricsRepository(ctx, db.lyricsDao())
            assertTrue(repo.saveEdited("r2", "[00:01.00]hasil editan\n"))
            val uri = lrcUri(ctx, "r2-file.lrc", "[00:01.00]dari file\n")
            assertEquals(ImportResult.NEEDS_CONFIRMATION, repo.importWithRules("r2", uri, false))
            assertTrue(db.lyricsDao().get("r2")!!.lrcText.contains("hasil editan"))
            assertEquals(false, repo.importFromUri("r2", uri))
            assertTrue(db.lyricsDao().get("r2")!!.lrcText.contains("hasil editan"))
            assertEquals(ImportResult.IMPORTED, repo.importWithRules("r2", uri, true))
            val row = db.lyricsDao().get("r2")!!
            assertEquals("MANUAL_IMPORT", row.origin)
            assertTrue(row.lrcText.contains("dari file"))
            assertTrue(row.backupLrcText!!.contains("hasil editan"))
        }
    }

    @Test fun importWithRules_aiRowReplacedWithBackup() {
        runBlocking {
            db.songDao().upsert(song("r3"))
            db.lyricsDao().upsert(com.localify.app.data.local.entity.Lyrics("r3", "[00:01.00]teks ai\n", null, origin = "AI_GENERATED"))
            val ctx = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext
            val repo = com.localify.app.data.repository.LocalLyricsRepository(ctx, db.lyricsDao())
            assertEquals(ImportResult.IMPORTED, repo.importWithRules("r3", lrcUri(ctx, "r3-file.lrc", "[00:01.00]dari file\n"), false))
            val row = db.lyricsDao().get("r3")!!
            assertEquals("MANUAL_IMPORT", row.origin)
            assertTrue(row.backupLrcText!!.contains("teks ai"))
        }
    }

    private fun aiDoc(text: String = "baris ai") = com.localify.app.domain.model.LyricsDocument(
        listOf(
            com.localify.app.domain.model.LyricLine(
                1000L, text, listOf(com.localify.app.domain.model.WordTiming(1000L, null, text))
            )
        ),
        isSynced = true
    )

    private val aiMeta = com.localify.app.domain.repository.AiLyricsMeta("id", "whisper-base-q5_1/uji", "ESTIMATED")

    private fun lyricsRepo(): com.localify.app.data.repository.LocalLyricsRepository {
        val ctx = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext
        return com.localify.app.data.repository.LocalLyricsRepository(ctx, db.lyricsDao())
    }

    @Test fun saveAiGenerated_newRow_isWrittenWithMetadata() {
        runBlocking {
            db.songDao().upsert(song("w1"))
            val repo = lyricsRepo()
            assertEquals(com.localify.app.domain.repository.WriteResult.WRITTEN, repo.saveAiGenerated("w1", aiDoc(), aiMeta))
            val row = db.lyricsDao().get("w1")!!
            assertEquals("AI_GENERATED", row.origin)
            assertEquals("[00:01.000]<00:01.000>baris ai\n", row.lrcText)
            assertEquals("id", row.language)
            assertEquals("whisper-base-q5_1/uji", row.generator)
            assertTrue(row.hasWordTiming)
            assertEquals("ESTIMATED", row.timingQuality)
            assertTrue(row.createdAt > 0L)
            assertNull(row.sourceUri)
            assertNull(row.backupLrcText)
        }
    }

    @Test fun saveAiGenerated_fileAndManualRows_areProtectedUnlessConfirmed() {
        runBlocking {
            val repo = lyricsRepo()
            val written = com.localify.app.domain.repository.WriteResult.WRITTEN
            val skipped = com.localify.app.domain.repository.WriteResult.SKIPPED_PROTECTED
            db.songDao().upsert(song("w2"))
            db.lyricsDao().upsert(Lyrics("w2", "[00:01.00]dari file\n", "content://x", origin = "FILE"))
            assertEquals(skipped, repo.saveAiGenerated("w2", aiDoc(), aiMeta))
            assertEquals("FILE", db.lyricsDao().get("w2")!!.origin)
            assertEquals("[00:01.00]dari file\n", db.lyricsDao().get("w2")!!.lrcText)
            assertEquals(written, repo.saveAiGenerated("w2", aiDoc(), aiMeta, confirmedReplace = true))
            val fileRow = db.lyricsDao().get("w2")!!
            assertEquals("AI_GENERATED", fileRow.origin)
            assertTrue(fileRow.backupLrcText!!.contains("dari file"))

            db.songDao().upsert(song("w3"))
            db.lyricsDao().upsert(Lyrics("w3", "[00:01.00]hasil impor\n", null, origin = "MANUAL_IMPORT"))
            assertEquals(skipped, repo.saveAiGenerated("w3", aiDoc(), aiMeta))
            assertEquals("MANUAL_IMPORT", db.lyricsDao().get("w3")!!.origin)
            assertEquals(written, repo.saveAiGenerated("w3", aiDoc(), aiMeta, confirmedReplace = true))
            assertTrue(db.lyricsDao().get("w3")!!.backupLrcText!!.contains("hasil impor"))
        }
    }

    @Test fun saveAiGenerated_userEditedIsNeverAutomatic_butConfirmedKeepsBackup() {
        runBlocking {
            db.songDao().upsert(song("w4"))
            val repo = lyricsRepo()
            assertTrue(repo.saveEdited("w4", "[00:01.00]hasil editan\n"))
            assertEquals(
                com.localify.app.domain.repository.WriteResult.SKIPPED_PROTECTED,
                repo.saveAiGenerated("w4", aiDoc(), aiMeta)
            )
            assertEquals("USER_EDITED", db.lyricsDao().get("w4")!!.origin)
            assertTrue(db.lyricsDao().get("w4")!!.lrcText.contains("hasil editan"))
            assertEquals(
                com.localify.app.domain.repository.WriteResult.WRITTEN,
                repo.saveAiGenerated("w4", aiDoc(), aiMeta, confirmedReplace = true)
            )
            val row = db.lyricsDao().get("w4")!!
            assertEquals("AI_GENERATED", row.origin)
            assertTrue(row.backupLrcText!!.contains("hasil editan"))
        }
    }

    @Test fun saveAiGenerated_aiRow_isReplacedKeepingBackupAndCreatedAt() {
        runBlocking {
            db.songDao().upsert(song("w5"))
            db.lyricsDao().upsert(Lyrics("w5", "[00:01.00]ai lama\n", null, origin = "AI_GENERATED", createdAt = 12345L))
            val repo = lyricsRepo()
            assertEquals(
                com.localify.app.domain.repository.WriteResult.WRITTEN,
                repo.saveAiGenerated("w5", aiDoc("ai baru"), aiMeta)
            )
            val row = db.lyricsDao().get("w5")!!
            assertTrue(row.lrcText.contains("ai baru"))
            assertEquals(12345L, row.createdAt)
            assertTrue(row.backupLrcText!!.contains("ai lama"))
        }
    }

    @Test fun saveAiGenerated_regenerateKeepsOldestHumanBackup() {
        runBlocking {
            db.songDao().upsert(song("w7"))
            db.lyricsDao().upsert(Lyrics("w7", "[00:01.00]dari file\n", "content://x", origin = "FILE"))
            val repo = lyricsRepo()
            repo.saveAiGenerated("w7", aiDoc("ai satu"), aiMeta, confirmedReplace = true)
            repo.saveAiGenerated("w7", aiDoc("ai dua"), aiMeta)
            val row = db.lyricsDao().get("w7")!!
            assertTrue(row.lrcText.contains("ai dua"))
            assertTrue(row.backupLrcText!!.contains("dari file"))
            assertEquals("FILE", row.baseOrigin)
        }
    }

    @Test fun undoReplace_swapsTextAndOrigin_andCanRedo() {
        runBlocking {
            db.songDao().upsert(song("w8"))
            db.lyricsDao().upsert(Lyrics("w8", "[00:01.00]dari file\n", "content://x", origin = "FILE"))
            val repo = lyricsRepo()
            repo.saveAiGenerated("w8", aiDoc("ai satu"), aiMeta, confirmedReplace = true)
            assertTrue(repo.undoReplace("w8"))
            val undone = db.lyricsDao().get("w8")!!
            assertEquals("FILE", undone.origin)
            assertTrue(undone.lrcText.contains("dari file"))
            assertTrue(undone.backupLrcText!!.contains("ai satu"))
            assertEquals("AI_GENERATED", undone.baseOrigin)
            // Buat ulang setelah urungkan: teks file tetap terjaga sebagai backup.
            repo.saveAiGenerated("w8", aiDoc("ai dua"), aiMeta, confirmedReplace = true)
            val again = db.lyricsDao().get("w8")!!
            assertTrue(again.backupLrcText!!.contains("dari file"))
            // Ulangi (urungkan dua kali) kembali ke AI.
            assertTrue(repo.undoReplace("w8"))
            assertTrue(repo.undoReplace("w8"))
            assertEquals("AI_GENERATED", db.lyricsDao().get("w8")!!.origin)
        }
    }

    @Test fun undoReplace_withoutBackup_returnsFalseAndChangesNothing() {
        runBlocking {
            db.songDao().upsert(song("w9"))
            val repo = lyricsRepo()
            assertFalse(repo.undoReplace("w9"))
            repo.saveAiGenerated("w9", aiDoc(), aiMeta)
            assertFalse(repo.undoReplace("w9"))
            assertEquals("AI_GENERATED", db.lyricsDao().get("w9")!!.origin)
        }
    }

    @Test fun lrcFile_onDisk_isNeverModifiedByAiReplaceAndUndo() {
        runBlocking {
            val ctx = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext
            val file = java.io.File(ctx.cacheDir, "uji_hash.lrc")
            file.writeText("[00:01.00]dari file fisik\n", Charsets.UTF_8)
            fun sha(): String = java.security.MessageDigest.getInstance("SHA-256")
                .digest(file.readBytes()).joinToString("") { "%02x".format(it) }
            val before = sha()
            try {
                db.songDao().upsert(song("w10"))
                db.lyricsDao().upsert(Lyrics("w10", file.readText(), android.net.Uri.fromFile(file).toString(), origin = "FILE"))
                val repo = lyricsRepo()
                repo.saveAiGenerated("w10", aiDoc(), aiMeta, confirmedReplace = true)
                assertEquals(before, sha())
                assertTrue(repo.undoReplace("w10"))
                assertEquals(before, sha())
                assertTrue(repo.undoReplace("w10"))
                assertEquals(before, sha())
            } finally {
                file.delete()
            }
        }
    }

    @Test fun settingsDao_delete_removesKey() {
        runBlocking {
            db.settingsDao().put(com.localify.app.data.local.entity.AppSetting("ai_replace_ok:x", "1"))
            db.settingsDao().delete("ai_replace_ok:x")
            assertNull(db.settingsDao().get("ai_replace_ok:x"))
        }
    }

    @Test fun saveAiGenerated_emptyDocument_isInvalidAndWritesNothing() {
        runBlocking {
            db.songDao().upsert(song("w6"))
            val repo = lyricsRepo()
            val empty = com.localify.app.domain.model.LyricsDocument(emptyList(), isSynced = true)
            assertEquals(com.localify.app.domain.repository.WriteResult.INVALID, repo.saveAiGenerated("w6", empty, aiMeta))
            assertNull(db.lyricsDao().get("w6"))
        }
    }

    // ---- Phase 9.0-S2: pengecualian aturan folder (isExcluded) ----

    @Test fun excluded_hiddenFromLibraryLists_butKeptInFavoritesAndPlaylists() {
        runBlocking {
            val artistId = db.artistDao().insert(Artist(name = "A", normalizedName = "a"))
            db.songDao().upsert(song("ok", artistId = artistId))
            db.songDao().upsert(song("ex", artistId = artistId))
            db.favoriteDao().add(Favorite("ex"))
            val playlistId = db.playlistDao().insert(Playlist(name = "P"))
            db.playlistDao().appendSong(playlistId, "ex")

            db.songDao().setExcluded(listOf("ex"), true)

            assertEquals(listOf("ok"), db.songDao().observeAll().first().map { it.id })
            assertEquals(listOf("ok"), db.songDao().observeByArtist(artistId).first().map { it.id })
            assertEquals(listOf("ok"), db.songDao().search("Lagu").first().map { it.id })
            assertEquals(1, db.artistDao().observeRows().first().single().trackCount)
            // Favorit dan playlist: tetap ada, tampil sebagai tidak tersedia.
            val fav = db.songDao().observeFavorites().first().single()
            assertEquals("ex", fav.id)
            assertTrue(fav.isMissing)
            val inPlaylist = db.songDao().observeByPlaylist(playlistId).first().single()
            assertTrue(inPlaylist.isMissing)
            assertEquals(listOf("ex"), db.favoriteDao().getIds())
            // Baris dan relasi utuh.
            assertNotNull(db.songDao().getById("ex"))
        }
    }

    @Test fun excluded_released_returnsToNormal() {
        runBlocking {
            db.songDao().upsert(song("ex"))
            db.favoriteDao().add(Favorite("ex"))
            db.songDao().setExcluded(listOf("ex"), true)
            db.songDao().setExcluded(listOf("ex"), false)
            assertEquals(listOf("ex"), db.songDao().observeAll().first().map { it.id })
            assertFalse(db.songDao().observeFavorites().first().single().isMissing)
        }
    }

    @Test fun excluded_notPickedByRandomOrRecommendations() {
        runBlocking {
            db.songDao().upsert(song("ok"))
            db.songDao().upsert(song("ex"))
            db.songDao().setExcluded(listOf("ex"), true)
            assertEquals(listOf("ok"), db.songDao().getRandom(10).map { it.id })
            assertEquals(listOf("ok"), db.songDao().getRandomNeverPlayed(10).map { it.id })
            assertEquals(listOf("ok"), db.songDao().observeNeverPlayed(10).first().map { it.id })
            assertEquals(listOf("ok"), db.songDao().observeRecentlyAdded(10).first().map { it.id })
            assertTrue(db.songDao().getRandomRadioCandidates("zzz", 10).map { it.id }.none { it == "ex" })
        }
    }

    @Test fun excluded_notInPlayedListsOrStats() {
        runBlocking {
            db.songDao().upsert(song("ok"))
            db.songDao().upsert(song("ex"))
            db.playHistoryDao().insert(PlayHistory(songId = "ok"))
            db.playHistoryDao().insert(PlayHistory(songId = "ex"))
            db.songDao().setExcluded(listOf("ex"), true)
            assertEquals(listOf("ok"), db.songDao().observeRecentlyPlayed(10).first().map { it.id })
            assertEquals(listOf("ok"), db.songDao().observeMostPlayed(10).first().map { it.id })
            assertEquals(listOf("Lagu ok"), db.playHistoryDao().observeTopSongs(0L, 10).first().map { it.name })
        }
    }

    @Test fun excluded_folderCountIgnoresExcluded() {
        runBlocking {
            val folderId = db.folderDao().insert(Folder(treeUri = "content://tree", displayName = "F"))
            db.songDao().upsert(song("a", folderId = folderId))
            db.songDao().upsert(song("b", folderId = folderId))
            db.songDao().setExcluded(listOf("b"), true)
            assertEquals(1, db.folderDao().observeRows().first().single().trackCount)
        }
    }

    @Test fun excluded_upsertKeepsFlag_whenCallerCopiesOldValue() {
        runBlocking {
            db.songDao().upsert(song("a"))
            db.songDao().setExcluded(listOf("a"), true)
            val old = db.songDao().getById("a")!!
            db.songDao().upsert(old.copy(title = "Baru"))
            assertTrue(db.songDao().getById("a")!!.isExcluded)
        }
    }

    @Test fun folderRules_duplicateIgnored_andDeletable() {
        runBlocking {
            val dao = db.folderRuleDao()
            val first = dao.insert(com.localify.app.data.local.entity.FolderRuleEntity(path = "download/", scope = 3, label = "Download"))
            val dup = dao.insert(com.localify.app.data.local.entity.FolderRuleEntity(path = "download/", scope = 3, label = "lain"))
            assertTrue(first > 0)
            assertEquals(-1L, dup)
            // Cakupan berbeda = aturan berbeda.
            assertTrue(dao.insert(com.localify.app.data.local.entity.FolderRuleEntity(path = "download/", scope = 1, label = "Audio")) > 0)
            assertEquals(2, dao.getAll().size)
            dao.delete(first)
            assertEquals(1, dao.getAll().size)
        }
    }
}
