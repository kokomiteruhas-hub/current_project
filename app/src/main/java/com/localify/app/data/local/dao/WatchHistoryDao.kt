package com.localify.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.localify.app.data.local.entity.WatchHistory
import com.localify.app.domain.history.DayTotal
import com.localify.app.domain.history.HistoryEntry
import kotlinx.coroutines.flow.Flow

@Dao
abstract class WatchHistoryDao {
    @Query("UPDATE watch_history SET playedAt = :at, isShorts = (isShorts OR :shorts), title = :title, subtitle = :subtitle, artworkPath = :art WHERE type = :type AND mediaId = :mediaId AND day = :day")
    abstract suspend fun touch(type: String, mediaId: String, day: Long, at: Long, shorts: Boolean, title: String, subtitle: String?, art: String?): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertRow(row: WatchHistory): Long

    /** Upsert (klasifikasi Shorts bersifat lengket: memutar ulang Shorts dari History sebagai video biasa tidak mengubahnya): (jenis, media, hari) sudah ada = hanya perbarui waktu terbaru; belum ada = baris baru. minSdk 26 tidak punya ON CONFLICT DO UPDATE, jadi dua langkah dalam satu transaksi. */
    @Transaction
    open suspend fun record(row: WatchHistory) {
        if (touch(row.type, row.mediaId, row.day, row.playedAt, row.isShorts, row.title, row.subtitle, row.artworkPath) == 0) insertRow(row)
    }

    /** [pattern] = pola LIKE (lihat HistoryRules.likePattern) atau string kosong untuk semua; hasil terbaru dulu, dibatasi [limit]. */
    @Query(
        "SELECT h.id AS id, h.type AS type, h.mediaId AS mediaId, h.isShorts AS recordedShorts, h.day AS day, h.playedAt AS playedAt, h.title AS title, " +
            "h.subtitle AS subtitle, COALESCE(h.artworkPath, al.artworkPath) AS artworkPath, " +
            "COALESCE(v.durationMs, s.durationMs, 0) AS durationMs, COALESCE(v.lastPositionMs, 0) AS positionMs, COALESCE(v.playCount, 0) AS playCount, " +
            "CASE WHEN h.type = 'VIDEO' THEN COALESCE(v.isMissing, 1) ELSE COALESCE(s.isMissing, 1) END AS missing, COALESCE(v.lastModified, 0) AS modified, COALESCE(v.width, 0) AS width, COALESCE(v.height, 0) AS height " +
            "FROM watch_history h LEFT JOIN videos v ON h.type = 'VIDEO' AND v.id = h.mediaId LEFT JOIN songs s ON h.type = 'MUSIC' AND s.id = h.mediaId LEFT JOIN albums al ON al.id = s.albumId " +
            "WHERE :pattern = '' OR h.title LIKE :pattern ESCAPE '\\' OR h.subtitle LIKE :pattern ESCAPE '\\' " +
            "ORDER BY h.playedAt DESC, h.id DESC LIMIT :limit"
    )
    abstract fun observe(pattern: String, limit: Int): Flow<List<HistoryEntry>>

    /** Total putaran per hari (video termasuk Shorts, dan musik) dari SELURUH tabel, bukan hanya baris yang sedang dimuat; dasar header hari di History. */
    @Query("SELECT day AS day, COALESCE(SUM(CASE WHEN type = 'VIDEO' THEN plays ELSE 0 END), 0) AS video, COALESCE(SUM(CASE WHEN type = 'MUSIC' THEN plays ELSE 0 END), 0) AS music FROM watch_history GROUP BY day")
    abstract fun observeDayTotals(): Flow<List<DayTotal>>

    /** Hitungan putar resmi terpenuhi untuk media ini pada hari ini: plays + 1 (baris sudah ada karena dicatat saat mulai diputar). */
    @Query("UPDATE watch_history SET plays = plays + 1 WHERE type = :type AND mediaId = :mediaId AND day = :day")
    abstract suspend fun addPlay(type: String, mediaId: String, day: Long): Int

    @Query("SELECT COUNT(*) FROM watch_history")
    abstract fun observeCount(): Flow<Int>

    @Query("DELETE FROM watch_history WHERE id = :id")
    abstract suspend fun delete(id: Long)

    @Query("DELETE FROM watch_history")
    abstract suspend fun deleteAll()
}
