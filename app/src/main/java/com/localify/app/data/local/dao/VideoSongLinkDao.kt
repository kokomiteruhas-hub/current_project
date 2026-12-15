package com.localify.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.localify.app.data.local.entity.VideoSongLink
import kotlinx.coroutines.flow.Flow

@Dao
interface VideoSongLinkDao {
    @Query("UPDATE OR REPLACE video_song_links SET videoKey = :newKey WHERE videoKey = :oldKey")
    suspend fun rekeyVideo(oldKey: String, newKey: String)

    @Query("UPDATE OR REPLACE video_song_links SET songKey = :newKey WHERE songKey = :oldKey")
    suspend fun rekeySong(oldKey: String, newKey: String)

    @Query("SELECT * FROM video_song_links WHERE videoKey = :videoKey")
    fun observeFor(videoKey: String): Flow<List<VideoSongLink>>

    @Query("SELECT * FROM video_song_links WHERE videoKey = :videoKey")
    suspend fun getFor(videoKey: String): List<VideoSongLink>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(link: VideoSongLink)

    @Query("DELETE FROM video_song_links WHERE videoKey = :videoKey AND status = 'linked'")
    suspend fun deleteLinked(videoKey: String)

    @Query("DELETE FROM video_song_links WHERE videoKey = :videoKey AND songKey = :songKey")
    suspend fun delete(videoKey: String, songKey: String)
}
