package com.localify.app.feature.library

import com.localify.app.domain.model.Album
import com.localify.app.domain.model.Artist
import com.localify.app.domain.model.MusicFolder
import com.localify.app.domain.model.Track
import com.localify.app.domain.model.UserPlaylist

enum class SortOrder(val label: String) {
    Name("Nama"), Artist("Artis"), Recent("Terbaru"), Count("Jumlah lagu")
}

private val ci = String.CASE_INSENSITIVE_ORDER

@JvmName("orderTracks")
fun List<Track>.orderedBy(order: SortOrder): List<Track> = when (order) {
    SortOrder.Name -> sortedWith(compareBy<Track, String>(ci) { it.title })
    SortOrder.Artist -> sortedWith(compareBy<Track, String>(ci) { it.artist.orEmpty() }.thenBy(ci) { it.title })
    SortOrder.Recent -> sortedByDescending { it.dateAdded }
    SortOrder.Count -> this
}

@JvmName("orderAlbums")
fun List<Album>.orderedBy(order: SortOrder): List<Album> = when (order) {
    SortOrder.Artist -> sortedWith(compareBy<Album, String>(ci) { it.artist.orEmpty() }.thenBy(ci) { it.title })
    SortOrder.Count -> sortedByDescending { it.trackCount }
    else -> sortedWith(compareBy<Album, String>(ci) { it.title })
}

@JvmName("orderArtists")
fun List<Artist>.orderedBy(order: SortOrder): List<Artist> = when (order) {
    SortOrder.Count -> sortedByDescending { it.trackCount }
    else -> sortedWith(compareBy<Artist, String>(ci) { it.name })
}

@JvmName("orderPlaylists")
fun List<UserPlaylist>.orderedBy(order: SortOrder): List<UserPlaylist> = when (order) {
    SortOrder.Recent -> sortedByDescending { it.createdAt }
    SortOrder.Count -> sortedByDescending { it.trackCount }
    else -> sortedWith(compareBy<UserPlaylist, String>(ci) { it.name })
}

@JvmName("orderFolders")
fun List<MusicFolder>.orderedBy(order: SortOrder): List<MusicFolder> = when (order) {
    SortOrder.Count -> sortedByDescending { it.trackCount }
    else -> sortedWith(compareBy<MusicFolder, String>(ci) { it.displayName })
}

private fun String?.has(query: String) = this != null && contains(query, ignoreCase = true)

@JvmName("filterTracks")
fun List<Track>.filteredBy(query: String): List<Track> {
    val q = query.trim()
    return if (q.isEmpty()) this else filter { it.title.has(q) || it.artist.has(q) || it.album.has(q) }
}

@JvmName("filterAlbums")
fun List<Album>.filteredBy(query: String): List<Album> {
    val q = query.trim()
    return if (q.isEmpty()) this else filter { it.title.has(q) || it.artist.has(q) }
}

@JvmName("filterArtists")
fun List<Artist>.filteredBy(query: String): List<Artist> {
    val q = query.trim()
    return if (q.isEmpty()) this else filter { it.name.has(q) }
}

@JvmName("filterPlaylists")
fun List<UserPlaylist>.filteredBy(query: String): List<UserPlaylist> {
    val q = query.trim()
    return if (q.isEmpty()) this else filter { it.name.has(q) }
}

@JvmName("filterFolders")
fun List<MusicFolder>.filteredBy(query: String): List<MusicFolder> {
    val q = query.trim()
    return if (q.isEmpty()) this else filter { it.displayName.has(q) }
}
