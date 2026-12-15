package com.localify.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.localify.app.data.local.entity.AiJob
import kotlinx.coroutines.flow.Flow

@Dao
interface AiJobDao {
    @Insert
    suspend fun insert(job: AiJob): Long

    @Query("SELECT * FROM ai_jobs WHERE id = :id")
    suspend fun getById(id: Long): AiJob?

    @Query(
        "SELECT * FROM ai_jobs WHERE kind = 'LYRICS' AND mediaType = 'SONG' AND mediaId = :songId " +
            "AND status IN ('QUEUED', 'RUNNING') ORDER BY id DESC LIMIT 1"
    )
    suspend fun findActive(songId: String): AiJob?

    @Query("SELECT COUNT(*) FROM ai_jobs WHERE status = 'RUNNING'")
    suspend fun runningCount(): Int

    @Query("SELECT * FROM ai_jobs WHERE kind = 'LYRICS' AND status = 'QUEUED' ORDER BY queuedAt ASC, id ASC LIMIT 1")
    suspend fun firstQueued(): AiJob?

    @Query("UPDATE ai_jobs SET status = 'RUNNING', attempts = attempts + 1, progress = 0, error = NULL WHERE id = :id AND status = 'QUEUED'")
    suspend fun markRunning(id: Long): Int

    @Query("UPDATE ai_jobs SET progress = :progress WHERE id = :id AND status = 'RUNNING'")
    suspend fun updateProgress(id: Long, progress: Int): Int

    @Query(
        "UPDATE ai_jobs SET status = :status, error = :error, finishedAt = :now, " +
            "progress = CASE WHEN :status = 'DONE' THEN 100 ELSE progress END " +
            "WHERE id = :id AND status IN ('QUEUED', 'RUNNING')"
    )
    suspend fun finish(id: Long, status: String, error: String?, now: Long): Int

    @Query("UPDATE ai_jobs SET status = 'QUEUED', progress = 0 WHERE id = :id AND status = 'RUNNING'")
    suspend fun requeue(id: Long): Int

    @Query("UPDATE ai_jobs SET status = 'QUEUED', progress = 0 WHERE status = 'RUNNING'")
    suspend fun requeueInterrupted(): Int

    @Query("SELECT * FROM ai_jobs WHERE kind = 'LYRICS' AND mediaType = 'SONG' AND mediaId = :songId ORDER BY id DESC LIMIT 1")
    fun observeLatest(songId: String): Flow<AiJob?>

    @Query("SELECT * FROM ai_jobs WHERE status IN ('QUEUED', 'RUNNING') ORDER BY id ASC")
    fun observeActive(): Flow<List<AiJob>>

    /** Menghapus catatan yang sudah final (DONE/FAILED/CANCELLED) dan selesai sebelum [before]. Antre/berjalan tidak disentuh. */
    @Query(
        "DELETE FROM ai_jobs WHERE status IN ('DONE', 'FAILED', 'CANCELLED') " +
            "AND finishedAt IS NOT NULL AND finishedAt < :before"
    )
    suspend fun deleteFinishedBefore(before: Long): Int

    /** Belum punya pemanggil: lagu tidak pernah dihapus dari database (hanya isMissing). Dicadangkan untuk Phase 9. */
    @Query("DELETE FROM ai_jobs WHERE mediaType = 'SONG' AND mediaId = :songId")
    suspend fun deleteForSong(songId: String): Int
}
