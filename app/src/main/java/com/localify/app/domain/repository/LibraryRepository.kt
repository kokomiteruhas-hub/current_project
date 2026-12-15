package com.localify.app.domain.repository

import com.localify.app.domain.model.Track
import com.localify.app.domain.model.UserPlaylist
import kotlinx.coroutines.flow.Flow

interface LibraryRepository {
    fun observeTracks(): Flow<List<Track>>

    /** Kolam ringan lagu bersampul dan tersedia untuk header Home. Bawaan kosong agar implementasi lain tidak wajib menyediakannya. */
    fun observeFeaturedSongs(): Flow<List<com.localify.app.domain.home.FeaturedSong>> = kotlinx.coroutines.flow.flowOf(emptyList())

    /** Indeks ringan Media Feed untuk lagu. Bawaan kosong. */
    suspend fun feedMusicIndex(): List<com.localify.app.domain.feed.FeedSongCandidate> = emptyList()

    /** Data lengkap lagu menurut id (urutan mengikuti [ids]; yang tidak ada dilewati). */
    suspend fun tracksByIds(ids: List<String>): List<Track> = emptyList()
    fun searchTracks(query: String): Flow<List<Track>>
    fun observeRecentlyAdded(limit: Int): Flow<List<Track>>
    fun observeRecentlyPlayed(limit: Int): Flow<List<Track>>
    fun observeMostPlayed(limit: Int): Flow<List<Track>>
    fun observeFavoriteTracks(): Flow<List<Track>>
    fun observeFavoriteIds(): Flow<Set<String>>

    /** Statistik putar per id lagu (hanya lagu yang pernah diputar). Bawaan kosong agar implementasi lain tidak wajib menyediakannya. */
    fun observePlayStats(): Flow<Map<String, com.localify.app.domain.model.SongPlayStat>> = kotlinx.coroutines.flow.flowOf(emptyMap())
    fun observePlaylists(): Flow<List<UserPlaylist>>

    suspend fun createPlaylist(name: String): Long
    suspend fun deletePlaylist(playlistId: Long)
    suspend fun setFavorite(songId: String, favorite: Boolean)
}
