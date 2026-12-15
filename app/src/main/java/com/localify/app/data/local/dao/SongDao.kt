package com.localify.app.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.localify.app.data.local.entity.Song
import kotlinx.coroutines.flow.Flow

private const val SONG_BASE =
    "SELECT s.id AS id, s.title AS title, ar.name AS artistName, al.title AS albumTitle, " +
        "s.uri AS uri, s.durationMs AS durationMs, CASE WHEN s.isMissing = 1 OR s.isExcluded = 1 THEN 1 ELSE 0 END AS isMissing, s.dateAdded AS dateAdded, al.artworkPath AS artworkPath, s.albumId AS albumId, s.artistId AS artistId, s.folderId AS folderId, " +
        "s.sizeBytes AS sizeBytes, s.year AS year, s.lastModified AS lastModified, s.mimeType AS mimeType, s.volumeName AS volumeName, s.relativePath AS relativePath " +
        "FROM songs s " +
        "LEFT JOIN artists ar ON s.artistId = ar.id " +
        "LEFT JOIN albums al ON s.albumId = al.id "

@Dao
interface SongDao {
    @Query("UPDATE songs SET uri = :uri, canonicalKey = :key, title = :title WHERE id = :id")
    suspend fun applyRename(id: String, uri: String, key: String?, title: String)

    /** Seperti [applyRename] tetapi juga menyimpan lokasi nyata (volume, path) hasil MediaStore setelah rename. */
    @Query("UPDATE songs SET uri = :uri, canonicalKey = :key, title = :title, volumeName = COALESCE(:volume, volumeName), relativePath = COALESCE(:path, relativePath) WHERE id = :id")
    suspend fun applyRenameWithLocation(id: String, uri: String, key: String?, title: String, volume: String?, path: String?)

    /** Lokasi/metadata baris tertentu untuk rekonsiliasi dengan hasil MediaStore. */
    @Query("SELECT id, volumeName, relativePath, canonicalKey, title, sizeBytes, lastModified FROM songs WHERE id IN (:ids)")
    suspend fun getLocationRows(ids: List<String>): List<VideoLocationRow>

    /** Perbarui lokasi baris yang cocok dengan MediaStore: id, uri, sourceFlags, isExcluded, isMissing TIDAK disentuh. */
    @Query("UPDATE songs SET volumeName = :volume, relativePath = :path, canonicalKey = COALESCE(:newKey, canonicalKey), title = COALESCE(:title, title), sizeBytes = :size, lastModified = :modified WHERE id = :id")
    suspend fun refreshFromStore(id: String, volume: String?, path: String?, newKey: String?, title: String?, size: Long, modified: Long)

    @Query("SELECT id, uri FROM songs WHERE isMissing = 0 AND isExcluded = 0 AND id > :afterId ORDER BY id LIMIT :limit")
    suspend fun getVisibleRefsAfter(afterId: String, limit: Int): List<VideoRef>

    @Query("SELECT id, uri FROM songs WHERE id IN (:ids) AND isMissing = 0")
    suspend fun getRefsByIds(ids: List<String>): List<VideoRef>

    @Query("SELECT id, sizeBytes, lastModified, canonicalKey FROM songs WHERE isMissing = 1 AND sizeBytes > 0 AND lastModified > 0 AND (sourceFlags & 1) != 0")
    suspend fun getMissingSafRows(): List<MissingMoveRow>

    // Daftar Library/Search/Home/Smart menyaring s.isExcluded = 0 (aturan folder). Favorit dan playlist TIDAK
    // menyaring: item dikecualikan tetap tampil sebagai "tidak tersedia" lewat proyeksi isMissing di SONG_BASE.
    @Query(SONG_BASE + "WHERE s.isExcluded = 0 AND s.isMissing = 0 ORDER BY s.title COLLATE NOCASE")
    fun observeAll(): Flow<List<SongRow>>

    /** Indeks ringan Media Feed: lagu tersedia; hasAlbum = punya informasi album. */
    @Query("SELECT id, (albumId IS NOT NULL) AS hasAlbum, dateAdded, folderId FROM songs WHERE isMissing = 0 AND isExcluded = 0")
    suspend fun getFeedIndex(): List<FeedSongRow>

