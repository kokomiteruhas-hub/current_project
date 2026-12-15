package com.localify.app.data.backup

import android.database.Cursor
import androidx.sqlite.db.SupportSQLiteDatabase
import com.localify.app.data.local.LocalifyDatabase
import com.localify.app.data.local.SettingKeys
import com.localify.app.data.local.dao.SettingsDao
import com.localify.app.data.local.entity.AppSetting
import com.localify.app.domain.backup.BackupBookmark
import com.localify.app.domain.backup.BackupData
import com.localify.app.domain.backup.BackupFavorite
import com.localify.app.domain.backup.BackupHistoryEntry
import com.localify.app.domain.backup.BackupPlaylist
import com.localify.app.domain.backup.BackupSettings
import com.localify.app.domain.backup.BackupVideoPlaylist
import com.localify.app.domain.backup.BackupVideoStat
import com.localify.app.domain.backup.BackupWatchEntry
import com.localify.app.domain.backup.MediaRef
import com.localify.app.domain.backup.RestoreSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.Callable
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Backup & Restore JSON (Phase 10.6). Memakai tabel yang sudah ada (tanpa skema/migrasi baru) lewat SQL langsung dalam satu transaksi.
 * Restore = Merge saja: hanya menambah yang belum ada, tidak pernah menghapus data. Item musik/video dipetakan lewat canonicalKey (lalu uri persis sama);
 * yang medianya tidak ditemukan dilewati (tetap ada di berkas backup). Bookmark video tidak memakai FK sehingga selalu dipulihkan.
 */
@Singleton
class BackupRepository @Inject constructor(private val db: LocalifyDatabase, private val settings: SettingsDao) {

    suspend fun lastBackupAt(): Long? = settings.get(SettingKeys.BACKUP_LAST_AT)?.toLongOrNull()

    suspend fun markBackedUp(now: Long) = settings.put(AppSetting(SettingKeys.BACKUP_LAST_AT, now.toString()))

