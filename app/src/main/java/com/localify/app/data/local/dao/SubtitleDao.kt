package com.localify.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.localify.app.data.local.entity.SubtitleEntity
import com.localify.app.data.local.entity.VideoSubtitlePref
import kotlinx.coroutines.flow.Flow

/** Daftar subtitle tanpa isi (isi besar dimuat terpisah hanya untuk yang terpilih). */
data class SubtitleInfoRow(val id: Long, val name: String, val format: String)

@Dao
interface SubtitleDao {
    @Query("UPDATE subtitles SET mediaKey = :newKey WHERE mediaKey = :oldKey")
    suspend fun rekeySubtitles(oldKey: String, newKey: String)

    @Query("UPDATE OR REPLACE video_subtitle_prefs SET mediaKey = :newKey WHERE mediaKey = :oldKey")
    suspend fun rekeyPrefs(oldKey: String, newKey: String)

    @Insert
    suspend fun insert(item: SubtitleEntity): Long

    @Query("SELECT id, name, format FROM subtitles WHERE mediaKey = :mediaKey ORDER BY createdAt")
    fun observeFor(mediaKey: String): Flow<List<SubtitleInfoRow>>

    @Query("SELECT * FROM subtitles WHERE id = :id")
    suspend fun get(id: Long): SubtitleEntity?

    @Query("DELETE FROM subtitles WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT * FROM video_subtitle_prefs WHERE mediaKey = :mediaKey")
    fun observePref(mediaKey: String): Flow<VideoSubtitlePref?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putPref(pref: VideoSubtitlePref)

    @Query("SELECT * FROM video_subtitle_prefs WHERE mediaKey = :mediaKey")
    suspend fun getPref(mediaKey: String): VideoSubtitlePref?
}