    /** Lagu bersampul dan tersedia untuk kolam header Home (ringan: tiga kolom, tanpa artis/album/judul). */
    @Query(
        "SELECT s.id AS id, al.artworkPath AS artworkPath, s.folderId AS folderId FROM songs s " +
            "INNER JOIN albums al ON s.albumId = al.id " +
            "WHERE s.isExcluded = 0 AND s.isMissing = 0 AND al.artworkPath IS NOT NULL AND al.artworkPath != ''"
    )
    fun observeFeaturedPool(): Flow<List<FeaturedSongRow>>

    @Query(
        SONG_BASE +
            "WHERE s.isExcluded = 0 AND s.isMissing = 0 AND (s.title LIKE '%' || :query || '%' ESCAPE '\\' " +
            "OR ar.name LIKE '%' || :query || '%' ESCAPE '\\' " +
            "OR al.title LIKE '%' || :query || '%' ESCAPE '\\') " +
            "ORDER BY s.title COLLATE NOCASE"
    )
    fun search(query: String): Flow<List<SongRow>>

    @Query(SONG_BASE + "WHERE s.isExcluded = 0 AND s.isMissing = 0 ORDER BY s.dateAdded DESC LIMIT :limit")
    fun observeRecentlyAdded(limit: Int): Flow<List<SongRow>>

    @Query(
        SONG_BASE +
            "INNER JOIN (SELECT songId, MAX(playedAt) AS lastPlayed FROM play_history GROUP BY songId) h " +
            "ON h.songId = s.id WHERE s.isExcluded = 0 AND s.isMissing = 0 ORDER BY h.lastPlayed DESC LIMIT :limit"
    )
    fun observeRecentlyPlayed(limit: Int): Flow<List<SongRow>>

    @Query(
        SONG_BASE +
            "INNER JOIN (SELECT songId, COUNT(*) AS plays FROM play_history GROUP BY songId) h " +
            "ON h.songId = s.id WHERE s.isExcluded = 0 AND s.isMissing = 0 ORDER BY h.plays DESC LIMIT :limit"
    )
    fun observeMostPlayed(limit: Int): Flow<List<SongRow>>

    @Query(SONG_BASE + "INNER JOIN favorites f ON f.songId = s.id ORDER BY f.addedAt DESC")
    fun observeFavorites(): Flow<List<SongRow>>

    /** Upsert (UPDATE bila id ada) — BUKAN REPLACE, agar baris tidak dihapus & relasi CASCADE aman. */
    @Upsert
    suspend fun upsert(item: Song)

    @Query(SONG_BASE + "WHERE s.albumId = :albumId AND s.isExcluded = 0 AND s.isMissing = 0 ORDER BY s.trackNumber IS NULL, s.trackNumber, s.title COLLATE NOCASE")
    fun observeByAlbum(albumId: Long): Flow<List<SongRow>>

    @Query(SONG_BASE + "WHERE s.artistId = :artistId AND s.isExcluded = 0 AND s.isMissing = 0 ORDER BY s.title COLLATE NOCASE")
    fun observeByArtist(artistId: Long): Flow<List<SongRow>>

    @Query(SONG_BASE + "WHERE LOWER(TRIM(s.genre)) = LOWER(TRIM(:genre)) AND s.isExcluded = 0 AND s.isMissing = 0 ORDER BY s.title COLLATE NOCASE")
    fun observeByGenre(genre: String): Flow<List<SongRow>>

    @Query(SONG_BASE + "WHERE s.folderId = :folderId AND s.isExcluded = 0 AND s.isMissing = 0 ORDER BY s.title COLLATE NOCASE")
    fun observeByFolder(folderId: Long): Flow<List<SongRow>>

    @Query(SONG_BASE + "INNER JOIN playlist_songs ps ON ps.songId = s.id WHERE ps.playlistId = :playlistId ORDER BY ps.position")
    fun observeByPlaylist(playlistId: Long): Flow<List<SongRow>>

    @Query(
        "SELECT MIN(genre) AS name, COUNT(*) AS trackCount FROM songs " +
            "WHERE isExcluded = 0 AND isMissing = 0 AND genre IS NOT NULL AND TRIM(genre) != '' " +
            "GROUP BY LOWER(TRIM(genre)) ORDER BY name COLLATE NOCASE"
    )
    fun observeGenres(): Flow<List<GenreRow>>

