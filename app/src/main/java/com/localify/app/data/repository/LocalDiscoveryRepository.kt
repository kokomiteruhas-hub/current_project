package com.localify.app.data.repository

import com.localify.app.data.local.dao.FavoriteDao
import com.localify.app.data.local.dao.PlayHistoryDao
import com.localify.app.data.local.dao.RadioCandidateRow
import com.localify.app.data.local.dao.SongDao
import com.localify.app.domain.model.PlayStat
import com.localify.app.domain.model.SmartPlaylist
import com.localify.app.domain.model.Track
import com.localify.app.domain.repository.DiscoveryRepository
import com.localify.app.domain.smart.RadioItem
import com.localify.app.domain.smart.selectRadio
import com.localify.app.domain.smart.smartShuffle as weightedSmartShuffle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class LocalDiscoveryRepository @Inject constructor(
    private val songDao: SongDao,
    private val playHistoryDao: PlayHistoryDao,
    private val favoriteDao: FavoriteDao
) : DiscoveryRepository {

    override fun observeSmartPlaylist(type: SmartPlaylist): Flow<List<Track>> {
        val rows = when (type) {
            SmartPlaylist.RecentlyAdded -> songDao.observeRecentlyAdded(100)
            SmartPlaylist.MostPlayed -> songDao.observeMostPlayed(50)
            SmartPlaylist.NeverPlayed -> songDao.observeNeverPlayed(200)
            SmartPlaylist.NotPlayedLately ->
                songDao.observeNotPlayedSince(System.currentTimeMillis() - 30L * DAY_MS, 100)
        }
        return rows.map { list -> list.map { it.toDomain() }.filterNot { it.isMissing } }
    }

    override suspend fun recommendations(limit: Int): List<Track> {
        val rows = songDao.getRecommendedFromTopArtists(limit)
            .ifEmpty { songDao.getRandomNeverPlayed(limit) }
            .ifEmpty { songDao.getRandom(limit) }
        return rows.map { it.toDomain() }
    }

    override suspend fun buildRadio(seedSongId: String, size: Int): List<Track> {
        val seed = songDao.getById(seedSongId) ?: return emptyList()
        val related = songDao.getRadioCandidates(seed.id, seed.artistId, seed.albumId, seed.genre)
        // Bila lagu mirip sedikit, lengkapi dengan lagu acak agar antrean tetap terisi.
        val pool = if (related.size >= size) related else related + songDao.getRandomRadioCandidates(seed.id, size * 3)
        val ids = selectRadio(
            seed = RadioItem(seed.id, seed.artistId, seed.albumId, seed.genre, seed.year),
            candidates = pool.map { it.toItem() },
            favoriteIds = favoriteDao.getIds().toSet(),
            size = size - 1
        )
        val byId = songDao.getRowsByIds(listOf(seed.id) + ids).associateBy { it.id }
        return (listOf(seed.id) + ids).mapNotNull { byId[it]?.toDomain() }.filterNot { it.isMissing }
    }

    override suspend fun smartShuffle(tracks: List<Track>): List<Track> {
        val stats = playHistoryDao.getPlayStats().associate { it.songId to PlayStat(it.songId, it.plays, it.lastPlayedAt) }
        return weightedSmartShuffle(tracks, stats, favoriteDao.getIds().toSet(), System.currentTimeMillis())
    }

    private fun RadioCandidateRow.toItem() = RadioItem(id, artistId, albumId, genre, year)

    private companion object {
        const val DAY_MS = 24L * 60 * 60 * 1000
    }
}
