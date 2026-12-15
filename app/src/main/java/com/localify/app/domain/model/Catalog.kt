package com.localify.app.domain.model

data class Album(
    val id: Long,
    val title: String,
    val artist: String?,
    val year: Int?,
    val artworkPath: String?,
    val trackCount: Int
)

data class Artist(
    val id: Long,
    val name: String,
    val trackCount: Int,
    val albumCount: Int,
    val artworkPath: String?
)

data class Genre(val name: String, val trackCount: Int)

data class SearchResults(
    val songs: List<Track> = emptyList(),
    val artists: List<Artist> = emptyList(),
    val albums: List<Album> = emptyList(),
    val playlists: List<UserPlaylist> = emptyList(),
    val genres: List<Genre> = emptyList(),
    val folders: List<MusicFolder> = emptyList()
) {
    val isEmpty: Boolean
        get() = songs.isEmpty() && artists.isEmpty() && albums.isEmpty() &&
            playlists.isEmpty() && genres.isEmpty() && folders.isEmpty()
}
