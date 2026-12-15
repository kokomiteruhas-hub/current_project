package com.localify.app.data.repository

import com.localify.app.data.local.dao.FavoriteDao
import com.localify.app.data.local.dao.PlaylistDao
import com.localify.app.data.local.dao.SongDao
import com.localify.app.data.local.entity.Favorite
import com.localify.app.data.local.entity.Playlist
import com.localify.app.domain.model.Track
import com.localify.app.domain.model.UserPlaylist
import com.localify.app.domain.repository.LibraryRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class LocalLibraryRepository @Inject constructor(
    private val songDao: SongDao,
    private val playlistDao: PlaylistDao,
    private val favoriteDao: FavoriteDao,
    private val playHistoryDao: com.localify.app.data.local.dao.PlayHistoryDao
) : LibraryRepository {

    override fun observeTracks(): Flow<List<Track>> =
        songDao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override fun observeFeaturedSongs(): Flow<List<com.localify.app.domain.home.FeaturedSong>> =
        songDao.observeFeaturedPool().map { rows -> rows.map { com.localify.app.domain.home.FeaturedSong(it.id, it.artworkPath, it.folderId) } }

    override suspend fun feedMusicIndex(): List<com.localify.app.domain.feed.FeedSongCandidate> =
        songDao.getFeedIndex().map { com.localify.app.domain.feed.FeedSongCandidate(it.id, it.hasAlbum, it.dateAdded, it.folderId) }

    override suspend fun tracksByIds(ids: List<String>): List<Track> {
        if (ids.isEmpty()) return emptyList()
        val byId = ids.chunked(500).flatMap { songDao.getRowsByIds(it) }.associateBy { it.id }
        return ids.mapNotNull { byId[it]?.toDomain() }
    }

    override fun searchTracks(query: String): Flow<List<Track>> =
        songDao.search(escapeLike(query)).map { rows -> rows.map { it.toDomain() } }

    override fun observeRecentlyAdded(limit: Int): Flow<List<Track>> =
        songDao.observeRecentlyAdded(limit).map { rows -> rows.map { it.toDomain() } }

    override fun observeRecentlyPlayed(limit: Int): Flow<List<Track>> =
        songDao.observeRecentlyPlayed(limit).map { rows -> rows.map { it.toDomain() } }

    override fun observeMostPlayed(limit: Int): Flow<List<Track>> =
        songDao.observeMostPlayed(limit).map { rows -> rows.map { it.toDomain() } }

    override fun observeFavoriteTracks(): Flow<List<Track>> =
        songDao.observeFavorites().map { rows -> rows.map { it.toDomain() } }

    override fun observePlayStats(): Flow<Map<String, com.localify.app.domain.model.SongPlayStat>> =
        playHistoryDao.observePlayStats().map { rows -> rows.associate { it.songId to com.localify.app.domain.model.SongPlayStat(it.plays, it.lastPlayedAt) } }

    override fun observeFavoriteIds(): Flow<Set<String>> =
        favoriteDao.observeIds().map { it.toSet() }

    override fun observePlaylists(): Flow<List<UserPlaylist>> =
        playlistDao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override suspend fun createPlaylist(name: String): Long =
        playlistDao.insert(Playlist(name = name))

    override suspend fun deletePlaylist(playlistId: Long) = playlistDao.deleteById(playlistId)

    override suspend fun setFavorite(songId: String, favorite: Boolean) {
        if (favorite) favoriteDao.add(Favorite(songId)) else favoriteDao.remove(songId)
    }
}
