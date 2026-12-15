package com.localify.app.domain.ai

import kotlinx.coroutines.flow.Flow

enum class AiJobStatus { QUEUED, RUNNING, DONE, FAILED, CANCELLED }

data class LyricsJob(
    val id: Long,
    val songId: String,
    val modelId: String,
    val language: String?,
    val status: AiJobStatus,
    val progress: Int,
    val attempts: Int,
    val error: String?,
    val queuedAt: Long,
    val finishedAt: Long?
)

/** Antrean pembuatan lirik AI. Satu pekerjaan RUNNING pada satu waktu; pekerjaan selesai tidak bisa dihidupkan lagi. */
interface LyricsJobRepository {
    /** Mengantre lagu. Bila lagu sudah punya pekerjaan QUEUED/RUNNING, id yang sudah ada dikembalikan (tanpa duplikat). */
    suspend fun enqueue(songId: String, modelId: String, language: String?): Long

    /** Mengambil pekerjaan tertua yang antre dan menjadikannya RUNNING. null bila ada yang sedang RUNNING atau antrean kosong. */
    suspend fun claimNext(): LyricsJob?

    suspend fun updateProgress(id: Long, progress: Int)
    suspend fun complete(id: Long)
    suspend fun fail(id: Long, error: String)
    suspend fun cancel(id: Long)

    /** Mengembalikan pekerjaan RUNNING ke QUEUED (misalnya dijeda oleh pelindung baterai/suhu). */
    suspend fun requeue(id: Long)

    /** Dipanggil saat proses mulai: pekerjaan RUNNING yang terputus kembali QUEUED. Mengembalikan jumlahnya. */
    suspend fun recoverInterrupted(): Int

    fun observeLatest(songId: String): Flow<LyricsJob?>
    fun observeActive(): Flow<List<LyricsJob>>
}
