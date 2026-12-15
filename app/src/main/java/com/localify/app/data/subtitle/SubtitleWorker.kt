package com.localify.app.data.subtitle

import android.content.Context
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.localify.app.data.ai.DeviceStatusReader
import com.localify.app.data.ai.WhisperRecognizer
import com.localify.app.domain.ai.AiSettingsRepository
import com.localify.app.domain.ai.LyricsJobRepository
import com.localify.app.domain.ai.ModelCatalog
import com.localify.app.domain.ai.ProtectionSettings
import com.localify.app.domain.ai.RecognizeError
import com.localify.app.domain.ai.RecognizeResult
import com.localify.app.domain.repository.PlaybackController
import com.localify.app.domain.subtitle.SubtitleReasons
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.util.UUID

/**
 * Pekerja AI Subtitle (layanan latar dataSync). Mengambil sewa manifest, menjalankan [SubtitleGenerator], lalu melepas sewa sesuai hasil.
 * Jeda sementara (sumber daya, mesin sibuk, AI Lirik, menunggu playback) memakai Result.retry() dengan backoff; tidak pernah menandai gagal permanen.
 */
class SubtitleWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Deps {
        fun scheduler(): SubtitleScheduler
        fun decoder(): ChunkedAudioDecoder
        fun recognizer(): WhisperRecognizer
        fun deviceStatus(): DeviceStatusReader
        fun aiSettings(): AiSettingsRepository
        fun lyricsJobs(): LyricsJobRepository
        fun playback(): PlaybackController
    }

    override suspend fun doWork(): Result {
        val deps = EntryPointAccessors.fromApplication(applicationContext, Deps::class.java)
        val store = deps.scheduler().store
        SubtitleNotifications.ensureChannel(applicationContext)
        val owner = UUID.randomUUID().toString()
        var acquired = withContext(Dispatchers.IO) { store.refresh()?.let { store.acquire(owner) } }
        // Proses sebelumnya mati saat pekerjaan RUNNING: WorkManager menjalankan worker baru, tetapi sewa lama masih "segar" (<90 dtk) dan tidak ada worker hidup di proses ini.
        // Tunggu sampai sewa basi lalu ambil alih sendiri (tanpa menunggu pengguna membuka aplikasi/lembar).
        var waited = 0L
        while (acquired == null && store.current.value?.status == SubStatus.RUNNING && store.runs.entry() == null && waited <= SubtitleJobStore.STALE_MS + 10_000L) {
            kotlinx.coroutines.delay(5_000L); waited += 5_000L
            acquired = withContext(Dispatchers.IO) { store.acquire(owner) }
        }
        val start = acquired ?: return Result.success() // tidak ada pekerjaan, atau worker lain yang sehat memegang sewa
        try {
            setForeground(foregroundInfo(start.title, start.percent))
        } catch (e: IllegalStateException) {
            withContext(NonCancellable + Dispatchers.IO) { store.release(owner, start.epoch) { it.copy(status = SubStatus.PAUSED, reason = "RETRY", userInitiated = false) } }
            return Result.retry()
        }
        val generator = SubtitleGenerator(
            store = store,
            check = { m -> withContext(Dispatchers.IO) { deps.decoder().check(Uri.parse(m.uri)) } },
            decode = { m, chunk ->
                withContext(Dispatchers.IO) {
                    val job = currentCoroutineContext()[Job]
                    val t0 = android.os.SystemClock.elapsedRealtime()
                    val r = deps.decoder().decodeRange(Uri.parse(m.uri), chunk.ownStartMs, chunk.audioEndMs) { job?.isActive == false }
                    // Ringkasan ukur untuk Logcat (tanpa isi subtitle): waktu baca audio per potongan.
                    android.util.Log.i("LocalifySub", "chunk=" + chunk.index + " audio=" + (chunk.audioEndMs - chunk.ownStartMs) / 1000 + "s decodeMs=" + (android.os.SystemClock.elapsedRealtime() - t0))
                    r
                }
            },
            recognize = { m, pcm ->
                val spec = ModelCatalog.byId(m.modelId)
                if (spec == null) RecognizeResult.Failed(RecognizeError.MODEL_MISSING) else {
                    val t0 = android.os.SystemClock.elapsedRealtime()
                    val r = deps.recognizer().recognize(spec, pcm, m.language)
                    android.util.Log.i("LocalifySub", "model=" + spec.id + " pcm=" + pcm.size / 16000 + "s recognizeMs=" + (android.os.SystemClock.elapsedRealtime() - t0) +
                        " pssMb=" + android.os.Debug.getPss() / 1024 + " result=" + (if (r is RecognizeResult.Ok) "ok:" + r.segments.size else "fail"))
                    r
                }
            },
            deviceStatus = { deps.deviceStatus().read() },
            protection = { ProtectionSettings(chargingOnly = false, pauseOnThermal = deps.aiSettings().observe().first().pauseOnThermal) },
            lyricsActive = { deps.lyricsJobs().observeActive().first().isNotEmpty() },
            playbackActive = { deps.playback().state.value.isPlaying }
        )
        var outcome: GenOutcome = GenOutcome.LeaseLost
        try {
            outcome = generator.run(owner, start.epoch) { percent -> setForegroundAsync(foregroundInfo(start.title, percent)) }
        } finally {
            // Penghentian oleh sistem/pembatalan: lepas sewa dengan status jeda. Bila pengguna membatalkan, epoch sudah naik dan release tidak berbuat apa-apa.
            withContext(NonCancellable + Dispatchers.IO) {
                when (val o = outcome) {
                    GenOutcome.Done -> store.release(owner, start.epoch) { it }
                    is GenOutcome.Paused -> store.release(owner, start.epoch) { it.copy(status = SubStatus.PAUSED, reason = o.reason, userInitiated = false) }
                    is GenOutcome.Blocked -> store.release(owner, start.epoch) { it.copy(status = SubStatus.BLOCKED, reason = o.reason) }
                    is GenOutcome.Failed -> store.release(owner, start.epoch) { it.copy(status = SubStatus.FAILED, reason = o.reason) }
                    GenOutcome.LeaseLost -> store.release(owner, start.epoch) {
                        // Tombol Batal di notifikasi membatalkan Work: itu keputusan pengguna (batal), bukan gangguan sistem.
                        // Hasil yang sudah READY tidak pernah diubah oleh pembatalan yang datang terlambat.
                        if (it.status == SubStatus.READY) it else if (cancelledByUser()) it.copy(status = SubStatus.CANCELLED, reason = "") else it.copy(status = SubStatus.PAUSED, reason = "INTERRUPTED", userInitiated = false)
                    }
                }
            }
        }
        android.util.Log.i("LocalifySub", "worker selesai: " + outcome)
        return when (val o = outcome) {
            GenOutcome.Done -> { SubtitleNotifications.notifyResult(applicationContext, "Subtitle \"" + start.title + "\" siap. Buka video untuk meninjau dan menyimpan."); Result.success() }
            is GenOutcome.Paused -> Result.retry()
            is GenOutcome.Blocked -> { SubtitleNotifications.notifyResult(applicationContext, "Dihentikan: " + SubtitleReasons.text(o.reason)); Result.success() }
            is GenOutcome.Failed -> { SubtitleNotifications.notifyResult(applicationContext, "Gagal: " + SubtitleReasons.text(o.reason)); Result.success() }
            GenOutcome.LeaseLost -> Result.success()
        }
    }

    private fun cancelledByUser(): Boolean =
        WorkManager.getInstance(applicationContext).getWorkInfoById(id).get()?.state == androidx.work.WorkInfo.State.CANCELLED

    private fun foregroundInfo(title: String, percent: Int): ForegroundInfo {
        val cancel = WorkManager.getInstance(applicationContext).createCancelPendingIntent(id)
        val n = SubtitleNotifications.progress(applicationContext, title, percent, cancel)
        return if (Build.VERSION.SDK_INT >= 29) ForegroundInfo(SubtitleNotifications.ONGOING_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        else ForegroundInfo(SubtitleNotifications.ONGOING_ID, n)
    }
}
