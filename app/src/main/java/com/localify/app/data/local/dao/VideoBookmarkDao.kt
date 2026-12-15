package com.localify.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.localify.app.data.local.entity.VideoBookmarkEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface VideoBookmarkDao {
    @Query("UPDATE video_bookmarks SET videoKey = :newKey WHERE videoKey = :oldKey")
    suspend fun rekey(oldKey: String, newKey: String)

    @Query("SELECT * FROM video_bookmarks WHERE videoKey = :videoKey ORDER BY positionMs")
    fun observeFor(videoKey: String): Flow<List<VideoBookmarkEntity>>

    @Query("SELECT COUNT(*) FROM video_bookmarks WHERE videoKey = :videoKey AND positionMs BETWEEN :from AND :to")
    suspend fun countNear(videoKey: String, from: Long, to: Long): Int

    @Insert
    suspend fun insert(item: VideoBookmarkEntity): Long

    @Query("UPDATE video_bookmarks SET name = :name WHERE id = :id")
    suspend fun rename(id: Long, name: String)

    @Query("DELETE FROM video_bookmarks WHERE id = :id")
    suspend fun delete(id: Long)
}
