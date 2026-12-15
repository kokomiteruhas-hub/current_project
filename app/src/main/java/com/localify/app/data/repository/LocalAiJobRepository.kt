package com.localify.app.data.repository

import androidx.room.withTransaction
import com.localify.app.data.local.LocalifyDatabase
import com.localify.app.data.local.dao.AiJobDao
import com.localify.app.data.local.entity.AiJob
import com.localify.app.domain.ai.AiJobStatus
import com.localify.app.domain.ai.LyricsJob
import com.localify.app.domain.ai.LyricsJobRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class LocalAiJobRepository(
    private val db: LocalifyDatabase,
    private val dao: AiJobDao
) : LyricsJobRepository {

    override suspend fun enqueue(songId: String, modelId: String, language: String?): Long = db.withTransaction {
        dao.findActive(songId)?.id ?: dao.insert(
            AiJob(
                kind = KIND,
                mediaType = MEDIA_TYPE,
                mediaId = songId,
                status = AiJobStatus.QUEUED.name,
                modelId = modelId,
                language = language,
                queuedAt = System.currentTimeMillis()
            )
        )
    }

    override suspend fun claimNext(): LyricsJob? = db.withTransaction {
        if (dao.runningCount() > 0) return@withTransaction null
        val next = dao.firstQueued() ?: return@withTransaction null
        if (dao.markRunning(next.id) == 0) return@withTransaction null
        dao.getById(next.id)?.toDomain()
    }

    override suspend fun updateProgress(id: Long, progress: Int) {
        dao.updateProgress(id, progress.coerceIn(0, 100))
    }

    override suspend fun complete(id: Long) {
        dao.finish(id, AiJobStatus.DONE.name, null, System.currentTimeMillis())
    }

    override suspend fun fail(id: Long, error: String) {
        dao.finish(id, AiJobStatus.FAILED.name, error.take(MAX_ERROR_CHARS), System.currentTimeMillis())
    }

    override suspend fun cancel(id: Long) {
        dao.finish(id, AiJobStatus.CANCELLED.name, null, System.currentTimeMillis())
    }

    override suspend fun requeue(id: Long) {
        dao.requeue(id)
    }

    override suspend fun recoverInterrupted(): Int = dao.requeueInterrupted()

    override fun observeLatest(songId: String): Flow<LyricsJob?> = dao.observeLatest(songId).map { it?.toDomain() }

    override fun observeActive(): Flow<List<LyricsJob>> = dao.observeActive().map { list -> list.map { it.toDomain() } }

    private fun AiJob.toDomain() = LyricsJob(
        id = id,
        songId = mediaId,
        modelId = modelId,
        language = language,
        status = runCatching { AiJobStatus.valueOf(status) }.getOrDefault(AiJobStatus.FAILED),
        progress = progress,
        attempts = attempts,
        error = error,
        queuedAt = queuedAt,
        finishedAt = finishedAt
    )

    private companion object {
        const val KIND = "LYRICS"
        const val MEDIA_TYPE = "SONG"
        const val MAX_ERROR_CHARS = 300
    }
}
