package com.localify.app.domain.repository

import com.localify.app.domain.model.Track
import com.localify.app.domain.model.UserPlaylist
import kotlinx.coroutines.flow.Flow

interface PlaylistRepository {
    fun observePlaylist(id: Long): Flow<UserPlaylist?>
    fun observePlaylistTracks(id: Long): Flow<List<Track>>
    suspend fun addTrack(playlistId: Long, songId: String)
    suspend fun removeTrack(playlistId: Long, songId: String)
    suspend fun rename(playlistId: Long, name: String)
}
