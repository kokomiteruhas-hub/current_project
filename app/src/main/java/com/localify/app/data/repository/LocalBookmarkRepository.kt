package com.localify.app.data.repository

import com.localify.app.data.local.dao.VideoBookmarkDao
import com.localify.app.data.local.dao.VideoDao
import com.localify.app.data.local.entity.VideoBookmarkEntity
import com.localify.app.domain.repository.BookmarkRepository
import com.localify.app.domain.repository.VideoBookmark
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class LocalBookmarkRepository @Inject constructor(
    private val dao: VideoBookmarkDao,
    private val videoDao: VideoDao
) : BookmarkRepository {
    override suspend fun mediaKeyOf(videoId: String): String = videoDao.getById(videoId)?.canonicalKey ?: videoId

    override fun observe(mediaKey: String): Flow<List<VideoBookmark>> =
        dao.observeFor(mediaKey).map { rows -> rows.map { VideoBookmark(it.id, it.positionMs, it.name) } }

    override suspend fun add(mediaKey: String, positionMs: Long): Boolean {
        val pos = positionMs.coerceAtLeast(0L)
        if (dao.countNear(mediaKey, pos - NEAR_MS, pos + NEAR_MS) > 0) return false
        dao.insert(VideoBookmarkEntity(videoKey = mediaKey, positionMs = pos))
        return true
    }

    override suspend fun rename(id: Long, name: String) = dao.rename(id, name.trim().take(MAX_NAME))
    override suspend fun delete(id: Long) = dao.delete(id)

    private companion object { const val NEAR_MS = 1_000L; const val MAX_NAME = 60 }
}