    /** Membaca database (tanpa mengubahnya) menjadi [BackupData]. */
    suspend fun snapshot(now: Long): BackupData = withContext(Dispatchers.IO) {
        val h = db.openHelper.readableDatabase
        val songRef = HashMap<String, MediaRef>()
        h.rows("SELECT id, canonicalKey, uri FROM songs") { songRef[it.getString(0)] = MediaRef(it.str(1), it.str(2)) }
        val videoRef = HashMap<String, MediaRef>()
        h.rows("SELECT id, canonicalKey, uri FROM videos") { videoRef[it.getString(0)] = MediaRef(it.str(1), it.str(2)) }

        val songFav = ArrayList<BackupFavorite>()
        h.rows("SELECT songId, addedAt FROM favorites ORDER BY addedAt") { c -> songRef[c.getString(0)]?.let { songFav += BackupFavorite(it, c.getLong(1)) } }

        val plItems = HashMap<Long, MutableList<MediaRef>>()
        h.rows("SELECT playlistId, songId FROM playlist_songs ORDER BY playlistId, position") { c ->
            songRef[c.getString(1)]?.let { plItems.getOrPut(c.getLong(0)) { ArrayList() } += it }
        }
        val playlists = ArrayList<BackupPlaylist>()
        h.rows("SELECT id, name, createdAt FROM playlists ORDER BY id") { c ->
            playlists += BackupPlaylist(c.getString(1), c.getLong(2), plItems[c.getLong(0)].orEmpty())
        }
        val songHist = ArrayList<BackupHistoryEntry>()
        h.rows("SELECT songId, playedAt FROM play_history ORDER BY playedAt") { c -> songRef[c.getString(0)]?.let { songHist += BackupHistoryEntry(it, c.getLong(1)) } }

        val videoFav = ArrayList<BackupFavorite>()
        h.rows("SELECT videoId, addedAt FROM video_favorites ORDER BY addedAt") { c -> videoRef[c.getString(0)]?.let { videoFav += BackupFavorite(it, c.getLong(1)) } }
        val vplItems = HashMap<Long, MutableList<MediaRef>>()
        h.rows("SELECT playlistId, videoId FROM video_playlist_items ORDER BY playlistId, position") { c ->
            videoRef[c.getString(1)]?.let { vplItems.getOrPut(c.getLong(0)) { ArrayList() } += it }
        }
        val videoPlaylists = ArrayList<BackupVideoPlaylist>()
        h.rows("SELECT id, name, systemKey, createdAt, sortMode, sessionsStarted, sessionsCompleted FROM video_playlists ORDER BY id") { c ->
            videoPlaylists += BackupVideoPlaylist(c.getString(1), c.str(2), c.getLong(3), c.str(4), c.getInt(5), c.getInt(6), vplItems[c.getLong(0)].orEmpty())
        }
        val videoHist = ArrayList<BackupHistoryEntry>()
        h.rows("SELECT videoId, playedAt FROM video_play_history ORDER BY playedAt") { c -> videoRef[c.getString(0)]?.let { videoHist += BackupHistoryEntry(it, c.getLong(1)) } }
        val stats = ArrayList<BackupVideoStat>()
        h.rows("SELECT id, playCount, lastPlayedAt, lastPositionMs FROM videos WHERE playCount > 0 OR lastPlayedAt > 0 OR lastPositionMs > 0") { c ->
            videoRef[c.getString(0)]?.let { stats += BackupVideoStat(it, c.getInt(1), c.getLong(2), c.getLong(3)) }
        }
        val bookmarks = ArrayList<BackupBookmark>()
        h.rows("SELECT videoKey, positionMs, name, createdAt FROM video_bookmarks ORDER BY id") { c ->
            bookmarks += BackupBookmark(c.getString(0), c.getLong(1), c.getString(2) ?: "", c.getLong(3))
        }
        val cfg = LinkedHashMap<String, String>()
        h.rows("SELECT `key`, value FROM app_settings ORDER BY `key`") { c ->
            val k = c.getString(0)
            if (BackupSettings.isAllowed(k)) c.getString(1)?.takeIf { it.length <= BackupSettings.MAX_VALUE }?.let { cfg[k] = it }
        }
        val watch = ArrayList<BackupWatchEntry>()
        h.rows("SELECT type, mediaId, isShorts, day, playedAt, title, subtitle, plays FROM watch_history ORDER BY playedAt, id") { c ->
            val ref = (if (c.getString(0) == "VIDEO") videoRef else songRef)[c.getString(1)] ?: return@rows
            watch += BackupWatchEntry(c.getString(0), ref, c.getInt(2) != 0, c.getLong(3), c.getLong(4), c.getString(5) ?: "", c.str(6), c.getInt(7).coerceAtLeast(0))
        }
        BackupData(now, songFav, playlists, songHist, videoFav, videoPlaylists, videoHist, stats, bookmarks, cfg, watchHistory = watch)
    }

    /** Menerapkan [data] (sudah divalidasi oleh BackupCodec.decode) dengan Merge dalam SATU transaksi; gagal di tengah = tidak ada yang berubah. */
    suspend fun restore(data: BackupData): RestoreSummary = withContext(Dispatchers.IO) {
        db.runInTransaction(Callable { applyMerge(db.openHelper.writableDatabase, data) })
    }

