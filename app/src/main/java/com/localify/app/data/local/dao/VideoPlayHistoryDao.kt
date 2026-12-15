package com.localify.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.localify.app.data.local.entity.VideoPlayHistory
import kotlinx.coroutines.flow.Flow

@Dao
interface VideoPlayHistoryDao {
    @Insert
    suspend fun insert(item: VideoPlayHistory)

    @Query("SELECT COUNT(*) FROM video_play_history WHERE playedAt >= :since")
    fun observeTotalPlays(since: Long): Flow<Int>

    @Query("SELECT COUNT(DISTINCT videoId) FROM video_play_history WHERE playedAt >= :since")
    fun observeUniqueVideos(since: Long): Flow<Int>

    @Query(
        "SELECT COALESCE(SUM(v.durationMs), 0) FROM video_play_history h INNER JOIN videos v ON v.id = h.videoId " +
            "WHERE h.playedAt >= :since AND v.isExcluded = 0"
    )
    fun observeEstimatedMs(since: Long): Flow<Long>

    @Query(
        "SELECT v.title AS name, COUNT(*) AS plays FROM video_play_history h INNER JOIN videos v ON v.id = h.videoId " +
            "WHERE h.playedAt >= :since AND v.isExcluded = 0 GROUP BY v.id ORDER BY plays DESC, v.title COLLATE NOCASE LIMIT :limit"
    )
    fun observeTopVideos(since: Long, limit: Int): Flow<List<PlayCountRow>>
}
