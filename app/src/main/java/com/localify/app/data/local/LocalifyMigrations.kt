package com.localify.app.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.localify.app.domain.scanner.CanonicalKey

// Migrasi 2 -> 3 (Phase 9.0): kolom lokasi + pengecualian pada songs, tabel folder_rules, dan backfill kunci
// kanonik baris SAF. Hanya menambah; id dan uri lagu TIDAK berubah. Tanpa DROP atau rename.
val MIGRATION_2_3: Migration = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE songs ADD COLUMN canonicalKey TEXT")
        db.execSQL("ALTER TABLE songs ADD COLUMN mediaStoreId INTEGER")
        db.execSQL("ALTER TABLE songs ADD COLUMN volumeName TEXT")
        db.execSQL("ALTER TABLE songs ADD COLUMN relativePath TEXT")
        db.execSQL("ALTER TABLE songs ADD COLUMN isExcluded INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE songs ADD COLUMN sourceFlags INTEGER NOT NULL DEFAULT 1")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_songs_canonicalKey ON songs (canonicalKey)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_songs_isExcluded ON songs (isExcluded)")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS folder_rules (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                volume TEXT NOT NULL DEFAULT '',
                path TEXT NOT NULL,
                scope INTEGER NOT NULL,
                label TEXT NOT NULL,
                presetKey TEXT,
                createdAt INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_folder_rules_volume_path_scope ON folder_rules (volume, path, scope)")

        // Backfill: kunci kanonik dari URI dokumen SAF (penyedia selain penyimpanan eksternal tetap NULL).
        val updates = ArrayList<Triple<String, CanonicalKey.Location, String>>()
        db.query("SELECT id, uri FROM songs").use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0)
                val loc = CanonicalKey.locationFromSafUri(c.getString(1)) ?: continue
                updates += Triple(id, loc, loc.key)
            }
        }
        for ((id, loc, key) in updates) {
            db.execSQL(
                "UPDATE songs SET canonicalKey = ?, volumeName = ?, relativePath = ? WHERE id = ?",
                arrayOf<Any>(key, loc.volume, loc.relativePath, id)
            )
        }
    }
}

// Migrasi 1 -> 2: hanya tambah kolom dan tambah tabel. Tidak ada DROP atau rename.
val MIGRATION_1_2: Migration = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE lyrics ADD COLUMN origin TEXT NOT NULL DEFAULT 'FILE'")
        db.execSQL("ALTER TABLE lyrics ADD COLUMN language TEXT")
        db.execSQL("ALTER TABLE lyrics ADD COLUMN generator TEXT")
        db.execSQL("ALTER TABLE lyrics ADD COLUMN hasWordTiming INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE lyrics ADD COLUMN timingQuality TEXT")
        db.execSQL("ALTER TABLE lyrics ADD COLUMN createdAt INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE lyrics ADD COLUMN backupLrcText TEXT")
        db.execSQL("ALTER TABLE lyrics ADD COLUMN baseOrigin TEXT")

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS ai_jobs (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                kind TEXT NOT NULL,
                mediaType TEXT NOT NULL,
                mediaId TEXT NOT NULL,
                status TEXT NOT NULL,
                modelId TEXT NOT NULL,
                language TEXT,
                progress INTEGER NOT NULL DEFAULT 0,
                attempts INTEGER NOT NULL DEFAULT 0,
                error TEXT,
                queuedAt INTEGER NOT NULL,
                finishedAt INTEGER
            )
            """.trimIndent()
        )
    }
}

// Migrasi 3 -> 4 (Phase 9.1): hanya menambah tabel videos. Tabel lain tidak disentuh.
val MIGRATION_3_4: Migration = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS videos (
                id TEXT NOT NULL PRIMARY KEY,
                uri TEXT NOT NULL,
                title TEXT NOT NULL,
                mimeType TEXT,
                durationMs INTEGER NOT NULL DEFAULT 0,
                width INTEGER NOT NULL DEFAULT 0,
                height INTEGER NOT NULL DEFAULT 0,
                sizeBytes INTEGER NOT NULL DEFAULT 0,
                lastModified INTEGER NOT NULL DEFAULT 0,
                dateAdded INTEGER NOT NULL,
                isMissing INTEGER NOT NULL DEFAULT 0,
                isExcluded INTEGER NOT NULL DEFAULT 0,
                sourceFlags INTEGER NOT NULL DEFAULT 2,
                canonicalKey TEXT,
                mediaStoreId INTEGER,
                volumeName TEXT,
                relativePath TEXT,
                folderId INTEGER,
                lastPositionMs INTEGER NOT NULL DEFAULT 0,
                playable INTEGER NOT NULL DEFAULT 1,
                unsupportedReason TEXT,
                thumbnailPath TEXT
            )
            """.trimIndent()
        )
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_videos_uri ON videos (uri)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_videos_canonicalKey ON videos (canonicalKey)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_videos_isExcluded ON videos (isExcluded)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_videos_title ON videos (title)")
    }
}

// Migrasi 4 -> 5 (Phase 9.3): hanya menambah dua kolom di videos (hitungan putar dan waktu putar terakhir).
val MIGRATION_4_5: Migration = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE videos ADD COLUMN playCount INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE videos ADD COLUMN lastPlayedAt INTEGER NOT NULL DEFAULT 0")
    }
}

// Migrasi 5 -> 6 (Phase 9.3, statistik video): hanya menambah tabel video_play_history (riwayat putar video). Tanpa FK.
val MIGRATION_5_6: Migration = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS video_play_history (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, videoId TEXT NOT NULL, playedAt INTEGER NOT NULL)"
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_video_play_history_videoId ON video_play_history (videoId)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_video_play_history_playedAt ON video_play_history (playedAt)")
    }
}

