package com.localify.app.data.ai

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.localify.app.domain.ai.AiSettingsRepository
import com.localify.app.domain.ai.LyricsJobRepository
import com.localify.app.domain.ai.ModelCatalog
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

sealed interface EnqueueResult {
    data class Queued(val jobId: Long) : EnqueueResult
    data object AiDisabled : EnqueueResult
    data object ModelMissing : EnqueueResult
}

/** Pintu untuk tombol "Buat lirik (AI)": mengantre lagu lalu membangunkan pekerja latar. */
@Singleton
class LyricsJobScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val jobs: LyricsJobRepository,
    private val settings: AiSettingsRepository,
    private val models: ModelManager,
    private val replaceFlags: ReplaceFlagStore
) {
    /** [confirmedReplace] = true hanya bila pengguna sudah menyetujui mengganti lirik file/impor/suntingan. */
    suspend fun enqueue(songId: String, confirmedReplace: Boolean = false): EnqueueResult {
        val s = settings.observe().first()
        if (!s.enabled) return EnqueueResult.AiDisabled
        val spec = ModelCatalog.byId(s.activeModelId) ?: return EnqueueResult.ModelMissing
        if (models.installedFile(spec) == null) return EnqueueResult.ModelMissing
        replaceFlags.set(songId, confirmedReplace) // selalu ditulis atau dihapus: aman secara bawaan
        val jobId = jobs.enqueue(songId, spec.id, s.defaultLanguage)
        val request = OneTimeWorkRequestBuilder<LyricsWorker>()
            .setBackoffCriteria(BackoffPolicy.LINEAR, 5, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(UNIQUE_NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
        return EnqueueResult.Queued(jobId)
    }

    /** Membatalkan seluruh antrean lirik AI. */
    suspend fun cancelAll() {
        WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_NAME)
        jobs.observeActive().first().forEach { jobs.cancel(it.id) }
    }

    private companion object {
        const val UNIQUE_NAME = "lyrics_ai_queue"
    }
}
