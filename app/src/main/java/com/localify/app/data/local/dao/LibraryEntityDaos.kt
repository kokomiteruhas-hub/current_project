package com.localify.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.localify.app.data.local.entity.Album
import com.localify.app.data.local.entity.AppSetting
import com.localify.app.data.local.entity.Artist
import com.localify.app.data.local.entity.Folder
import com.localify.app.data.local.entity.Lyrics
import com.localify.app.data.local.entity.PlayHistory
import com.localify.app.data.local.entity.QueueItem
import kotlinx.coroutines.flow.Flow

private const val ARTIST_BASE =
    "SELECT ar.id AS id, ar.name AS name, COUNT(DISTINCT s.id) AS trackCount, COUNT(DISTINCT s.albumId) AS albumCount, " +
        "(SELECT al.artworkPath FROM albums al INNER JOIN songs s2 ON s2.albumId = al.id " +
        "WHERE s2.artistId = ar.id AND s2.isExcluded = 0 AND al.artworkPath IS NOT NULL LIMIT 1) AS artworkPath " +
        "FROM artists ar INNER JOIN songs s ON s.artistId = ar.id AND s.isExcluded = 0 AND s.isMissing = 0 "

private const val ARTIST_FAV_COUNT =
    "(SELECT COUNT(*) FROM songs sf INNER JOIN favorites ff ON ff.songId = sf.id WHERE sf.artistId = ar.id AND sf.isExcluded = 0)"

private const val ALBUM_BASE =
    "SELECT al.id AS id, al.title AS title, ar.name AS artistName, al.year AS year, " +
        "al.artworkPath AS artworkPath, COUNT(s.id) AS trackCount " +
        "FROM albums al LEFT JOIN artists ar ON al.albumArtistId = ar.id " +
        "INNER JOIN songs s ON s.albumId = al.id AND s.isExcluded = 0 AND s.isMissing = 0 "

private const val ALBUM_FAV_COUNT =
    "(SELECT COUNT(*) FROM songs sf INNER JOIN favorites ff ON ff.songId = sf.id WHERE sf.albumId = al.id AND sf.isExcluded = 0)"

@Dao
interface ArtistDao {
    @Query("SELECT * FROM artists ORDER BY name COLLATE NOCASE")
    fun observeAll(): Flow<List<Artist>>

    @Query(ARTIST_BASE + "GROUP BY ar.id ORDER BY ar.name COLLATE NOCASE")
    fun observeRows(): Flow<List<ArtistRow>>

    @Query(ARTIST_BASE + "WHERE ar.id = :id GROUP BY ar.id")
    fun observeRow(id: Long): Flow<ArtistRow?>

    @Query(
        ARTIST_BASE + "GROUP BY ar.id HAVING " + ARTIST_FAV_COUNT + " > 0 " +
            "ORDER BY " + ARTIST_FAV_COUNT + " DESC, ar.name COLLATE NOCASE LIMIT :limit"
    )
    fun observeFavorites(limit: Int): Flow<List<ArtistRow>>

    @Query(
        ARTIST_BASE + "WHERE ar.name LIKE '%' || :query || '%' ESCAPE '\\' " +
            "GROUP BY ar.id ORDER BY ar.name COLLATE NOCASE LIMIT 20"
    )
    fun search(query: String): Flow<List<ArtistRow>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(item: Artist): Long

    @Query("SELECT * FROM artists WHERE normalizedName = :normalizedName LIMIT 1")
    suspend fun findByNormalizedName(normalizedName: String): Artist?

    @Query("SELECT * FROM artists WHERE id = :id")
    suspend fun getById(id: Long): Artist?
}

@Dao
interface AlbumDao {
    @Query("SELECT * FROM albums ORDER BY title COLLATE NOCASE")
    fun observeAll(): Flow<List<Album>>

    @Query(ALBUM_BASE + "GROUP BY al.id ORDER BY al.title COLLATE NOCASE")
    fun observeRows(): Flow<List<AlbumRow>>

    @Query(ALBUM_BASE + "WHERE al.id = :id GROUP BY al.id")
    fun observeRow(id: Long): Flow<AlbumRow?>

    @Query(ALBUM_BASE + "WHERE s.artistId = :artistId GROUP BY al.id ORDER BY al.year, al.title COLLATE NOCASE")
    fun observeByArtist(artistId: Long): Flow<List<AlbumRow>>

    @Query(
        ALBUM_BASE + "GROUP BY al.id HAVING " + ALBUM_FAV_COUNT + " > 0 " +
            "ORDER BY " + ALBUM_FAV_COUNT + " DESC, al.title COLLATE NOCASE LIMIT :limit"
    )
    fun observeFavorites(limit: Int): Flow<List<AlbumRow>>

    @Query(
        ALBUM_BASE + "WHERE al.title LIKE '%' || :query || '%' ESCAPE '\\' " +
            "OR ar.name LIKE '%' || :query || '%' ESCAPE '\\' " +
            "GROUP BY al.id ORDER BY al.title COLLATE NOCASE LIMIT 20"
    )
    fun search(query: String): Flow<List<AlbumRow>>

    @Query("SELECT * FROM albums WHERE title = :title COLLATE NOCASE AND albumArtistId IS :artistId LIMIT 1")
    suspend fun find(title: String, artistId: Long?): Album?

    @Insert
    suspend fun insert(item: Album): Long