    @Query(
        "SELECT MIN(genre) AS name, COUNT(*) AS trackCount FROM songs " +
            "WHERE isExcluded = 0 AND isMissing = 0 AND genre IS NOT NULL AND TRIM(genre) != '' AND genre LIKE '%' || :query || '%' ESCAPE '\\' " +
            "GROUP BY LOWER(TRIM(genre)) ORDER BY name COLLATE NOCASE LIMIT 20"
    )
    fun searchGenres(query: String): Flow<List<GenreRow>>

    @Query(
        SONG_BASE + "WHERE s.isMissing = 0 AND s.isExcluded = 0 AND NOT EXISTS (SELECT 1 FROM play_history h WHERE h.songId = s.id) " +
            "ORDER BY s.dateAdded DESC LIMIT :limit"
    )
    fun observeNeverPlayed(limit: Int): Flow<List<SongRow>>

    @Query(
        SONG_BASE +
            "INNER JOIN (SELECT songId, MAX(playedAt) AS lastPlayed FROM play_history GROUP BY songId) h ON h.songId = s.id " +
            "WHERE s.isMissing = 0 AND s.isExcluded = 0 AND h.lastPlayed < :sinceMs ORDER BY h.lastPlayed ASC LIMIT :limit"
    )
    fun observeNotPlayedSince(sinceMs: Long, limit: Int): Flow<List<SongRow>>

    @Query(
        SONG_BASE + "WHERE s.isMissing = 0 AND s.isExcluded = 0 AND s.artistId IN (" +
            "SELECT s2.artistId FROM play_history h INNER JOIN songs s2 ON s2.id = h.songId " +
            "WHERE s2.artistId IS NOT NULL AND s2.isExcluded = 0 GROUP BY s2.artistId ORDER BY COUNT(*) DESC LIMIT 5) " +
            "AND NOT EXISTS (SELECT 1 FROM play_history h2 WHERE h2.songId = s.id) ORDER BY RANDOM() LIMIT :limit"
    )
    suspend fun getRecommendedFromTopArtists(limit: Int): List<SongRow>

    @Query(
        SONG_BASE + "WHERE s.isMissing = 0 AND s.isExcluded = 0 AND NOT EXISTS (SELECT 1 FROM play_history h WHERE h.songId = s.id) " +
            "ORDER BY RANDOM() LIMIT :limit"
    )
    suspend fun getRandomNeverPlayed(limit: Int): List<SongRow>

    @Query(SONG_BASE + "WHERE s.isMissing = 0 AND s.isExcluded = 0 ORDER BY RANDOM() LIMIT :limit")
    suspend fun getRandom(limit: Int): List<SongRow>

    @Query("SELECT * FROM songs WHERE id = :id")
    suspend fun getById(id: String): Song?

    @Query("SELECT COUNT(*) FROM songs WHERE id = :id")
    suspend fun countById(id: String): Int

    @Query(
        "SELECT id, artistId, albumId, genre, year FROM songs WHERE id != :id AND isMissing = 0 AND isExcluded = 0 AND (" +
            "artistId = :artistId OR albumId = :albumId OR " +
            "(:genre IS NOT NULL AND genre IS NOT NULL AND LOWER(TRIM(genre)) = LOWER(TRIM(:genre)))) LIMIT 2000"
    )
    suspend fun getRadioCandidates(id: String, artistId: Long?, albumId: Long?, genre: String?): List<RadioCandidateRow>

    @Query("SELECT id, artistId, albumId, genre, year FROM songs WHERE id != :id AND isMissing = 0 AND isExcluded = 0 ORDER BY RANDOM() LIMIT :limit")
    suspend fun getRandomRadioCandidates(id: String, limit: Int): List<RadioCandidateRow>

    @Query(SONG_BASE + "WHERE s.id IN (:ids)")
    suspend fun getRowsByIds(ids: List<String>): List<SongRow>

    @Query("SELECT * FROM songs WHERE folderId = :folderId")
    suspend fun getByFolder(folderId: Long): List<Song>

