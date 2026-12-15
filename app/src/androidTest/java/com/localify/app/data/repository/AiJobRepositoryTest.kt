package com.localify.app.data.repository

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.localify.app.data.local.LocalifyDatabase
import com.localify.app.domain.ai.AiJobStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AiJobRepositoryTest {
    private lateinit var db: LocalifyDatabase
    private lateinit var repo: LocalAiJobRepository

    @Before fun setUp() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(ctx, LocalifyDatabase::class.java).allowMainThreadQueries().build()
        repo = LocalAiJobRepository(db, db.aiJobDao())
    }

    @After fun tearDown() { db.close() }

    private suspend fun latest(songId: String) = repo.observeLatest(songId).first()

    @Test fun enqueue_isIdempotentWhileActive() = runBlocking {
        val a = repo.enqueue("s1", "m", "auto")
        val b = repo.enqueue("s1", "m", "auto")
        assertEquals(a, b)
        val job = repo.claimNext()!!
        repo.complete(job.id)
        val c = repo.enqueue("s1", "m", "auto")
        assertNotEquals(a, c)
    }

    @Test fun claim_isOneAtATime_andOldestFirst() = runBlocking {
        val a = repo.enqueue("s1", "m", null)
        Thread.sleep(5)
        val b = repo.enqueue("s2", "m", null)
        val first = repo.claimNext()!!
        assertEquals(a, first.id)
        assertEquals(AiJobStatus.RUNNING, first.status)
        assertEquals(1, first.attempts)
        assertNull(repo.claimNext())
        repo.complete(first.id)
        assertEquals(b, repo.claimNext()!!.id)
    }

    @Test fun interruptedJob_returnsToQueueAndCountsAttempts() = runBlocking {
        repo.enqueue("s1", "m", null)
        val first = repo.claimNext()!!
        assertEquals(1, repo.recoverInterrupted())
        assertEquals(AiJobStatus.QUEUED, latest("s1")!!.status)
        val again = repo.claimNext()!!
        assertEquals(first.id, again.id)
        assertEquals(2, again.attempts)
        repo.requeue(again.id)
        assertEquals(AiJobStatus.QUEUED, latest("s1")!!.status)
    }

    @Test fun finishedJobs_cannotBeRevived() = runBlocking {
        val id = repo.enqueue("s1", "m", null)
        repo.cancel(id)
        var j = latest("s1")!!
        assertEquals(AiJobStatus.CANCELLED, j.status)
        assertNotNull(j.finishedAt)
        repo.complete(id)
        repo.fail(id, "tidak boleh")
        j = latest("s1")!!
        assertEquals(AiJobStatus.CANCELLED, j.status)
        assertNull(j.error)

        val id2 = repo.enqueue("s2", "m", null)
        repo.claimNext()
        repo.fail(id2, "lagu tidak terbaca")
        val failed = latest("s2")!!
        assertEquals(AiJobStatus.FAILED, failed.status)
        assertEquals("lagu tidak terbaca", failed.error)
    }

    @Test fun progress_onlyWhileRunning_andClamped() = runBlocking {
        val id = repo.enqueue("s1", "m", null)
        repo.updateProgress(id, 40)
        assertEquals(0, latest("s1")!!.progress)
        repo.claimNext()
        repo.updateProgress(id, 50)
        assertEquals(50, latest("s1")!!.progress)
        repo.updateProgress(id, 500)
        assertEquals(100, latest("s1")!!.progress)
        repo.complete(id)
        assertEquals(AiJobStatus.DONE, latest("s1")!!.status)
        assertEquals(100, latest("s1")!!.progress)
    }

    @Test fun differentSongs_getSeparateJobs() = runBlocking {
        val a = repo.enqueue("s1", "m", null)
        val b = repo.enqueue("s2", "m", null)
        assertNotEquals(a, b)
        assertEquals(2, repo.observeActive().first().size)
    }
}
