package com.localify.app.domain.ai

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class LyricsQueueRunnerTest {

    private class FakeJobs : LyricsJobRepository {
        val jobs = mutableListOf<LyricsJob>()
        private var nextId = 1L

        private fun update(id: Long, f: (LyricsJob) -> LyricsJob) {
            val i = jobs.indexOfFirst { it.id == id }
            if (i >= 0) jobs[i] = f(jobs[i])
        }
        private fun isActive(j: LyricsJob) = j.status == AiJobStatus.QUEUED || j.status == AiJobStatus.RUNNING
        fun get(id: Long): LyricsJob = jobs.first { it.id == id }

        override suspend fun enqueue(songId: String, modelId: String, language: String?): Long {
            jobs.firstOrNull { it.songId == songId && isActive(it) }?.let { return it.id }
            val id = nextId++
            jobs.add(LyricsJob(id, songId, modelId, language, AiJobStatus.QUEUED, 0, 0, null, id, null))
            return id
        }
        override suspend fun claimNext(): LyricsJob? {
            if (jobs.any { it.status == AiJobStatus.RUNNING }) return null
            val next = jobs.filter { it.status == AiJobStatus.QUEUED }.minByOrNull { it.id } ?: return null
            update(next.id) { it.copy(status = AiJobStatus.RUNNING, attempts = it.attempts + 1, progress = 0) }
            return get(next.id)
        }
        override suspend fun updateProgress(id: Long, progress: Int) {
            update(id) { if (it.status == AiJobStatus.RUNNING) it.copy(progress = progress.coerceIn(0, 100)) else it }
        }
        override suspend fun complete(id: Long) {
            update(id) { if (isActive(it)) it.copy(status = AiJobStatus.DONE, progress = 100, finishedAt = 1L) else it }
        }
        override suspend fun fail(id: Long, error: String) {
            update(id) { if (isActive(it)) it.copy(status = AiJobStatus.FAILED, error = error, finishedAt = 1L) else it }
        }
        override suspend fun cancel(id: Long) {
            update(id) { if (isActive(it)) it.copy(status = AiJobStatus.CANCELLED, finishedAt = 1L) else it }
        }
        override suspend fun requeue(id: Long) {
            update(id) { if (it.status == AiJobStatus.RUNNING) it.copy(status = AiJobStatus.QUEUED, progress = 0) else it }
        }
        override suspend fun recoverInterrupted(): Int {
            val running = jobs.filter { it.status == AiJobStatus.RUNNING }
            running.forEach { r -> update(r.id) { it.copy(status = AiJobStatus.QUEUED, progress = 0) } }
            return running.size
        }
        override fun observeLatest(songId: String): Flow<LyricsJob?> = emptyFlow()
        override fun observeActive(): Flow<List<LyricsJob>> = emptyFlow()
    }

    private class Rig {
        val jobs = FakeJobs()
        val songs = mutableMapOf<String, SongRef>()
        var device = DeviceStatus(80, false, false, 0, 10L * 1024 * 1024 * 1024)
        var settings = ProtectionSettings()
        val results = mutableMapOf<String, PipelineResult>()
        var throwCancel = false
        val generated = mutableListOf<String>()

        val runner = LyricsQueueRunner(
            jobs = jobs,
            findSong = { songs[it] },
            deviceStatus = { device },
            protectionSettings = { settings },
            generate = { id, _, progress ->
                generated.add(id)
                if (throwCancel) throw CancellationException("batal")
                progress(PipelineStage.RECOGNIZING, 50)
                results[id] ?: PipelineResult.Saved(3)
            }
        )

        fun song(id: String) { songs[id] = SongRef("content://" + id, false) }
        fun queue(vararg ids: String) = runBlocking { ids.forEach { jobs.enqueue(it, "m", null) } }
        fun run(): RunOutcome = runBlocking { runner.run() }
        fun statusOf(songId: String): AiJobStatus = jobs.jobs.first { it.songId == songId }.status
        fun errorOf(songId: String): String? = jobs.jobs.first { it.songId == songId }.error
    }

    @Test fun processesAllQueued_inOrder_andCompletesJobs() {
        val rig = Rig()
        rig.song("s1"); rig.song("s2")
        rig.queue("s1", "s2")
        assertEquals(RunOutcome.Drained(2, 0), rig.run())
        assertEquals(listOf("s1", "s2"), rig.generated)
        assertEquals(AiJobStatus.DONE, rig.statusOf("s1"))
        assertEquals(AiJobStatus.DONE, rig.statusOf("s2"))
        assertEquals(null, rig.runner.activeJobId)
    }

    @Test fun missingSong_failsJob_andContinues() {
        val rig = Rig()
        rig.songs["s1"] = SongRef("content://s1", true)
        rig.song("s2")
        rig.queue("s1", "s2", "s3")
        assertEquals(RunOutcome.Drained(1, 2), rig.run())
        assertEquals("SONG_MISSING", rig.errorOf("s1"))
        assertEquals(AiJobStatus.DONE, rig.statusOf("s2"))
        assertEquals("SONG_MISSING", rig.errorOf("s3"))
    }

    @Test fun protectionWait_requeuesAndPauses_withoutRunningPipeline() {
        val rig = Rig()
        rig.song("s1")
        rig.device = rig.device.copy(isPowerSaveMode = true)
        rig.queue("s1")
        assertEquals(RunOutcome.Paused(BlockReason.POWER_SAVE), rig.run())
        assertEquals(AiJobStatus.QUEUED, rig.statusOf("s1"))
        assertTrue(rig.generated.isEmpty())
    }

    @Test fun protectionRefuse_failsJobsAndContinues() {
        val rig = Rig()
        rig.song("s1"); rig.song("s2")
        rig.device = rig.device.copy(freeBytes = 0L)
        rig.queue("s1", "s2")
        assertEquals(RunOutcome.Drained(0, 2), rig.run())
        assertEquals("NOT_ENOUGH_SPACE", rig.errorOf("s1"))
        assertEquals("NOT_ENOUGH_SPACE", rig.errorOf("s2"))
        assertTrue(rig.generated.isEmpty())
    }

    @Test fun pipelineFailures_failJobWithReasonCode() {
        val rig = Rig()
        rig.song("s1"); rig.song("s2")
        rig.results["s1"] = PipelineResult.Failed(PipelineError.AUDIO_TOO_LONG)
        rig.results["s2"] = PipelineResult.ProtectedLyrics
        rig.queue("s1", "s2")
        assertEquals(RunOutcome.Drained(0, 2), rig.run())
        assertEquals("AUDIO_TOO_LONG", rig.errorOf("s1"))
        assertEquals("PROTECTED_LYRICS", rig.errorOf("s2"))
    }

    @Test fun busyEngine_requeuesAndPausesWithoutReason() {
        val rig = Rig()
        rig.song("s1")
        rig.results["s1"] = PipelineResult.Failed(PipelineError.BUSY)
        rig.queue("s1")
        assertEquals(RunOutcome.Paused(null), rig.run())
        assertEquals(AiJobStatus.QUEUED, rig.statusOf("s1"))
    }

    @Test fun coroutineCancellation_requeuesJob_andRethrows() {
        val rig = Rig()
        rig.song("s1")
        rig.throwCancel = true
        rig.queue("s1")
        val thrown = try { rig.run(); null } catch (e: CancellationException) { e }
        assertNotNull("pembatalan harus diteruskan", thrown)
        assertEquals(AiJobStatus.QUEUED, rig.statusOf("s1"))
        assertEquals(null, rig.runner.activeJobId)
    }

    @Test fun interruptedJob_isRecoveredAndFinished() {
        val rig = Rig()
        rig.song("s1")
        rig.queue("s1")
        runBlocking { rig.jobs.claimNext() }
        assertEquals(AiJobStatus.RUNNING, rig.statusOf("s1"))
        assertEquals(RunOutcome.Drained(1, 0), rig.run())
        val job = rig.jobs.jobs.first { it.songId == "s1" }
        assertEquals(AiJobStatus.DONE, job.status)
        assertEquals(2, job.attempts)
    }

    @Test fun overallPercent_mapsStages() {
        assertEquals(0, LyricsQueueRunner.overallPercent(PipelineStage.READING_AUDIO, 0))
        assertEquals(5, LyricsQueueRunner.overallPercent(PipelineStage.RECOGNIZING, 0))
        assertEquals(50, LyricsQueueRunner.overallPercent(PipelineStage.RECOGNIZING, 50))
        assertEquals(95, LyricsQueueRunner.overallPercent(PipelineStage.RECOGNIZING, 100))
        assertEquals(95, LyricsQueueRunner.overallPercent(PipelineStage.RECOGNIZING, 150))
        assertEquals(98, LyricsQueueRunner.overallPercent(PipelineStage.SAVING, 100))
    }
}
