package com.localify.app.data.repository

import com.localify.app.data.local.dao.PlaylistDao
import com.localify.app.data.local.dao.SongDao
import com.localify.app.domain.model.Track
import com.localify.app.domain.model.UserPlaylist
import com.localify.app.domain.repository.PlaylistRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class LocalPlaylistRepository @Inject constructor(
    private val playlistDao: PlaylistDao,
    private val songDao: SongDao
) : PlaylistRepository {
    override fun observePlaylist(id: Long): Flow<UserPlaylist?> = playlistDao.observeRow(id).map { it?.toDomain() }

    override fun observePlaylistTracks(id: Long): Flow<List<Track>> =
        songDao.observeByPlaylist(id).map { rows -> rows.map { it.toDomain() } }

    override suspend fun addTrack(playlistId: Long, songId: String) = playlistDao.appendSong(playlistId, songId)
    override suspend fun removeTrack(playlistId: Long, songId: String) = playlistDao.removeSong(playlistId, songId)
    override suspend fun rename(playlistId: Long, name: String) = playlistDao.rename(playlistId, name)
}
