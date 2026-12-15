package com.localify.app.data.local

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

// Uji ini berjalan di HP/emulator: connectedAndroidTest.
@RunWith(AndroidJUnit4::class)
class LocalifyMigrationTest {

    private val dbName = "migration-test"

    @get:Rule
    val helper: MigrationTestHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        LocalifyDatabase::class.java
    )

    @Test
    fun migrate1To2_keepsOldLyrics_andSetsDefaults() {
        val old = helper.createDatabase(dbName, 1)
        old.execSQL("PRAGMA foreign_keys=OFF")
        old.execSQL("INSERT INTO lyrics (songId, lrcText, sourceUri, updatedAt) VALUES ('song-1', '[00:01.00]satu', NULL, 12345)")
        old.execSQL("INSERT INTO lyrics (songId, lrcText, sourceUri, updatedAt) VALUES ('song-2', '[00:02.00]dua', 'content://lrc', 67890)")
        old.close()

        val migrated = helper.runMigrationsAndValidate(dbName, 2, true, MIGRATION_1_2)

        val cursor = migrated.query(
            "SELECT songId, lrcText, origin, hasWordTiming, createdAt FROM lyrics ORDER BY songId"
        )
        cursor.moveToFirst()
        assertEquals("song-1", cursor.getString(0))
        assertEquals("[00:01.00]satu", cursor.getString(1))
        assertEquals("FILE", cursor.getString(2))
        assertEquals(0, cursor.getInt(3))
        assertEquals(0L, cursor.getLong(4))

        cursor.moveToNext()
        assertEquals("song-2", cursor.getString(0))
        assertEquals("[00:02.00]dua", cursor.getString(1))
        assertEquals("FILE", cursor.getString(2))

        cursor.close()
        migrated.close()
    }

    private val safUri = "content://com.android.externalstorage.documents/tree/primary%3AMusic/document/primary%3AMusic%2FRock%2FA.mp3"
    private val cloudUri = "content://com.android.providers.downloads.documents/document/msf%3A12"

    private fun insertV2Song(db: androidx.sqlite.db.SupportSQLiteDatabase, id: String, uri: String) {
        db.execSQL(
            "INSERT INTO songs (id, title, uri, durationMs, sizeBytes, lastModified, dateAdded, isMissing) " +
                "VALUES ('$id', 'T $id', '$uri', 1000, 10, 5, 7, 0)"
        )
    }

    @Test
    fun migrate2To3_keepsRowsAndRelations_backfillsKey() {
        val old = helper.createDatabase(dbName, 2)
        old.execSQL("PRAGMA foreign_keys=OFF")
        insertV2Song(old, "s-saf", safUri)
        insertV2Song(old, "s-cloud", cloudUri)
        old.execSQL("INSERT INTO favorites (songId, addedAt) VALUES ('s-saf', 1)")
        old.execSQL("INSERT INTO app_settings (`key`, value) VALUES ('lyrics_offset_ms:s-saf', '500')")
        old.close()

        val migrated = helper.runMigrationsAndValidate(dbName, 3, true, MIGRATION_2_3)

        migrated.query("SELECT id, uri, title, canonicalKey, volumeName, relativePath, mediaStoreId, isExcluded, sourceFlags FROM songs ORDER BY id").use { c ->
            assertEquals(2, c.count)
            c.moveToFirst() // s-cloud
            assertEquals("s-cloud", c.getString(0))
            assertEquals(cloudUri, c.getString(1))
            assertTrue(c.isNull(3))
            assertTrue(c.isNull(4))
            assertEquals(0, c.getInt(7))
            assertEquals(1, c.getInt(8))
            c.moveToNext() // s-saf
            assertEquals("s-saf", c.getString(0))
            assertEquals(safUri, c.getString(1))
            assertEquals("T s-saf", c.getString(2))
            assertEquals("primary|music/rock/a.mp3", c.getString(3))
            assertEquals("primary", c.getString(4))
            assertEquals("music/rock/", c.getString(5))
            assertTrue(c.isNull(6))
            assertEquals(0, c.getInt(7))
            assertEquals(1, c.getInt(8))
        }
        migrated.query("SELECT COUNT(*) FROM favorites WHERE songId = 's-saf'").use { c -> c.moveToFirst(); assertEquals(1, c.getInt(0)) }
        migrated.query("SELECT value FROM app_settings WHERE `key` = 'lyrics_offset_ms:s-saf'").use { c -> c.moveToFirst(); assertEquals("500", c.getString(0)) }
        // Tabel folder_rules ada dan kosong (daftar aturan kosong secara bawaan, D2).
        migrated.query("SELECT COUNT(*) FROM folder_rules").use { c -> c.moveToFirst(); assertEquals(0, c.getInt(0)) }
        migrated.close()
    }

    @Test
    fun migrate3To4_addsVideosTable_keepsEverythingElse() {
        val old = helper.createDatabase(dbName, 3)
        old.execSQL("PRAGMA foreign_keys=OFF")
        insertV2Song(old, "s1", safUri)
        old.execSQL("INSERT INTO favorites (songId, addedAt) VALUES ('s1', 1)")
        old.close()

        val migrated = helper.runMigrationsAndValidate(dbName, 4, true, MIGRATION_3_4)

        migrated.query("SELECT COUNT(*) FROM songs").use { c -> c.moveToFirst(); assertEquals(1, c.getInt(0)) }
        migrated.query("SELECT COUNT(*) FROM favorites").use { c -> c.moveToFirst(); assertEquals(1, c.getInt(0)) }
        migrated.execSQL("INSERT INTO videos (id, uri, title, dateAdded) VALUES ('v1', 'content://v', 'V', 5)")
        migrated.query("SELECT lastPositionMs, playable, isExcluded, sourceFlags, durationMs FROM videos WHERE id = 'v1'").use { c ->
            c.moveToFirst()
            assertEquals(0L, c.getLong(0)); assertEquals(1, c.getInt(1)); assertEquals(0, c.getInt(2)); assertEquals(2, c.getInt(3)); assertEquals(0L, c.getLong(4))
        }
        migrated.close()
    }

    @Test
    fun migrate4To5_addsPlayColumns_keepsVideoData() {
        val old = helper.createDatabase(dbName, 4)
        old.execSQL("INSERT INTO videos (id, uri, title, dateAdded, lastPositionMs) VALUES ('v1', 'content://v', 'V', 5, 7000)")
        old.close()

        val migrated = helper.runMigrationsAndValidate(dbName, 5, true, MIGRATION_4_5)

        migrated.query("SELECT lastPositionMs, playCount, lastPlayedAt FROM videos WHERE id = 'v1'").use { c ->
            c.moveToFirst()
            assertEquals(7000L, c.getLong(0)); assertEquals(0, c.getInt(1)); assertEquals(0L, c.getLong(2))
        }
        migrated.close()
    }

    @Test
    fun migrate5To6_addsVideoPlayHistory_keepsVideos() {
        val old = helper.createDatabase(dbName, 5)
        old.execSQL("INSERT INTO videos (id, uri, title, dateAdded, playCount) VALUES ('v1', 'content://v', 'V', 5, 3)")
        old.close()

        val migrated = helper.runMigrationsAndValidate(dbName, 6, true, MIGRATION_5_6)

        migrated.query("SELECT playCount FROM videos WHERE id = 'v1'").use { c -> c.moveToFirst(); assertEquals(3, c.getInt(0)) }
        migrated.execSQL("INSERT INTO video_play_history (videoId, playedAt) VALUES ('v1', 99)")
        migrated.query("SELECT COUNT(*) FROM video_play_history").use { c -> c.moveToFirst(); assertEquals(1, c.getInt(0)) }
        migrated.close()
    }

    @Test
    fun migrate6To7_addsSubtitleTables_keepsData() {
        val old = helper.createDatabase(dbName, 6)
        old.execSQL("INSERT INTO videos (id, uri, title, dateAdded, playCount) VALUES ('v1', 'content://v', 'V', 5, 2)")
        old.close()

        val migrated = helper.runMigrationsAndValidate(dbName, 7, true, MIGRATION_6_7)

        migrated.query("SELECT playCount FROM videos WHERE id = 'v1'").use { c -> c.moveToFirst(); assertEquals(2, c.getInt(0)) }
        migrated.execSQL("INSERT INTO subtitles (mediaKey, name, format, content, createdAt) VALUES ('k', 'a.srt', 'srt', '1', 1)")
        migrated.execSQL("INSERT INTO video_subtitle_prefs (mediaKey, subtitleId, embeddedKey) VALUES ('k', 1, NULL)")
        migrated.query("SELECT offsetMs, enabled FROM video_subtitle_prefs WHERE mediaKey = 'k'").use { c ->
            c.moveToFirst(); assertEquals(0L, c.getLong(0)); assertEquals(1, c.getInt(1))
        }
        migrated.close()
    }

    @Test
    fun migrate7To8_addsVideoSongLinks_keepsData() {
        val old = helper.createDatabase(dbName, 7)
        old.execSQL("INSERT INTO video_subtitle_prefs (mediaKey, subtitleId, embeddedKey) VALUES ('k', NULL, NULL)")
        old.close()

        val migrated = helper.runMigrationsAndValidate(dbName, 8, true, MIGRATION_7_8)

        migrated.query("SELECT COUNT(*) FROM video_subtitle_prefs").use { c -> c.moveToFirst(); assertEquals(1, c.getInt(0)) }
        migrated.execSQL("INSERT INTO video_song_links (videoKey, songKey, status, createdAt) VALUES ('v', 's', 'linked', 1)")
        migrated.query("SELECT status FROM video_song_links WHERE videoKey = 'v'").use { c -> c.moveToFirst(); assertEquals("linked", c.getString(0)) }
        migrated.close()
    }

    @Test
    fun migrate8To9_addsVideoBookmarks_keepsData() {
        val old = helper.createDatabase(dbName, 8)
        old.execSQL("INSERT INTO video_song_links (videoKey, songKey, status, createdAt) VALUES ('v', 's', 'linked', 1)")
        old.close()

        val migrated = helper.runMigrationsAndValidate(dbName, 9, true, MIGRATION_8_9)

        migrated.query("SELECT COUNT(*) FROM video_song_links").use { c -> c.moveToFirst(); assertEquals(1, c.getInt(0)) }
        migrated.execSQL("INSERT INTO video_bookmarks (videoKey, positionMs, name, createdAt) VALUES ('v', 5000, '', 1)")
        migrated.query("SELECT positionMs FROM video_bookmarks WHERE videoKey = 'v'").use { c -> c.moveToFirst(); assertEquals(5000L, c.getLong(0)) }
        migrated.close()
    }


    @Test
    fun migrate9To10_addsAllowColumn_oldRulesStayDeny() {
        val old = helper.createDatabase(dbName, 9)
        old.execSQL("INSERT INTO folder_rules (volume, path, scope, label, createdAt) VALUES ('', 'download/', 3, 'download', 1)")
        old.close()

        val migrated = helper.runMigrationsAndValidate(dbName, 10, true, MIGRATION_9_10)

        migrated.query("SELECT allow FROM folder_rules WHERE path = 'download/'").use { c -> c.moveToFirst(); assertEquals(0, c.getInt(0)) }
        migrated.execSQL("INSERT INTO folder_rules (volume, path, scope, label, createdAt, allow) VALUES ('primary', 'music/keep/', 3, 'k', 1, 1)")
        migrated.query("SELECT allow FROM folder_rules WHERE path = 'music/keep/'").use { c -> c.moveToFirst(); assertEquals(1, c.getInt(0)) }
        migrated.close()
    }
    @Test
    fun migrate10To11_addsVideoPlaylistTables_seedsSystemLists_andKeepsMusicPlaylists() {
        val old = helper.createDatabase(dbName, 10)
        old.execSQL("INSERT INTO playlists (id, name, createdAt) VALUES (1, 'Musik Saya', 1)")
        old.close()

        val migrated = helper.runMigrationsAndValidate(dbName, 11, true, MIGRATION_10_11)

        migrated.query("SELECT COUNT(*) FROM video_playlists WHERE systemKey IS NOT NULL").use { c -> c.moveToFirst(); assertEquals(5, c.getInt(0)) }
        migrated.query("SELECT name FROM playlists WHERE id = 1").use { c -> c.moveToFirst(); assertEquals("Musik Saya", c.getString(0)) }
        migrated.execSQL("INSERT INTO video_playlists (name, createdAt) VALUES ('Baru', 1)")
        migrated.execSQL("INSERT INTO video_playlist_items (playlistId, videoId, position, addedAt) VALUES (6, 'v1', 0, 1)")
        migrated.execSQL("INSERT INTO video_favorites (videoId, addedAt) VALUES ('v1', 1)")
        migrated.query("SELECT COUNT(*) FROM video_playlist_items").use { c -> c.moveToFirst(); assertEquals(1, c.getInt(0)) }
        migrated.query("SELECT COUNT(*) FROM video_favorites").use { c -> c.moveToFirst(); assertEquals(1, c.getInt(0)) }
        migrated.close()
    }
    @Test
    fun migrate1To3_chain_works() {
        val old = helper.createDatabase(dbName, 1)
        old.execSQL(
            "INSERT INTO songs (id, title, uri, durationMs, sizeBytes, lastModified, dateAdded, isMissing) " +
                "VALUES ('x', 'X', '$safUri', 1, 1, 1, 1, 0)"
        )
        old.close()
        val migrated = helper.runMigrationsAndValidate(dbName, 10, true, MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10)
        migrated.query("SELECT canonicalKey FROM songs WHERE id = 'x'").use { c ->
            c.moveToFirst(); assertEquals("primary|music/rock/a.mp3", c.getString(0))
        }
        migrated.close()
    }
}
