package com.localify.app.data.ai

import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.localify.app.data.local.dao.AiJobDao
import com.localify.app.data.local.dao.SongDao
import com.localify.app.domain.ai.AiJobRetention
import com.localify.app.domain.ai.AiSettingsRepository
import com.localify.app.domain.ai.LyricsJobRepository
import com.localify.app.domain.ai.LyricsPipeline
import com.localify.app.domain.ai.LyricsQueueRunner
import com.localify.app.domain.ai.PipelineError
import com.localify.app.domain.ai.PipelineResult
import com.localify.app.domain.ai.ProtectionSettings
import com.localify.app.domain.ai.RunOutcome
import com.localify.app.domain.ai.SongRef
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/**
 * Pekerja latar untuk antrean lirik AI. Berjalan sebagai layanan latar (dataSync) dengan notifikasi progres.
 * Tombol Batal membatalkan seluruh antrean; penghentian oleh sistem hanya menunda (pekerjaan tetap antre).
 */
class LyricsWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Deps {
        fun pipeline(): LyricsPipeline
        fun jobs(): LyricsJobRepository
        fun songDao(): SongDao
        fun deviceStatus(): DeviceStatusReader
        fun replaceFlags(): ReplaceFlagStore
        fun aiSettings(): AiSettingsRepository
        fun aiJobDao(): AiJobDao
    }

    override suspend fun doWork(): Result {
        val deps = EntryPointAccessors.fromApplication(applicationContext, Deps::class.java)
        LyricsNotifications.ensureChannel(applicationContext)
        try {
            setForeground(foregroundInfo(0))
        } catch (e: IllegalStateException) {
            // Android menolak layanan latar sekarang: pekerjaan tetap QUEUED dan dicoba lagi nanti.
            return Result.retry()
        }
        // Bersihkan catatan pekerjaan lama yang sudah final (FU-35). Kegagalan di sini tidak boleh mengganggu pekerjaan.
        runCatching { deps.aiJobDao().deleteFinishedBefore(AiJobRetention.cutoffMs(System.currentTimeMillis())) }
        val jobs = deps.jobs()
        val runner = LyricsQueueRunner(
            jobs = jobs,
            findSong = { id -> deps.songDao().getById(id)?.let { SongRef(it.uri, it.isMissing) } },
            deviceStatus = { deps.deviceStatus().read() },
            protectionSettings = {
                val s = deps.aiSettings().observe().first()
                ProtectionSettings(chargingOnly = s.chargingOnly, pauseOnThermal = s.pauseOnThermal)
            },
            generate = { id, uri, progress ->
                val flags = deps.replaceFlags()
                val result = deps.pipeline().generate(id, uri, flags.isConfirmed(id), progress)
                // Izin dipakai habis pada hasil akhir; BUSY akan diulang dan masih memerlukannya.
                val retry = result is PipelineResult.Failed && result.error == PipelineError.BUSY
                if (!retry) flags.clear(id)
                result
            }
        )
        val outcome = try {
            runner.run { _, percent -> setForegroundAsync(foregroundInfo(percent)) }
        } catch (e: CancellationException) {
            withContext(NonCancellable + Dispatchers.IO) {
                if (cancelledByUser()) jobs.observeActive().first().forEach { jobs.cancel(it.id) }
            }
            throw e
        }
        return when (outcome) {
            is RunOutcome.Drained -> {
                if (outcome.saved + outcome.failed > 0) {
                    val text = "" + outcome.saved + " lagu berhasil" +
                        (if (outcome.failed > 0) ", " + outcome.failed + " gagal" else "")
                    LyricsNotifications.notifyResult(applicationContext, text)
                }
                Result.success()
            }
            is RunOutcome.Paused -> {
                LyricsNotifications.notifyResult(
                    applicationContext,
                    "Ditunda: " + LyricsNotifications.reasonText(outcome.reason) + ". Akan dicoba lagi otomatis."
                )
                Result.retry()
            }
        }
    }

    private fun cancelledByUser(): Boolean =
        WorkManager.getInstance(applicationContext).getWorkInfoById(id).get()?.state == WorkInfo.State.CANCELLED

    private fun foregroundInfo(percent: Int): ForegroundInfo {
        val cancel = WorkManager.getInstance(applicationContext).createCancelPendingIntent(id)
        val notification = LyricsNotifications.progress(applicationContext, percent, cancel)
        return if (Build.VERSION.SDK_INT >= 29) {
            ForegroundInfo(LyricsNotifications.ONGOING_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(LyricsNotifications.ONGOING_ID, notification)
        }
    }
}