    private fun applyMerge(w: SupportSQLiteDatabase, d: BackupData): RestoreSummary {
        val songKey = HashMap<String, String>(); val songUri = HashMap<String, String>()
        w.rows("SELECT id, canonicalKey, uri FROM songs") { c ->
            val id = c.getString(0); c.str(1)?.let { songKey.putIfAbsent(it, id) }; c.str(2)?.let { songUri.putIfAbsent(it, id) }
        }
        val videoKey = HashMap<String, String>(); val videoUri = HashMap<String, String>()
        w.rows("SELECT id, canonicalKey, uri FROM videos") { c ->
            val id = c.getString(0); c.str(1)?.let { videoKey.putIfAbsent(it, id) }; c.str(2)?.let { videoUri.putIfAbsent(it, id) }
        }
        fun song(r: MediaRef) = r.key?.let { songKey[it] } ?: r.uri?.let { songUri[it] }
        fun video(r: MediaRef) = r.key?.let { videoKey[it] } ?: r.uri?.let { videoUri[it] }

        var missing = 0; var dup = 0
        fun insert(sql: String, vararg args: Any?): Boolean {
            val st = w.compileStatement(sql)
            try {
                args.forEachIndexed { i, a ->
                    when (a) { null -> st.bindNull(i + 1); is String -> st.bindString(i + 1, a); is Int -> st.bindLong(i + 1, a.toLong()); is Long -> st.bindLong(i + 1, a); else -> error("tipe") }
                }
                return st.executeInsert() != -1L
            } finally { st.close() }
        }
        fun exists(sql: String, vararg args: String): Boolean { var f = false; w.query(sql, args).use { f = it.moveToFirst() }; return f }
        fun count(r: Boolean) { if (!r) dup++ }

        var songFav = 0
        for (f in d.songFavorites) { val id = song(f.ref); if (id == null) missing++ else if (insert("INSERT OR IGNORE INTO favorites(songId, addedAt) VALUES(?,?)", id, f.addedAt)) songFav++ else dup++ }

        var pl = 0; var plItems = 0
        for (p in d.playlists) {
            var pid = w.longOrNull("SELECT id FROM playlists WHERE name = ? ORDER BY id LIMIT 1", p.name)
            if (pid == null) { pid = w.insertRow("INSERT INTO playlists(name, createdAt) VALUES(?,?)", p.name, p.createdAt); pl++ }
            var next = w.longOrNull("SELECT COALESCE(MAX(position) + 1, 0) FROM playlist_songs WHERE playlistId = ?", pid.toString())?.toInt() ?: 0
            for (r in p.items) {
                val sid = song(r) ?: run { missing++; null } ?: continue
                if (insert("INSERT OR IGNORE INTO playlist_songs(playlistId, songId, position) VALUES(?,?,?)", pid, sid, next)) { next++; plItems++ } else dup++
            }
        }
        var songHist = 0
        for (e in d.songHistory) {
            val id = song(e.ref) ?: run { missing++; null } ?: continue
            if (exists("SELECT 1 FROM play_history WHERE songId = ? AND playedAt = ? LIMIT 1", id, e.playedAt.toString())) dup++
            else { insert("INSERT INTO play_history(songId, playedAt) VALUES(?,?)", id, e.playedAt); songHist++ }
        }

        var vFav = 0
        for (f in d.videoFavorites) { val id = video(f.ref); if (id == null) missing++ else if (insert("INSERT OR IGNORE INTO video_favorites(videoId, addedAt) VALUES(?,?)", id, f.addedAt)) vFav++ else dup++ }
        var vpl = 0; var vplItems = 0
        val now = System.currentTimeMillis()
        for (p in d.videoPlaylists) {
            var pid = if (p.systemKey != null) w.longOrNull("SELECT id FROM video_playlists WHERE systemKey = ?", p.systemKey)
            else w.longOrNull("SELECT id FROM video_playlists WHERE systemKey IS NULL AND name = ? ORDER BY id LIMIT 1", p.name)
            if (pid == null) {
                pid = w.insertRow("INSERT INTO video_playlists(name, systemKey, createdAt, coverMode, coverPath, sortMode, sessionsStarted, sessionsCompleted) VALUES(?,?,?,NULL,NULL,?,?,?)", p.name, p.systemKey, p.createdAt, p.sortMode, p.sessionsStarted, p.sessionsCompleted)
                vpl++
            } else {
                w.execSQL(
                    "UPDATE video_playlists SET sessionsStarted = MAX(sessionsStarted, ?), sessionsCompleted = MAX(sessionsCompleted, ?), sortMode = COALESCE(sortMode, ?) WHERE id = ?",
                    arrayOf<Any?>(p.sessionsStarted, p.sessionsCompleted, p.sortMode, pid)
                )
            }
            var next = (w.longOrNull("SELECT COALESCE(MAX(position), -1) FROM video_playlist_items WHERE playlistId = ?", pid.toString())?.toInt() ?: -1) + 1
            for (r in p.items) {
                val vid = video(r) ?: run { missing++; null } ?: continue
                if (insert("INSERT OR IGNORE INTO video_playlist_items(playlistId, videoId, position, addedAt) VALUES(?,?,?,?)", pid, vid, next, now)) { next++; vplItems++ } else dup++
            }
        }
        var vHist = 0
        for (e in d.videoHistory) {
            val id = video(e.ref) ?: run { missing++; null } ?: continue
            if (exists("SELECT 1 FROM video_play_history WHERE videoId = ? AND playedAt = ? LIMIT 1", id, e.playedAt.toString())) dup++
            else { insert("INSERT INTO video_play_history(videoId, playedAt) VALUES(?,?)", id, e.playedAt); vHist++ }
        }
        var vStats = 0
        for (s in d.videoStats) {
            val id = video(s.ref) ?: run { missing++; null } ?: continue
            w.execSQL(
                "UPDATE videos SET playCount = MAX(playCount, ?), lastPlayedAt = MAX(lastPlayedAt, ?), lastPositionMs = CASE WHEN lastPositionMs = 0 THEN ? ELSE lastPositionMs END WHERE id = ?",
                arrayOf<Any?>(s.playCount, s.lastPlayedAt, s.lastPositionMs, id)
            )
            vStats++
        }
        var bm = 0; var unavailable = 0
        for (b in d.bookmarks) {
            if (exists("SELECT 1 FROM video_bookmarks WHERE videoKey = ? AND positionMs = ? AND name = ? LIMIT 1", b.videoKey, b.positionMs.toString(), b.name)) { dup++; continue }
            insert("INSERT INTO video_bookmarks(videoKey, positionMs, name, createdAt) VALUES(?,?,?,?)", b.videoKey, b.positionMs, b.name, b.createdAt)
            bm++
            if (b.videoKey !in videoKey && !exists("SELECT 1 FROM videos WHERE id = ? LIMIT 1", b.videoKey)) unavailable++
        }
        // History: satu baris per (jenis, media, hari); sudah ada = hanya memajukan waktu terbaru (dan flag Shorts lengket), bukan baris baru.
        var watch = 0
        for (e in d.watchHistory) {
            val id = (if (e.type == "VIDEO") video(e.ref) else song(e.ref)) ?: run { missing++; null } ?: continue
            if (exists("SELECT 1 FROM watch_history WHERE type = ? AND mediaId = ? AND day = ? LIMIT 1", e.type, id, e.day.toString())) {
                w.execSQL(
                    "UPDATE watch_history SET playedAt = MAX(playedAt, ?), isShorts = (isShorts OR ?), plays = MAX(plays, ?) WHERE type = ? AND mediaId = ? AND day = ?",
                    arrayOf<Any?>(e.playedAt, if (e.isShorts) 1 else 0, e.plays, e.type, id, e.day)
                )
                dup++
            } else {
                insert("INSERT INTO watch_history(type, mediaId, isShorts, day, playedAt, title, subtitle, artworkPath, plays) VALUES(?,?,?,?,?,?,?,NULL,?)", e.type, id, if (e.isShorts) 1 else 0, e.day, e.playedAt, e.title, e.subtitle, e.plays)
                watch++
            }
        }
        var cfg = 0
        for ((k, v) in d.settings) {
            if (!BackupSettings.isAllowed(k)) continue
            w.execSQL("INSERT OR REPLACE INTO app_settings(`key`, value) VALUES(?, ?)", arrayOf<Any?>(k, v)); cfg++
        }
        return RestoreSummary(songFav, pl, plItems, songHist, vFav, vpl, vplItems, vHist, vStats, bm, cfg, missing, dup, unavailable, watch)
    }

    private fun Cursor.str(i: Int): String? = if (isNull(i)) null else getString(i)

    private inline fun SupportSQLiteDatabase.rows(sql: String, f: (Cursor) -> Unit) { query(sql).use { while (it.moveToNext()) f(it) } }

    private fun SupportSQLiteDatabase.longOrNull(sql: String, vararg args: String): Long? =
        query(sql, args).use { if (it.moveToFirst() && !it.isNull(0)) it.getLong(0) else null }

    private fun SupportSQLiteDatabase.insertRow(sql: String, vararg args: Any?): Long {
        val st = compileStatement(sql)
        try {
            args.forEachIndexed { i, a ->
                when (a) { null -> st.bindNull(i + 1); is String -> st.bindString(i + 1, a); is Int -> st.bindLong(i + 1, a.toLong()); is Long -> st.bindLong(i + 1, a); else -> error("tipe") }
            }
            return st.executeInsert()
        } finally { st.close() }
    }
}
