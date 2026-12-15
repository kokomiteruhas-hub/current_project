package com.localify.app.data.subtitle

import com.localify.app.domain.ai.DeviceStatus
import com.localify.app.domain.ai.ProtectionDecision
import com.localify.app.domain.ai.ProtectionPolicy
import com.localify.app.domain.ai.ProtectionSettings
import com.localify.app.domain.ai.RecognizeError
import com.localify.app.domain.ai.RecognizeResult
import com.localify.app.domain.audio.AudioDecodeError
import com.localify.app.domain.audio.AudioDecodeResult
import com.localify.app.domain.subtitle.AudioChunk
import com.localify.app.domain.subtitle.PlaybackSuspension
import com.localify.app.domain.subtitle.SubtitleSegmenter
import com.localify.app.domain.video.SubtitleCue
import com.localify.app.domain.video.SubtitleWriters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import java.io.IOException
import java.util.concurrent.atomic.AtomicReference

sealed interface GenOutcome {
    data object Done : GenOutcome
    /** Sementara: pekerjaan menunggu lalu dilanjutkan dari potongan berikutnya. Tidak pernah gagal permanen. */
    data class Paused(val reason: String) : GenOutcome
    /** Butuh tindakan pengguna (izin dicabut, berkas hilang/berubah); tanpa putaran ulang otomatis. */
    data class Blocked(val reason: String) : GenOutcome
    data class Failed(val reason: String) : GenOutcome
    /** Sewa diambil alih / pengguna membatalkan: worker ini berhenti tanpa menulis apa pun lagi. */
    data object LeaseLost : GenOutcome
}

/**
 * Mengerjakan satu pekerjaan AI Subtitle potongan demi potongan. Bagian bergantung-Android disuntikkan sebagai fungsi (dites JVM dengan pengenal tiruan).
 * Setiap potongan: periksa batas (ProtectionPolicy, AI Lirik diutamakan, penangguhan playback), baca audio rentang, kenali (BUSY = tunggu lalu jeda, bukan gagal),
 * susun cue, tulis potongan atomik, lalu majukan manifest (checkpoint).
 */
