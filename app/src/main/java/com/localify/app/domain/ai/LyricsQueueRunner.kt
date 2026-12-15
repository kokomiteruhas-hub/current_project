package com.localify.app.domain.ai

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicInteger

/** Rujukan lagu yang dibutuhkan antrean: alamat file dan penanda hilang. */
data class SongRef(val uri: String, val isMissing: Boolean)

sealed interface RunOutcome {
    /** Antrean habis. */
    data class Drained(val saved: Int, val failed: Int) : RunOutcome
    /** Berhenti sementara; pekerjaan kembali ke antrean. [reason] null berarti mesin sedang sibuk. */
    data class Paused(val reason: BlockReason?) : RunOutcome
}

/**
 * Mengerjakan antrean lirik AI satu per satu. Kode alasan gagal disimpan sebagai teks pada kolom error
 * (UI menerjemahkannya). Database lirik hanya ditulis oleh pipeline di langkah terakhir.
 */
class LyricsQueueRunner(
    private val jobs: LyricsJobRepository,
    private val findSong: suspend (songId: String) -> SongRef?,
    private val deviceStatus: suspend () -> DeviceStatus,
    private val protectionSettings: suspend () -> ProtectionSettings,
    private val generate: suspend (songId: String, audioUri: String, onProgress: (PipelineStage, Int) -> Unit) -> PipelineResult
) {
    /** Id pekerjaan yang sedang dikerjakan, atau null. Dipakai pekerja untuk menandai pembatalan oleh pengguna. */
    @Volatile
    var activeJobId: Long? = null
        private set

    suspend fun run(onProgress: (LyricsJob, Int) -> Unit = { _, _ -> }): RunOutcome {
        jobs.recoverInterrupted()
        var saved = 0
        var failed = 0
        while (true) {
            val job = jobs.claimNext() ?: return RunOutcome.Drained(saved, failed)
            activeJobId = job.id
            try {
                val song = findSong(job.songId)
                if (song == null || song.isMissing) {
                    jobs.fail(job.id, ERR_SONG_MISSING)
                    failed++
                    continue
                }
                when (val decision = ProtectionPolicy.evaluate(deviceStatus(), protectionSettings())) {
                    ProtectionDecision.Go -> Unit
                    is ProtectionDecision.Wait -> {
                        jobs.requeue(job.id)
                        return RunOutcome.Paused(decision.reason)
                    }
                    is ProtectionDecision.Refuse -> {
                        jobs.fail(job.id, decision.reason.name)
                        failed++
                        continue
                    }
                }
                val result = generateWithProgress(job, song, onProgress)
                when (result) {
                    is PipelineResult.Saved -> {
                        jobs.complete(job.id)
                        saved++
                    }
                    PipelineResult.ProtectedLyrics -> {
                        jobs.fail(job.id, ERR_PROTECTED_LYRICS)
                        failed++
                    }
                    is PipelineResult.Failed -> when (result.error) {
                        PipelineError.BUSY -> {
                            jobs.requeue(job.id)
                            return RunOutcome.Paused(null)
                        }
                        PipelineError.CANCELLED -> jobs.cancel(job.id)
                        else -> {
                            jobs.fail(job.id, result.error.name)
                            failed++
                        }
                    }
                }
            } catch (e: CancellationException) {
                // Dihentikan sistem atau pengguna: kembali ke antrean; pekerja yang memutuskan apakah dibatalkan.
                withContext(NonCancellable) { jobs.requeue(job.id) }
                throw e
            } finally {
                activeJobId = null
            }
        }
    }

    private suspend fun generateWithProgress(
        job: LyricsJob,
        song: SongRef,
        onProgress: (LyricsJob, Int) -> Unit
    ): PipelineResult = coroutineScope {
        val latest = AtomicInteger(0)
        val ticker = launch {
            var shown = -1
            while (true) {
                delay(PROGRESS_INTERVAL_MS)
                val value = latest.get()
                if (value != shown) {
                    shown = value
                    jobs.updateProgress(job.id, value)
                    onProgress(job, value)
                }
            }
        }
        try {
            generate(job.songId, song.uri) { stage, pct -> latest.set(overallPercent(stage, pct)) }
        } finally {
            ticker.cancel()
        }
    }

    companion object {
        const val ERR_SONG_MISSING = "SONG_MISSING"
        const val ERR_PROTECTED_LYRICS = "PROTECTED_LYRICS"
        private const val PROGRESS_INTERVAL_MS = 1_000L

        /** Baca audio 0%, mengenali 5-95%, menyimpan 98%. */
        fun overallPercent(stage: PipelineStage, stagePercent: Int): Int = when (stage) {
            PipelineStage.READING_AUDIO -> 0
            PipelineStage.RECOGNIZING -> 5 + stagePercent.coerceIn(0, 100) * 90 / 100
            PipelineStage.SAVING -> 98
        }
    }
}
