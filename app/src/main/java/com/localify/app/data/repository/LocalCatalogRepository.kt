package com.localify.app.data.repository

import com.localify.app.data.local.dao.AlbumDao
import com.localify.app.data.local.dao.ArtistDao
import com.localify.app.data.local.dao.FolderDao
import com.localify.app.data.local.dao.PlaylistDao
import com.localify.app.data.local.dao.SongDao
import com.localify.app.domain.model.Album
import com.localify.app.domain.model.Artist
import com.localify.app.domain.model.Genre
import com.localify.app.domain.model.MusicFolder
import com.localify.app.domain.model.SearchResults
import com.localify.app.domain.model.Track
import com.localify.app.domain.repository.CatalogRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class LocalCatalogRepository @Inject constructor(
    private val songDao: SongDao,
    private val albumDao: AlbumDao,
    private val artistDao: ArtistDao,
    private val folderDao: FolderDao,
    private val playlistDao: PlaylistDao
) : CatalogRepository {

    override fun observeAlbums(): Flow<List<Album>> = albumDao.observeRows().map { r -> r.map { it.toDomain() } }
    override fun observeAlbum(id: Long): Flow<Album?> = albumDao.observeRow(id).map { it?.toDomain() }
    override fun observeAlbumTracks(id: Long): Flow<List<Track>> = songDao.observeByAlbum(id).map { r -> r.map { it.toDomain() } }
    override fun observeFavoriteAlbums(limit: Int): Flow<List<Album>> = albumDao.observeFavorites(limit).map { r -> r.map { it.toDomain() } }

    override fun observeArtists(): Flow<List<Artist>> = artistDao.observeRows().map { r -> r.map { it.toDomain() } }
    override fun observeArtist(id: Long): Flow<Artist?> = artistDao.observeRow(id).map { it?.toDomain() }
    override fun observeArtistTracks(id: Long): Flow<List<Track>> = songDao.observeByArtist(id).map { r -> r.map { it.toDomain() } }
    override fun observeArtistAlbums(id: Long): Flow<List<Album>> = albumDao.observeByArtist(id).map { r -> r.map { it.toDomain() } }
    override fun observeFavoriteArtists(limit: Int): Flow<List<Artist>> = artistDao.observeFavorites(limit).map { r -> r.map { it.toDomain() } }

    override fun observeGenres(): Flow<List<Genre>> = songDao.observeGenres().map { r -> r.map { it.toDomain() } }
    override fun observeGenreTracks(name: String): Flow<List<Track>> = songDao.observeByGenre(name).map { r -> r.map { it.toDomain() } }

    override fun observeFolders(): Flow<List<MusicFolder>> = folderDao.observeRows().map { r -> r.map { it.toDomain() } }
    override fun observeFolder(id: Long): Flow<MusicFolder?> = folderDao.observeRow(id).map { it?.toDomain() }
    override fun observeFolderTracks(id: Long): Flow<List<Track>> = songDao.observeByFolder(id).map { r -> r.map { it.toDomain() } }

    override fun search(query: String): Flow<SearchResults> {
        val q = escapeLike(query.trim())
        if (q.isEmpty()) return flowOf(SearchResults())
        val first = combine(songDao.search(q), artistDao.search(q), albumDao.search(q)) { songs, artists, albums ->
            Triple(songs, artists, albums)
        }
        val second = combine(playlistDao.search(q), songDao.searchGenres(q), folderDao.search(q)) { playlists, genres, folders ->
            Triple(playlists, genres, folders)
        }
        return combine(first, second) { a, b ->
            SearchResults(
                songs = a.first.take(MAX_SONG_RESULTS).map { it.toDomain() },
                artists = a.second.map { it.toDomain() },
                albums = a.third.map { it.toDomain() },
                playlists = b.first.map { it.toDomain() },
                genres = b.second.map { it.toDomain() },
                folders = b.third.map { it.toDomain() }
            )
        }
    }

    private companion object {
        const val MAX_SONG_RESULTS = 50
    }
}
