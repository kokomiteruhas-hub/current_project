package com.localify.app.data.repository

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.localify.app.data.local.LocalifyDatabase
import com.localify.app.data.local.entity.AiJob
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AiJobCleanupTest {
    private lateinit var db: LocalifyDatabase

    @Before fun setUp() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(ctx, LocalifyDatabase::class.java).allowMainThreadQueries().build()
    }

    @After fun tearDown() { db.close() }

    private suspend fun job(status: String, finishedAt: Long?, songId: String = "s"): Long =
        db.aiJobDao().insert(
            AiJob(kind = "LYRICS", mediaType = "SONG", mediaId = songId, status = status, modelId = "m", queuedAt = 1L, finishedAt = finishedAt)
        )

    @Test fun deletesOnlyOldFinalJobs() = runBlocking {
        val dao = db.aiJobDao()
        val oldDone = job("DONE", 1_000L)
        val oldFailed = job("FAILED", 2_000L)
        val oldCancelled = job("CANCELLED", 3_000L)
        val recentDone = job("DONE", 9_000L)
        val queued = job("QUEUED", null)
        val running = job("RUNNING", null)
        val finalWithoutTime = job("FAILED", null)

        val removed = dao.deleteFinishedBefore(5_000L)

        assertEquals(3, removed)
        assertNull(dao.getById(oldDone))
        assertNull(dao.getById(oldFailed))
        assertNull(dao.getById(oldCancelled))
        assertNotNull(dao.getById(recentDone))
        assertNotNull(dao.getById(queued))
        assertNotNull(dao.getById(running))
        assertNotNull(dao.getById(finalWithoutTime))
    }

    @Test fun nothingToDelete_returnsZero() = runBlocking {
        job("DONE", 9_000L)
        assertEquals(0, db.aiJobDao().deleteFinishedBefore(5_000L))
    }
}