    /** @Update (bukan REPLACE) agar relasi songs.albumId tidak ter-SET_NULL. */
    @Update
    suspend fun update(item: Album)

    @Query("SELECT * FROM albums WHERE id = :id")
    suspend fun getById(id: Long): Album?
}

@Dao
interface FolderDao {
    @Query("SELECT * FROM folders ORDER BY addedAt DESC")
    fun observeAll(): Flow<List<Folder>>

    @Query(
        "SELECT f.id AS id, f.displayName AS displayName, f.lastScannedAt AS lastScannedAt, COUNT(s.id) AS trackCount " +
            "FROM folders f LEFT JOIN songs s ON s.folderId = f.id AND s.isExcluded = 0 AND s.isMissing = 0 GROUP BY f.id ORDER BY f.displayName COLLATE NOCASE"
    )
    fun observeRows(): Flow<List<FolderRow>>

    @Query(
        "SELECT f.id AS id, f.displayName AS displayName, f.lastScannedAt AS lastScannedAt, COUNT(s.id) AS trackCount " +
            "FROM folders f LEFT JOIN songs s ON s.folderId = f.id AND s.isExcluded = 0 AND s.isMissing = 0 WHERE f.id = :id GROUP BY f.id"
    )
    fun observeRow(id: Long): Flow<FolderRow?>

    @Query(
        "SELECT f.id AS id, f.displayName AS displayName, f.lastScannedAt AS lastScannedAt, COUNT(s.id) AS trackCount " +
            "FROM folders f LEFT JOIN songs s ON s.folderId = f.id AND s.isExcluded = 0 AND s.isMissing = 0 " +
            "WHERE f.displayName LIKE '%' || :query || '%' ESCAPE '\\' GROUP BY f.id ORDER BY f.displayName COLLATE NOCASE LIMIT 20"
    )
    fun search(query: String): Flow<List<FolderRow>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(item: Folder): Long

    @Query("SELECT * FROM folders WHERE id = :id")
    suspend fun getById(id: Long): Folder?

    @Query("SELECT * FROM folders WHERE treeUri = :treeUri")
    suspend fun findByTreeUri(treeUri: String): Folder?

    @Query("UPDATE folders SET lastScannedAt = :time WHERE id = :id")
    suspend fun markScanned(id: Long, time: Long)
}

@Dao
interface PlayHistoryDao {
    @Insert
    suspend fun insert(item: PlayHistory)

    @Query("SELECT songId AS songId, COUNT(*) AS plays, MAX(playedAt) AS lastPlayedAt FROM play_history GROUP BY songId")
    suspend fun getPlayStats(): List<PlayStatRow>

    @Query("SELECT songId AS songId, COUNT(*) AS plays, MAX(playedAt) AS lastPlayedAt FROM play_history GROUP BY songId")
    fun observePlayStats(): Flow<List<PlayStatRow>>

    @Query("SELECT COUNT(*) FROM play_history WHERE playedAt >= :since")
    fun observeTotalPlays(since: Long): Flow<Int>

    @Query("SELECT COUNT(DISTINCT songId) FROM play_history WHERE playedAt >= :since")
    fun observeUniqueSongs(since: Long): Flow<Int>

    @Query(
        "SELECT COALESCE(SUM(s.durationMs), 0) FROM play_history h INNER JOIN songs s ON s.id = h.songId " +
            "WHERE h.playedAt >= :since AND s.isExcluded = 0"
    )
    fun observeEstimatedMs(since: Long): Flow<Long>

    @Query(
        "SELECT s.title AS name, COUNT(*) AS plays FROM play_history h INNER JOIN songs s ON s.id = h.songId " +
            "WHERE h.playedAt >= :since AND s.isExcluded = 0 GROUP BY s.id ORDER BY plays DESC, s.title COLLATE NOCASE LIMIT :limit"
    )
    fun observeTopSongs(since: Long, limit: Int): Flow<List<PlayCountRow>>

    @Query(
        "SELECT ar.name AS name, COUNT(*) AS plays FROM play_history h " +
            "INNER JOIN songs s ON s.id = h.songId INNER JOIN artists ar ON ar.id = s.artistId " +
            "WHERE h.playedAt >= :since AND s.isExcluded = 0 GROUP BY ar.id ORDER BY plays DESC, ar.name COLLATE NOCASE LIMIT :limit"
    )
    fun observeTopArtists(since: Long, limit: Int): Flow<List<PlayCountRow>>
}

@Dao
interface QueueDao {
    @Query("SELECT * FROM queue_items ORDER BY position")
    suspend fun getAll(): List<QueueItem>

    @Insert
    suspend fun insertAll(items: List<QueueItem>)

    @Query("DELETE FROM queue_items")
    suspend fun clear()
}

@Dao
interface LyricsDao {
    @Query("SELECT * FROM lyrics WHERE songId = :songId")
    suspend fun get(songId: String): Lyrics?

    @Query("SELECT * FROM lyrics WHERE songId = :songId")
    fun observe(songId: String): Flow<Lyrics?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: Lyrics)
}

@Dao
interface SettingsDao {
    @Query("SELECT value FROM app_settings WHERE `key` = :key")
    fun observe(key: String): Flow<String?>

    @Query("SELECT value FROM app_settings WHERE `key` = :key")
    suspend fun get(key: String): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(item: AppSetting)

    @Query("DELETE FROM app_settings WHERE `key` = :key")
    suspend fun delete(key: String)
}
