package com.localify.app.domain.repository

import com.localify.app.domain.model.Album
import com.localify.app.domain.model.Artist
import com.localify.app.domain.model.Genre
import com.localify.app.domain.model.MusicFolder
import com.localify.app.domain.model.SearchResults
import com.localify.app.domain.model.Track
import kotlinx.coroutines.flow.Flow

/** Katalog hasil turunan dari database lokal: album, artis, genre, folder, dan pencarian. */
interface CatalogRepository {
    fun observeAlbums(): Flow<List<Album>>
    fun observeAlbum(id: Long): Flow<Album?>
    fun observeAlbumTracks(id: Long): Flow<List<Track>>
    fun observeFavoriteAlbums(limit: Int): Flow<List<Album>>

    fun observeArtists(): Flow<List<Artist>>
    fun observeArtist(id: Long): Flow<Artist?>
    fun observeArtistTracks(id: Long): Flow<List<Track>>
    fun observeArtistAlbums(id: Long): Flow<List<Album>>
    fun observeFavoriteArtists(limit: Int): Flow<List<Artist>>

    fun observeGenres(): Flow<List<Genre>>
    fun observeGenreTracks(name: String): Flow<List<Track>>

    fun observeFolders(): Flow<List<MusicFolder>>
    fun observeFolder(id: Long): Flow<MusicFolder?>
    fun observeFolderTracks(id: Long): Flow<List<Track>>

    fun search(query: String): Flow<SearchResults>
}
