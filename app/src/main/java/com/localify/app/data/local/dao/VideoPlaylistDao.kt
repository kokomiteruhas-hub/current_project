package com.localify.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.localify.app.data.local.entity.VideoFavoriteEntity
import com.localify.app.data.local.entity.VideoPlaylistEntity
import com.localify.app.data.local.entity.VideoPlaylistItemEntity
import kotlinx.coroutines.flow.Flow

@Dao
abstract class VideoPlaylistDao {
    @Query("SELECT * FROM video_playlists ORDER BY id")
    abstract fun observePlaylists(): Flow<List<VideoPlaylistEntity>>

    @Query("SELECT * FROM video_playlists WHERE id = :id")
    abstract fun observePlaylist(id: Long): Flow<VideoPlaylistEntity?>

    @Query("SELECT * FROM video_playlists WHERE id = :id")
    abstract suspend fun getPlaylist(id: Long): VideoPlaylistEntity?

    @Query("SELECT * FROM video_playlists WHERE systemKey = :key")
    abstract suspend fun getBySystemKey(key: String): VideoPlaylistEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertPlaylist(item: VideoPlaylistEntity): Long

    @Query("UPDATE video_playlists SET name = :name WHERE id = :id AND systemKey IS NULL")
    abstract suspend fun rename(id: Long, name: String)

    @Query("UPDATE video_playlists SET coverMode = :mode, coverPath = :path WHERE id = :id")
    abstract suspend fun setCover(id: Long, mode: String?, path: String?)

    @Query("UPDATE video_playlists SET coverMode = :mode WHERE id = :id")
    abstract suspend fun setCoverMode(id: Long, mode: String?)

    @Query("UPDATE video_playlists SET sortMode = :mode WHERE id = :id")
    abstract suspend fun setSort(id: Long, mode: String)

    @Query("DELETE FROM video_playlists WHERE id = :id AND systemKey IS NULL")
    abstract suspend fun deletePlaylist(id: Long)

    @Query("UPDATE video_playlists SET sessionsStarted = sessionsStarted + 1 WHERE id = :id")
    abstract suspend fun incrementStarted(id: Long)

    @Query("UPDATE video_playlists SET sessionsCompleted = sessionsCompleted + 1 WHERE id = :id")
    abstract suspend fun incrementCompleted(id: Long)

    /** Semua anggota manual (satu aliran untuk Home: tanpa query per playlist). */
    @Query("SELECT * FROM video_playlist_items ORDER BY playlistId, position")
    abstract fun observeAllItems(): Flow<List<VideoPlaylistItemEntity>>

    @Query("SELECT * FROM video_playlist_items WHERE playlistId = :id ORDER BY position")
    abstract fun observeItems(id: Long): Flow<List<VideoPlaylistItemEntity>>

    @Query("SELECT * FROM video_playlist_items WHERE playlistId = :id ORDER BY position")
    abstract suspend fun getItems(id: Long): List<VideoPlaylistItemEntity>

    @Query("SELECT COALESCE(MAX(position), -1) FROM video_playlist_items WHERE playlistId = :id")
    abstract suspend fun maxPosition(id: Long): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertItems(items: List<VideoPlaylistItemEntity>)

    @Query("DELETE FROM video_playlist_items WHERE playlistId = :id AND videoId IN (:videoIds)")
    abstract suspend fun deleteItems(id: Long, videoIds: List<String>)

    @Query("UPDATE video_playlist_items SET position = :position WHERE playlistId = :id AND videoId = :videoId")
    abstract suspend fun setPosition(id: Long, videoId: String, position: Int)

    /** Tambah banyak video sekaligus ke akhir playlist; yang sudah ada dilewati (tanpa duplikasi). Satu transaksi. */
    @Transaction
    open suspend fun addVideos(id: Long, videoIds: List<String>, now: Long): Int {
        val existing = getItems(id).mapTo(HashSet()) { it.videoId }
        var next = maxPosition(id) + 1
        val fresh = videoIds.distinct().filter { it !in existing }
        insertItems(fresh.map { VideoPlaylistItemEntity(id, it, next++, now) })
        return fresh.size
    }

    /** Simpan urutan manual baru: hanya baris yang posisinya berubah ditulis ([changes] = id video ke posisi). Satu transaksi. */
    @Transaction
    open suspend fun applyPositions(id: Long, changes: List<Pair<String, Int>>) {
        for ((videoId, pos) in changes) setPosition(id, videoId, pos)
    }

    /** Hapus video lalu rapatkan posisi sisanya (0..n-1) agar urutan tetap rapat. Satu transaksi. */
    @Transaction
    open suspend fun removeVideos(id: Long, videoIds: List<String>) {
        deleteItems(id, videoIds)
        val rest = getItems(id)
        rest.forEachIndexed { i, it -> if (it.position != i) setPosition(id, it.videoId, i) }
    }

    // --- Favorit video ---
    @Query("SELECT * FROM video_favorites")
    abstract fun observeFavorites(): Flow<List<VideoFavoriteEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun addFavorite(item: VideoFavoriteEntity)

    @Query("DELETE FROM video_favorites WHERE videoId = :videoId")
    abstract suspend fun removeFavorite(videoId: String)
}
