package com.localify.app.data.ai

import android.os.SystemClock
import android.util.Log
import com.localify.app.domain.ai.AiModelSpec
import com.localify.app.domain.ai.RawSegment
import com.localify.app.domain.ai.RawToken
import com.localify.app.domain.ai.RecognizeError
import com.localify.app.domain.ai.RecognizeResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Pengenal lirik berbasis Whisper. Memuat model, mentranskripsi PCM mono 16 kHz, lalu membebaskan model.
 * Satu transkripsi pada satu waktu. Pembatalan coroutine menghentikan mesin native.
 */
@Singleton
class WhisperRecognizer @Inject constructor(
    private val modelManager: ModelManager
) {
    private val busy = AtomicBoolean(false)

    suspend fun recognize(
        spec: AiModelSpec,
        pcm: FloatArray,
        language: String,
        onProgress: (Int) -> Unit = {}
    ): RecognizeResult {
        val file = modelManager.installedFile(spec) ?: return failed(RecognizeError.MODEL_MISSING)
        return recognize(file, pcm, language, onProgress)
    }

    suspend fun recognize(
        modelFile: File,
        pcm: FloatArray,
        language: String,
        onProgress: (Int) -> Unit = {}
    ): RecognizeResult {
        if (!WhisperNative.loaded || WhisperNative.nativeEngineAvailable() != 1) return failed(RecognizeError.ENGINE_UNAVAILABLE)
        if (pcm.isEmpty()) return failed(RecognizeError.FAILED)
        if (!busy.compareAndSet(false, true)) return failed(RecognizeError.BUSY)
        try {
            return withContext(Dispatchers.Default) { run(modelFile, pcm, language, onProgress) }
        } finally {
            busy.set(false)
        }
    }

    private suspend fun run(
        modelFile: File,
        pcm: FloatArray,
        language: String,
        onProgress: (Int) -> Unit
    ): RecognizeResult = coroutineScope {
        val header = WhisperNative.nativeCheckHeader(modelFile.absolutePath)
        if (header == WhisperNative.FILE_MISSING) return@coroutineScope failed(RecognizeError.MODEL_MISSING)
        if (header != WhisperNative.OK) return@coroutineScope failed(RecognizeError.MODEL_LOAD_FAILED)
        val handle = WhisperNative.nativeInit(modelFile.absolutePath)
        // Jangan menguji "> 0": handle adalah pointer ber-tag dan bisa negatif.
        if (handle == 0L) return@coroutineScope failed(RecognizeError.MODEL_LOAD_FAILED)
        try {
            val finished = AtomicBoolean(false)
            val watcher = launch {
                try {
                    while (true) {
                        delay(PROGRESS_INTERVAL_MS)
                        onProgress(WhisperNative.nativeProgress(handle))
                    }
                } finally {
                    if (!finished.get()) WhisperNative.nativeCancel(handle)
                }
            }
            WhisperNative.nativeSetTokenTimestamps(handle, WITH_TOKEN_TIMES)
            val threads = (Runtime.getRuntime().availableProcessors() - 1).coerceAtLeast(1)
            val started = SystemClock.elapsedRealtime()
            val rc = try {
                WhisperNative.nativeTranscribe(handle, pcm, language, threads)
            } finally {
                finished.set(true)
                watcher.cancel()
                // Tunggu pengawas selesai sebelum model dibebaskan, agar nativeCancel tidak menyentuh handle yang sudah bebas.
                withContext(NonCancellable) { watcher.join() }
            }
            val elapsed = SystemClock.elapsedRealtime() - started
            when (rc) {
                WhisperNative.OK -> Unit
                WhisperNative.CANCELLED -> return@coroutineScope failed(RecognizeError.CANCELLED)
                WhisperNative.BUSY -> return@coroutineScope failed(RecognizeError.BUSY)
                else -> return@coroutineScope failed(RecognizeError.FAILED)
            }
            val count = WhisperNative.nativeSegCount(handle)
            val segments = (0 until count).map { i ->
                RawSegment(
                    startMs = WhisperNative.nativeSegT0(handle, i) * 10L,
                    endMs = WhisperNative.nativeSegT1(handle, i) * 10L,
                    text = WhisperNative.segText(handle, i),
                    tokens = readTokens(handle, i)
                )
            }
            logTokenSummary(segments)
            RecognizeResult.Ok(segments, elapsed)
        } finally {
            WhisperNative.nativeFree(handle)
        }
    }

    private fun failed(error: RecognizeError): RecognizeResult = RecognizeResult.Failed(error)

    private fun readTokens(handle: Long, seg: Int): List<RawToken> {
        if (!WITH_TOKEN_TIMES) return emptyList()
        val n = WhisperNative.nativeTokCount(handle, seg)
        return (0 until n).map { j ->
            RawToken(
                startMs = WhisperNative.nativeTokT0(handle, seg, j) * 10L,
                endMs = WhisperNative.nativeTokT1(handle, seg, j) * 10L,
                bytes = WhisperNative.nativeTokTextUtf8(handle, seg, j) ?: ByteArray(0)
            )
        }
    }

    /** Ringkasan untuk Logcat (bukan data pengguna dan tidak memuat isi lirik): jumlah token dan kewajaran waktunya. */
    private fun logTokenSummary(segments: List<RawSegment>) {
        if (!WITH_TOKEN_TIMES) return
        var tokens = 0
        var outOfOrder = 0
        var zeroLength = 0
        for (s in segments) {
            var prev = -1L
            for (t in s.tokens) {
                tokens++
                if (t.startMs < prev) outOfOrder++
                if (t.endMs <= t.startMs) zeroLength++
                prev = t.startMs
            }
        }
        Log.i(TAG, "waktu per token: segmen=" + segments.size + " token=" + tokens +
            " tidak-naik=" + outOfOrder + " panjang-nol=" + zeroLength)
    }

    private companion object {
        const val PROGRESS_INTERVAL_MS = 500L
        const val TAG = "LocalifyWhisper"
        /** Waktu per token untuk Karaoke (8.8). Perkiraan whisper.cpp; kewajarannya divalidasi sebelum dipakai. */
        const val WITH_TOKEN_TIMES = true
    }
}
