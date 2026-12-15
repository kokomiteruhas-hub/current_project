package com.localify.app.data.subtitle

import android.content.Context
import android.net.Uri
import androidx.work.BackoffPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.localify.app.data.ai.ModelManager
import com.localify.app.domain.ai.AiSettingsRepository
import com.localify.app.domain.ai.ModelCatalog
import com.localify.app.domain.subtitle.SubtitleSegmenter
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

sealed interface StartResult {
    data object Started : StartResult
    data object AiDisabled : StartResult
    data object ModelMissing : StartResult
    data object SlotBusy : StartResult
    data class Blocked(val reason: String) : StartResult
}

/**
 * Pintu AI Subtitle: membuat pekerjaan, mengantre WorkManager (nama unik, KEEP), membatalkan/melanjutkan atas permintaan pengguna, dan rekonsiliasi ringan.
 * REPLACE hanya dipakai pada pengambilalihan worker (setelah pagar epoch); semua enqueue lain memakai KEEP.
 */
@Singleton
class SubtitleScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    val store: SubtitleJobStore,
    private val settings: AiSettingsRepository,
    private val models: ModelManager,
    private val decoder: ChunkedAudioDecoder
) {
    private val mutex = Mutex()

    suspend fun start(videoId: String, mediaKey: String, title: String, uri: String, durationMs: Long, language: String): StartResult = withContext(Dispatchers.IO) {
        mutex.withLock {
            val s = settings.observe().first()
            if (!s.enabled) return@withLock StartResult.AiDisabled
            val spec = ModelCatalog.byId(s.activeModelId) ?: return@withLock StartResult.ModelMissing
            if (models.installedFile(spec) == null) return@withLock StartResult.ModelMissing
            val src = decoder.check(Uri.parse(uri))
            if (src is SourceCheck.Blocked) return@withLock StartResult.Blocked(src.reason)
            src as SourceCheck.Ok
            val total = if (durationMs > 0) durationMs else src.audioDurationMs
            if (total <= 0) return@withLock StartResult.Blocked("CANNOT_OPEN")
            val chunks = SubtitleSegmenter.plan(total, CHUNK_MS)
            val m = SubtitleManifest(
                jobId = UUID.randomUUID().toString(), videoId = videoId, mediaKey = mediaKey, title = title, uri = uri, modelId = spec.id, language = language,
                chunkMs = CHUNK_MS, totalMs = total, sizeBytes = src.sizeBytes, totalChunks = chunks.size, createdMs = System.currentTimeMillis()
            )
            if (!store.create(m)) return@withLock StartResult.SlotBusy
            enqueue(0, ExistingWorkPolicy.KEEP)
            StartResult.Started
        }
    }

    /** Lanjutkan oleh pengguna (dari jeda/blokir/gagal): dianggap dimulai pengguna (penangguhan playback berlaku). */
    suspend fun resume(): Boolean = withContext(Dispatchers.IO) {
        mutex.withLock {
            val cur = store.refresh() ?: return@withLock false
            if (cur.status != SubStatus.PAUSED && cur.status != SubStatus.BLOCKED && cur.status != SubStatus.FAILED) return@withLock false
            val src = decoder.check(Uri.parse(cur.uri))
            if (src is SourceCheck.Blocked) { store.userChange { it.copy(status = SubStatus.BLOCKED, reason = src.reason) }; return@withLock false }
            store.userChange { it.copy(status = SubStatus.QUEUED, reason = "", userInitiated = true, takeovers = 0, takeoverWindowStartMs = 0) }
            WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_NAME) // buang penundaan backoff; lalu antre ulang tanpa REPLACE
            enqueue(0, ExistingWorkPolicy.KEEP)
            true
        }
    }

    /** Batal: epoch naik (worker yang berjalan langsung ditolak), WorkManager dibatalkan. */
    suspend fun cancel() = withContext(Dispatchers.IO) {
        mutex.withLock {
            store.userChange { if (it.status.terminal || it.status == SubStatus.READY) it else it.copy(status = SubStatus.CANCELLED, reason = "") }
            store.runs.abortAll()
            WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_NAME)
        }
    }

    /** Membuang pekerjaan dan semua berkasnya (hasil dibuang atau sudah disimpan). */
    suspend fun discard() = withContext(Dispatchers.IO) {
        mutex.withLock {
            store.runs.abortAll()
            WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_NAME)
            store.clear()
        }
    }

    /** Rekonsiliasi ringan (startup, worker mulai, lembar dibuka). Dua panggilan bersamaan tidak menghasilkan dua pengambilalihan (mutex + pagar epoch). */
    suspend fun reconcile() = withContext(Dispatchers.IO) {
        mutex.withLock {
            var m = store.refresh()
            if (m != null && m.status == SubStatus.BLOCKED && m.reason == "PERMISSION_REVOKED" && decoder.check(Uri.parse(m.uri)) is SourceCheck.Ok) {
                m = store.userChange { it.copy(status = SubStatus.PAUSED, reason = "RETRY", userInitiated = false) } // izin pulih: lanjut otomatis
            }
            when (val action = SubtitleReconciler.decide(m, workState(), store.runs.entry(), System.currentTimeMillis())) {
                ReconcileAction.None -> Unit
                ReconcileAction.CancelWork -> WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_NAME)
                is ReconcileAction.Enqueue -> enqueue(action.delayMs, ExistingWorkPolicy.KEEP)
                ReconcileAction.TakeOver -> when (store.fence()) {
                    is SubtitleJobStore.Fence.Ok -> {
                        store.runs.abortAll()
                        var waited = 0
                        while (store.runs.entry() != null && waited < 3_000) { delay(100); waited += 100 }
                        enqueue(0, ExistingWorkPolicy.REPLACE) // satu-satunya tempat REPLACE: menyingkirkan work lama yang masih "RUNNING"
                    }
                    is SubtitleJobStore.Fence.TooMany -> WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_NAME)
                    SubtitleJobStore.Fence.None -> Unit
                }
            }
        }
    }

    /** Aplikasi terlihat di layar (dipakai memutuskan memulihkan pemutaran setelah blokir dilepas). */
    fun isAppForeground(): Boolean {
        val info = android.app.ActivityManager.RunningAppProcessInfo()
        android.app.ActivityManager.getMyMemoryState(info)
        return info.importance <= android.app.ActivityManager.RunningAppProcessInfo.IMPORTANCE_VISIBLE
    }

    private fun workState(): WorkState {
        val infos = WorkManager.getInstance(context).getWorkInfosForUniqueWork(UNIQUE_NAME).get()
        return when {
            infos.isEmpty() -> WorkState.NONE
            infos.any { it.state == WorkInfo.State.RUNNING } -> WorkState.RUNNING
            infos.any { it.state == WorkInfo.State.ENQUEUED } -> WorkState.ENQUEUED
            infos.any { it.state == WorkInfo.State.BLOCKED } -> WorkState.BLOCKED
            else -> WorkState.FINISHED
        }
    }

    private fun enqueue(delayMs: Long, policy: ExistingWorkPolicy) {
        val b = OneTimeWorkRequestBuilder<SubtitleWorker>().setBackoffCriteria(BackoffPolicy.LINEAR, 3, TimeUnit.MINUTES)
        if (delayMs > 0) b.setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
        WorkManager.getInstance(context).enqueueUniqueWork(UNIQUE_NAME, policy, b.build())
    }

    companion object {
        const val UNIQUE_NAME = "ai_subtitle"
        /** 25 dtk + 5 dtk tumpang tindih = 30 dtk = tepat satu jendela Whisper per panggilan baru (muat model < 0,5 dtk, jadi panggilan pendek hampir tanpa biaya; loop halusinasi tidak merambat antarpotongan). */
        const val CHUNK_MS = 25_000L
    }
}