class SubtitleGenerator(
    private val store: SubtitleJobStore,
    private val check: suspend (SubtitleManifest) -> SourceCheck,
    private val decode: suspend (SubtitleManifest, AudioChunk) -> AudioDecodeResult,
    private val recognize: suspend (SubtitleManifest, FloatArray) -> RecognizeResult,
    private val deviceStatus: suspend () -> DeviceStatus,
    private val protection: suspend () -> ProtectionSettings,
    private val lyricsActive: suspend () -> Boolean,
    private val playbackActive: () -> Boolean,
    private val now: () -> Long = System::currentTimeMillis,
    private val pause: suspend (Long) -> Unit = { delay(it) },
    private val busyBackoffMs: List<Long> = listOf(2_000, 4_000, 8_000, 16_000, 30_000),
    private val tickMs: Long = 3_000L
) {
    suspend fun run(owner: String, epoch: Int, onProgress: (Int) -> Unit = {}): GenOutcome {
        val stop = AtomicReference<GenOutcome?>(null)
        var work: Deferred<GenOutcome>? = null
        return try {
            coroutineScope {
                work = async { process(owner, epoch, onProgress) }
                store.runs.register(owner) { stop.compareAndSet(null, GenOutcome.LeaseLost); work?.cancel() }
                val ticker = launch { tickLoop(owner, epoch, stop) { work?.cancel() } }
                try {
                    work!!.await()
                } catch (e: CancellationException) {
                    stop.get() ?: throw e
                } finally {
                    ticker.cancel()
                }
            }
        } catch (e: LeaseLostException) {
            GenOutcome.LeaseLost
        } finally {
            store.runs.unregister(owner)
        }
    }

    /** Detak jantung manifest + tick memori + pemeriksaan sumber daya tiap [tickMs]; hanya berjalan selagi pekerjaan aktif. */
    private suspend fun tickLoop(owner: String, epoch: Int, stop: AtomicReference<GenOutcome?>, cancelWork: () -> Unit) {
        var failedWrites = 0
        while (true) {
            delay(tickMs)
            store.runs.tick(owner)
            try {
                store.heartbeat(owner, epoch); failedWrites = 0
            } catch (e: LeaseLostException) {
                stop.compareAndSet(null, GenOutcome.LeaseLost); cancelWork(); return
            } catch (e: IOException) {
                if (++failedWrites >= 2) { stop.compareAndSet(null, GenOutcome.Failed("IO_ERROR")); cancelWork(); return }
            }
            when (val d = ProtectionPolicy.evaluate(deviceStatus(), protection())) {
                ProtectionDecision.Go -> Unit
                is ProtectionDecision.Wait -> { stop.compareAndSet(null, GenOutcome.Paused(d.reason.name)); cancelWork(); return }
                is ProtectionDecision.Refuse -> { stop.compareAndSet(null, GenOutcome.Failed(d.reason.name)); cancelWork(); return }
            }
        }
    }

    private suspend fun CoroutineScope.process(owner: String, epoch: Int, onProgress: (Int) -> Unit): GenOutcome {
        var m = store.refresh() ?: return GenOutcome.LeaseLost
        val src = check(m)
        if (src is SourceCheck.Blocked) return GenOutcome.Blocked(src.reason)
        if (src is SourceCheck.Ok && m.sizeBytes > 0 && src.sizeBytes > 0 && src.sizeBytes != m.sizeBytes) return GenOutcome.Blocked("FILE_CHANGED")
        val chunks = SubtitleSegmenter.plan(m.totalMs, m.chunkMs)
        var accepted: List<SubtitleCue> = store.readChunks(m.nextChunk).flatten()
        for (i in m.nextChunk until chunks.size) {
            ensureActive()
            val chunk = chunks[i]
            boundary(m)?.let { return it }
            val pcm = when (val d = decode(m, chunk)) {
                is AudioDecodeResult.Ok -> d.pcm
                is AudioDecodeResult.Failed -> return when (d.error) {
                    AudioDecodeError.CANCELLED -> throw CancellationException("dibatalkan")
                    AudioDecodeError.CANNOT_OPEN -> (check(m) as? SourceCheck.Blocked)?.let { GenOutcome.Blocked(it.reason) } ?: GenOutcome.Failed("AUDIO_UNREADABLE")
                    AudioDecodeError.NO_AUDIO_TRACK -> GenOutcome.Failed("NO_AUDIO")
                    else -> GenOutcome.Failed("AUDIO_UNREADABLE")
                }
            }
            val segments = when (val r = recognizeWithRetry(m, pcm)) {
                is RecognizeResult.Ok -> refine(m, pcm, r.segments)
                is RecognizeResult.Failed -> return when (r.error) {
                    RecognizeError.BUSY -> GenOutcome.Paused("ENGINE_BUSY")
                    RecognizeError.ENGINE_UNAVAILABLE -> GenOutcome.Failed("ENGINE_UNAVAILABLE")
                    RecognizeError.MODEL_MISSING -> GenOutcome.Failed("MODEL_MISSING")
                    RecognizeError.CANCELLED -> throw CancellationException("dibatalkan")
                    else -> GenOutcome.Failed("RECOGNITION_FAILED")
                }
            }
            val merged = SubtitleSegmenter.merge(accepted, SubtitleSegmenter.toCues(SubtitleSegmenter.shift(segments, chunk.ownStartMs)), chunk.ownStartMs, chunk.ownEndMs)
            store.writeChunk(owner, epoch, i, merged.drop(accepted.size))
            accepted = merged
            m = store.commit(owner, epoch) { it.copy(nextChunk = i + 1, heartbeatMs = now()) }
            onProgress(m.percent)
        }
        if (accepted.isEmpty()) return GenOutcome.Failed("NO_SPEECH")
        store.writeResult(owner, epoch, SubtitleWriters.ass(accepted))
        store.commit(owner, epoch) { it.copy(status = SubStatus.READY, reason = "", nextChunk = chunks.size) }
        return GenOutcome.Done
    }

    /** Bila keluaran macet dalam loop halusinasi, ulangi potongan itu per irisan 15 dtk (panggilan baru tiap irisan); gagal/BUSY -> pakai hasil semula. */
    private suspend fun refine(m: SubtitleManifest, pcm: FloatArray, segments: List<com.localify.app.domain.ai.RawSegment>): List<com.localify.app.domain.ai.RawSegment> {
        if (!SubtitleSegmenter.isDegenerate(segments) || pcm.size <= SLICE_SAMPLES) return segments
        val out = ArrayList<com.localify.app.domain.ai.RawSegment>()
        var from = 0
        while (from < pcm.size) {
            val to = minOf(pcm.size, from + SLICE_SAMPLES)
            if (to - from < MIN_SLICE_SAMPLES) break
            val r = recognizeWithRetry(m, pcm.copyOfRange(from, to)) as? RecognizeResult.Ok ?: return segments
            out += SubtitleSegmenter.shift(r.segments, from * 1000L / 16_000)
            from = to
        }
        return if (out.isEmpty()) segments else out
    }

    private companion object {
        const val SLICE_SAMPLES = 15 * 16_000
        const val MIN_SLICE_SAMPLES = 16_000
    }

    /** Batas antar-potongan: sumber daya, AI Lirik diutamakan, penangguhan playback bagi pekerjaan otomatis. null = lanjut. */
    private suspend fun boundary(m: SubtitleManifest): GenOutcome? {
        val status = deviceStatus()
        when (val d = ProtectionPolicy.evaluate(status, protection())) {
            ProtectionDecision.Go -> Unit
            is ProtectionDecision.Wait -> return GenOutcome.Paused(d.reason.name)
            is ProtectionDecision.Refuse -> return GenOutcome.Failed(d.reason.name)
        }
        if (lyricsActive()) return GenOutcome.Paused("LYRICS_PRIORITY")
        if (PlaybackSuspension.mustWaitForPlayback(m.userInitiated, status.isCharging, playbackActive())) return GenOutcome.Paused("WAIT_PLAYBACK")
        return null
    }

    /** BUSY itu sementara: tunggu bertahap (2,4,8,16,30 dtk, sekitar 1 menit) lalu kembalikan BUSY (jeda), bukan gagal. Galat muat/pengenalan diulang dua kali. */
    private suspend fun recognizeWithRetry(m: SubtitleManifest, pcm: FloatArray): RecognizeResult {
        var busy = 0
        var failures = 0
        while (true) {
            val r = recognize(m, pcm)
            if (r is RecognizeResult.Failed) {
                when (r.error) {
                    RecognizeError.BUSY -> { if (busy >= busyBackoffMs.size) return r; pause(busyBackoffMs[busy++]); continue }
                    RecognizeError.MODEL_LOAD_FAILED, RecognizeError.FAILED -> { if (++failures <= 2) continue }
                    else -> Unit
                }
            }
            return r
        }
    }
}
