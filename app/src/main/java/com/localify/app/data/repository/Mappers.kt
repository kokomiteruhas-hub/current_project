package com.localify.app.data.repository

import com.localify.app.data.local.dao.AlbumRow
import com.localify.app.data.local.dao.ArtistRow
import com.localify.app.data.local.dao.FolderRow
import com.localify.app.data.local.dao.GenreRow
import com.localify.app.data.local.dao.PlaylistRow
import com.localify.app.data.local.dao.SongRow
import com.localify.app.domain.model.Album
import com.localify.app.domain.model.Artist
import com.localify.app.domain.model.Genre
import com.localify.app.domain.model.MusicFolder
import com.localify.app.domain.model.Track
import com.localify.app.domain.model.UserPlaylist

fun SongRow.toDomain() = Track(
    id = id,
    title = title,
    artist = artistName,
    album = albumTitle,
    uri = uri,
    durationMs = durationMs,
    isMissing = isMissing,
    artworkPath = artworkPath,
    albumId = albumId,
    artistId = artistId,
    dateAdded = dateAdded,
    folderId = folderId,
    sizeBytes = sizeBytes,
    year = year,
    lastModified = lastModified,
    mimeType = mimeType,
    volumeName = volumeName,
    relativePath = relativePath
)

fun PlaylistRow.toDomain() = UserPlaylist(
    id = id,
    name = name,
    trackCount = trackCount,
    createdAt = createdAt,
    artworkPath = artworkPath
)

fun AlbumRow.toDomain() = Album(id, title, artistName, year, artworkPath, trackCount)

fun ArtistRow.toDomain() = Artist(id, name, trackCount, albumCount, artworkPath)

fun GenreRow.toDomain() = Genre(name, trackCount)

fun FolderRow.toDomain() = MusicFolder(id, displayName, lastScannedAt, trackCount)