    @Query(
        "SELECT COUNT(*) FROM songs WHERE id != :id AND title = :title COLLATE NOCASE " +
            "AND durationMs = :durationMs AND sizeBytes = :sizeBytes AND isMissing = 0"
    )
    suspend fun countDuplicates(id: String, title: String, durationMs: Long, sizeBytes: Long): Int

    @Query("SELECT id, mediaStoreId, title, uri, sizeBytes FROM songs WHERE id IN (:ids)")
    suspend fun storeIdsOf(ids: List<String>): List<StoreIdRow>

    @Query("UPDATE songs SET isMissing = 1 WHERE id IN (:ids)")
    suspend fun markMissing(ids: List<String>)

    @Query("SELECT id, title, canonicalKey FROM songs WHERE isMissing = 0 AND isExcluded = 0")
    suspend fun getMatchRows(): List<MatchRow>

    /** Folder berisi lagu hasil MediaStore yang belum dikenal SAF (belum bisa membaca .lrc sebaris). */
    @Query(
        "SELECT volumeName AS volumeName, relativePath AS relativePath, COUNT(*) AS trackCount FROM songs " +
            "WHERE (sourceFlags & 1) = 0 AND isMissing = 0 AND isExcluded = 0 AND volumeName IS NOT NULL " +
            "AND relativePath IS NOT NULL AND relativePath != '' GROUP BY volumeName, relativePath ORDER BY trackCount DESC LIMIT 30"
    )
    suspend fun getMediaStoreOnlyDirs(): List<DirRow>

    @Query("SELECT id, volumeName, relativePath, isExcluded FROM songs")
    suspend fun getLocations(): List<LocationRow>

    @Query(
        "SELECT volumeName AS volumeName, relativePath AS relativePath, COUNT(*) AS trackCount FROM songs " +
            "WHERE volumeName IS NOT NULL AND relativePath IS NOT NULL AND relativePath != '' " +
            "GROUP BY volumeName, relativePath ORDER BY relativePath"
    )
    suspend fun getKnownDirs(): List<DirRow>

    @Query("SELECT id, uri, canonicalKey, mediaStoreId, sourceFlags, isMissing FROM songs")
    suspend fun getMergeRows(): List<MergeRow>

    /** Semua lagu yang tersedia, untuk mengusulkan pasangan video. */
    @Query("SELECT s.id AS id, COALESCE(s.canonicalKey, s.id) AS `key`, s.title AS title, ar.name AS artistName, s.durationMs AS durationMs FROM songs s LEFT JOIN artists ar ON s.artistId = ar.id WHERE s.isMissing = 0 AND s.isExcluded = 0")
    suspend fun getCandidates(): List<SongCandidateRow>

    /** Baris dengan lokasi sama (utamakan yang belum hilang). Indeks non-unik: bisa ada beberapa. */
    @Query("SELECT * FROM songs WHERE canonicalKey = :key ORDER BY isMissing LIMIT 1")
    suspend fun findByCanonicalKey(key: String): Song?

    /** Hubungkan baris dengan entri MediaStore. id dan uri TIDAK diubah; [restore] membuka isMissing. */
    @Query("UPDATE songs SET mediaStoreId = :mediaStoreId, sourceFlags = :flags, isMissing = CASE WHEN :restore THEN 0 ELSE isMissing END WHERE id = :id")
    suspend fun linkMediaStore(id: String, mediaStoreId: Long, flags: Int, restore: Boolean)

    @Query("UPDATE songs SET sourceFlags = :flags WHERE id = :id")
    suspend fun setSourceFlags(id: String, flags: Int)

    /** File khusus-MediaStore kini juga terlihat lewat SAF: tambah bit SAF (1) dan pastikan tidak hilang. */
    @Query("UPDATE songs SET sourceFlags = sourceFlags | 1, isMissing = 0 WHERE id = :id")
    suspend fun markSeenBySaf(id: String)

    /** Tandai/lepas pengecualian aturan folder. Baris, playlist, favorit, dan riwayat tidak disentuh. */
    @Query("UPDATE songs SET isExcluded = :excluded WHERE id IN (:ids)")
    suspend fun setExcluded(ids: List<String>, excluded: Boolean)

}
