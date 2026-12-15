package com.localify.app

import com.localify.app.data.local.dao.PlaylistRow
import com.localify.app.data.local.dao.SongRow
import com.localify.app.data.repository.toDomain
import com.localify.app.domain.model.Track
import com.localify.app.domain.model.UserPlaylist
import com.localify.app.domain.repository.LibraryRepository
import com.localify.app.domain.usecase.CreatePlaylistUseCase
import com.localify.app.domain.usecase.SearchTracksUseCase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private class FakeRepository : LibraryRepository {
    val createdNames = mutableListOf<String>()
    var lastQuery: String? = null
    override fun observeTracks(): Flow<List<Track>> = flowOf(emptyList())
    override fun searchTracks(query: String): Flow<List<Track>> { lastQuery = query; return flowOf(emptyList()) }
    override fun observeRecentlyAdded(limit: Int): Flow<List<Track>> = flowOf(emptyList())
    override fun observeRecentlyPlayed(limit: Int): Flow<List<Track>> = flowOf(emptyList())
    override fun observeMostPlayed(limit: Int): Flow<List<Track>> = flowOf(emptyList())
    override fun observeFavoriteTracks(): Flow<List<Track>> = flowOf(emptyList())
    override fun observeFavoriteIds(): Flow<Set<String>> = flowOf(emptySet())
    override fun observePlaylists(): Flow<List<UserPlaylist>> = flowOf(emptyList())
    override suspend fun createPlaylist(name: String): Long { createdNames += name; return 1L }
    override suspend fun deletePlaylist(playlistId: Long) = Unit
    override suspend fun setFavorite(songId: String, favorite: Boolean) = Unit
}

class LibraryUseCasesTest {
    @Test
    fun createPlaylist_blankName_returnsNullAndDoesNotCreate() = runTest {
        val repo = FakeRepository()
        assertNull(CreatePlaylistUseCase(repo)("   "))
        assertEquals(emptyList<String>(), repo.createdNames)
    }

    @Test
    fun createPlaylist_trimsName() = runTest {
        val repo = FakeRepository()
        assertEquals(1L, CreatePlaylistUseCase(repo)("  Santai  "))
        assertEquals(listOf("Santai"), repo.createdNames)
    }

    @Test
    fun search_blankQuery_doesNotHitRepository() = runTest {
        val repo = FakeRepository()
        assertEquals(emptyList<Track>(), SearchTracksUseCase(repo)("  ").first())
        assertNull(repo.lastQuery)
    }

    @Test
    fun search_trimsQuery() = runTest {
        val repo = FakeRepository()
        SearchTracksUseCase(repo)(" abc ").first()
        assertEquals("abc", repo.lastQuery)
    }

    @Test
    fun mappers_mapRowsToDomain() {
        val track = SongRow("id1", "Judul", "Artis", "Album", "content://x", 1000L, false, 5L, "/a/b.img", 7L, 8L).toDomain()
        assertEquals(Track("id1", "Judul", "Artis", "Album", "content://x", 1000L, false, "/a/b.img", 7L, 8L, 5L), track)
        assertEquals(UserPlaylist(2L, "P", 3, 9L, "/c.img"), PlaylistRow(2L, "P", 9L, 3, "/c.img").toDomain())
    }
}
