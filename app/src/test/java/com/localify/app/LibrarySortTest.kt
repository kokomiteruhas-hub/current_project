package com.localify.app

import com.localify.app.data.repository.escapeLike
import com.localify.app.core.util.formatDuration
import com.localify.app.domain.model.Album
import com.localify.app.domain.model.Artist
import com.localify.app.domain.model.Track
import com.localify.app.domain.model.UserPlaylist
import com.localify.app.feature.library.SortOrder
import com.localify.app.feature.library.filteredBy
import com.localify.app.feature.library.orderedBy
import org.junit.Assert.assertEquals
import org.junit.Test

class LibrarySortTest {
    private fun track(id: String, title: String, artist: String?, album: String? = null, added: Long = 0L) =
        Track(id, title, artist, album, "content://$id", 1000L, false, dateAdded = added)

    private val tracks = listOf(
        track("1", "banana", "Zed", "X", added = 1),
        track("2", "Apple", "Amy", "Y", added = 3),
        track("3", "cherry", null, "Z", added = 2)
    )

    @Test fun tracks_sortByName_ignoresCase() =
        assertEquals(listOf("2", "1", "3"), tracks.orderedBy(SortOrder.Name).map { it.id })

    @Test fun tracks_sortByArtist_nullFirst() =
        assertEquals(listOf("3", "2", "1"), tracks.orderedBy(SortOrder.Artist).map { it.id })

    @Test fun tracks_sortByRecent_newestFirst() =
        assertEquals(listOf("2", "3", "1"), tracks.orderedBy(SortOrder.Recent).map { it.id })

    @Test fun tracks_filter_matchesTitleArtistAlbum_caseInsensitive() {
        assertEquals(listOf("2"), tracks.filteredBy("APP").map { it.id })
        assertEquals(listOf("1"), tracks.filteredBy("zed").map { it.id })
        assertEquals(listOf("3"), tracks.filteredBy("z").filter { it.artist == null }.map { it.id })
        assertEquals(3, tracks.filteredBy("  ").size)
    }

    @Test fun albums_sortByCount_desc() {
        val albums = listOf(Album(1, "A", null, null, null, 2), Album(2, "B", null, null, null, 9))
        assertEquals(listOf(2L, 1L), albums.orderedBy(SortOrder.Count).map { it.id })
    }

    @Test fun artists_sortByName() {
        val artists = listOf(Artist(1, "beta", 1, 1, null), Artist(2, "Alpha", 1, 1, null))
        assertEquals(listOf(2L, 1L), artists.orderedBy(SortOrder.Name).map { it.id })
    }

    @Test fun playlists_sortByRecent() {
        val lists = listOf(UserPlaylist(1, "a", 0, 10), UserPlaylist(2, "b", 0, 20))
        assertEquals(listOf(2L, 1L), lists.orderedBy(SortOrder.Recent).map { it.id })
    }

    @Test fun escapeLike_escapesWildcards() {
        assertEquals("50\\%\\_a\\\\", escapeLike("50%_a\\"))
        assertEquals("plain", escapeLike("plain"))
    }

    @Test fun formatDuration_minutesAndSeconds() {
        assertEquals("0:00", formatDuration(0))
        assertEquals("2:05", formatDuration(125_000))
        assertEquals("0:00", formatDuration(-5))
        assertEquals("61:01", formatDuration(3_661_000))
    }
}
