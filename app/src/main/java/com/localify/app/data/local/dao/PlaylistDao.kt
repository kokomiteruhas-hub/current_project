package com.localify.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.localify.app.data.local.entity.Playlist
import com.localify.app.data.local.entity.PlaylistSong
import kotlinx.coroutines.flow.Flow

private const val PLAYLIST_BASE =
    "SELECT p.id AS id, p.name AS name, p.createdAt AS createdAt, COUNT(ps.songId) AS trackCount, " +
        "(SELECT al.artworkPath FROM playlist_songs ps2 " +
        "INNER JOIN songs s2 ON s2.id = ps2.songId " +
        "INNER JOIN albums al ON al.id = s2.albumId " +
        "WHERE ps2.playlistId = p.id AND al.artworkPath IS NOT NULL ORDER BY ps2.position LIMIT 1) AS artworkPath " +
        "FROM playlists p LEFT JOIN playlist_songs ps ON ps.playlistId = p.id "

@Dao
abstract class PlaylistDao {
    @Query(PLAYLIST_BASE + "GROUP BY p.id ORDER BY p.createdAt DESC")
    abstract fun observeAll(): Flow<List<PlaylistRow>>

    @Query(PLAYLIST_BASE + "WHERE p.id = :id GROUP BY p.id")
    abstract fun observeRow(id: Long): Flow<PlaylistRow?>

    @Query(
        PLAYLIST_BASE +
            "WHERE p.name LIKE '%' || :query || '%' ESCAPE '\\' " +
            "GROUP BY p.id ORDER BY p.name COLLATE NOCASE LIMIT 20"
    )
    abstract fun search(query: String): Flow<List<PlaylistRow>>

    @Insert
    abstract suspend fun insert(item: Playlist): Long

    @Query("UPDATE playlists SET name = :name WHERE id = :id")
    abstract suspend fun rename(id: Long, name: String)

    @Query("DELETE FROM playlists WHERE id = :id")
    abstract suspend fun deleteById(id: Long)

    @Query("DELETE FROM playlist_songs WHERE playlistId = :playlistId AND songId = :songId")
    abstract suspend fun removeSong(playlistId: Long, songId: String)

    @Query("SELECT COALESCE(MAX(position) + 1, 0) FROM playlist_songs WHERE playlistId = :playlistId")
    abstract suspend fun nextPosition(playlistId: Long): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertSong(item: PlaylistSong)

    @Transaction
    open suspend fun appendSong(playlistId: Long, songId: String) {
        insertSong(PlaylistSong(playlistId, songId, nextPosition(playlistId)))
    }
}