// Migrasi 6 -> 7 (Phase 9.4, subtitle): hanya menambah dua tabel (subtitles, video_subtitle_prefs). Tanpa FK.
val MIGRATION_6_7: Migration = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS subtitles (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, mediaKey TEXT NOT NULL, name TEXT NOT NULL, " +
                "format TEXT NOT NULL, content TEXT NOT NULL, createdAt INTEGER NOT NULL)"
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_subtitles_mediaKey ON subtitles (mediaKey)")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS video_subtitle_prefs (" +
                "mediaKey TEXT NOT NULL PRIMARY KEY, subtitleId INTEGER, embeddedKey TEXT, " +
                "offsetMs INTEGER NOT NULL DEFAULT 0, enabled INTEGER NOT NULL DEFAULT 1)"
        )
    }
}

// Migrasi 7 -> 8 (Phase 9.5, lirik sebagai subtitle): hanya menambah satu tabel (video_song_links). Tanpa FK.
val MIGRATION_7_8: Migration = object : Migration(7, 8) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS video_song_links (" +
                "videoKey TEXT NOT NULL, songKey TEXT NOT NULL, status TEXT NOT NULL, createdAt INTEGER NOT NULL, " +
                "PRIMARY KEY(videoKey, songKey))"
        )
    }
}

// Migrasi 8 -> 9 (Phase 9.6, bookmark video): hanya menambah satu tabel (video_bookmarks). Tanpa FK.
val MIGRATION_8_9: Migration = object : Migration(8, 9) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS video_bookmarks (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, videoKey TEXT NOT NULL, positionMs INTEGER NOT NULL, " +
                "name TEXT NOT NULL, createdAt INTEGER NOT NULL)"
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_video_bookmarks_videoKey ON video_bookmarks (videoKey)")
    }
}

// Migrasi 9 -> 10 (izin folder berpewarisan): satu kolom `allow` pada folder_rules (0 = kecualikan = perilaku lama, 1 = izinkan eksplisit). Data lama tidak berubah.
val MIGRATION_9_10: Migration = object : Migration(9, 10) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE folder_rules ADD COLUMN allow INTEGER NOT NULL DEFAULT 0")
    }
}

// Migrasi 10 -> 11 (Playlist Video): hanya menambah tabel video_playlists, video_playlist_items, video_favorites dan menyemai lima playlist bawaan.
// Tabel playlists/playlist_songs (Music Library) dan data video tidak disentuh.
val MIGRATION_10_11: Migration = object : Migration(10, 11) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS video_playlists (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, systemKey TEXT, createdAt INTEGER NOT NULL, " +
                "coverMode TEXT, coverPath TEXT, sortMode TEXT, sessionsStarted INTEGER NOT NULL DEFAULT 0, sessionsCompleted INTEGER NOT NULL DEFAULT 0)"
        )
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_video_playlists_systemKey ON video_playlists (systemKey)")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS video_playlist_items (" +
                "playlistId INTEGER NOT NULL, videoId TEXT NOT NULL, position INTEGER NOT NULL, addedAt INTEGER NOT NULL, " +
                "PRIMARY KEY(playlistId, videoId), FOREIGN KEY(playlistId) REFERENCES video_playlists(id) ON UPDATE NO ACTION ON DELETE CASCADE)"
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_video_playlist_items_playlistId_position ON video_playlist_items (playlistId, position)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_video_playlist_items_videoId ON video_playlist_items (videoId)")
        db.execSQL("CREATE TABLE IF NOT EXISTS video_favorites (videoId TEXT NOT NULL PRIMARY KEY, addedAt INTEGER NOT NULL)")
        val now = System.currentTimeMillis()
        listOf(
            "MOST_PLAYED" to "Paling Sering Diputar", "FAVORITES" to "Favorit", "CONTINUE" to "Lanjutkan Menonton",
            "RECENT" to "Baru Ditambahkan", "WATCH_LATER" to "Tonton Nanti"
        ).forEach { (key, name) ->
            db.execSQL("INSERT OR IGNORE INTO video_playlists (name, systemKey, createdAt) VALUES ('$name', '$key', $now)")
        }
    }
}

// Migrasi 11 -> 12 (Tag Editor, Simpan Lokal): hanya menambah tabel tag_overrides. Tabel lain dan data tidak disentuh.
val MIGRATION_11_12: Migration = object : Migration(11, 12) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS tag_overrides (" +
                "canonicalKey TEXT NOT NULL, title TEXT, artist TEXT, album TEXT, albumArtist TEXT, genre TEXT, year INTEGER, trackNumber INTEGER, " +
                "updatedAt INTEGER NOT NULL, PRIMARY KEY(canonicalKey))"
        )
    }
}

// Migrasi 12 -> 13 (History): hanya menambah tabel watch_history (+ indeks unik jenis/media/hari dan indeks waktu). Tabel lain dan data tidak disentuh.
val MIGRATION_12_13: Migration = object : Migration(12, 13) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS watch_history (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, type TEXT NOT NULL, mediaId TEXT NOT NULL, isShorts INTEGER NOT NULL, " +
                "day INTEGER NOT NULL, playedAt INTEGER NOT NULL, title TEXT NOT NULL, subtitle TEXT, artworkPath TEXT)"
        )
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_watch_history_type_mediaId_day ON watch_history (type, mediaId, day)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_watch_history_playedAt ON watch_history (playedAt)")
    }
}

// Migrasi 13 -> 14 (History: total harian): kolom plays (jumlah putar per media per hari; baris lama = 1) + indeks day untuk agregat harian. Data tidak berubah.
val MIGRATION_13_14: Migration = object : Migration(13, 14) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE watch_history ADD COLUMN plays INTEGER NOT NULL DEFAULT 1")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_watch_history_day ON watch_history (day)")
    }
}
