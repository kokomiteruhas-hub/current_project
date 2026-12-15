package com.localify.app.data.ai

import android.net.Uri
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.localify.app.domain.ai.LyricsPostProcessor
import com.localify.app.domain.ai.ModelCatalog
import com.localify.app.domain.ai.RecognizeError
import com.localify.app.domain.ai.RecognizeResult
import com.localify.app.domain.audio.AudioDecodeResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

@RunWith(AndroidJUnit4::class)
class WhisperRecognizerTest {
    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val recognizer by lazy { WhisperRecognizer(ModelManager(ctx)) }

    private fun installedModel(): File? = ModelManager(ctx).installedFile(ModelCatalog.BASE)

    /** 60 detik pertama lagu uji (berkas uji_decoder_asli di folder aplikasi), atau null bila tidak ada. */
    private fun songPcm(): FloatArray? {
        val file = File(ctx.getExternalFilesDir(null), "uji_decoder_asli")
        if (!file.exists()) return null
        val r = AudioDecoder(ctx).decodeBlocking(Uri.fromFile(file))
        if (r !is AudioDecodeResult.Ok) return null
        return r.pcm.copyOf(minOf(r.pcm.size, 60 * 16_000))
    }

    private fun stamp(ms: Long): String {
        val cs = ms / 10
        return String.format("%02d:%02d.%02d", cs / 6000, (cs / 100) % 60, cs % 100)
    }

    @Test fun missingModelFile_isModelMissing() {
        runBlocking {
            val r = recognizer.recognize(File(ctx.cacheDir, "tidak-ada.bin"), FloatArray(16_000), "auto")
            assertEquals(RecognizeResult.Failed(RecognizeError.MODEL_MISSING), r)
        }
    }

    @Test fun notAModelFile_isModelLoadFailed() {
        val f = File(ctx.cacheDir, "bukan-model.bin")
        f.writeText("ini bukan berkas model ggml sama sekali, hanya teks biasa")
        runBlocking {
            val r = recognizer.recognize(f, FloatArray(16_000), "auto")
            assertEquals(RecognizeResult.Failed(RecognizeError.MODEL_LOAD_FAILED), r)
        }
    }

    @Test fun realSong_firstMinute_producesTimedLyrics() {
        val model = installedModel()
        assumeTrue("model belum terpasang", model != null)
        val pcm = songPcm()
        assumeTrue("lagu uji tidak ada", pcm != null)
        val lastProgress = AtomicInteger(-1)
        val result = runBlocking { recognizer.recognize(model!!, pcm!!, "auto") { lastProgress.set(it) } }
        assertTrue("hasil: " + result, result is RecognizeResult.Ok)
        val ok = result as RecognizeResult.Ok
        assertTrue("tidak ada segmen", ok.segments.isNotEmpty())
        val starts = ok.segments.map { it.startMs }
        assertEquals("waktu mulai tidak berurutan", starts.sorted(), starts)
        val doc = LyricsPostProcessor.toDocument(ok.segments)
        assertTrue("tidak ada baris lirik", doc.lines.isNotEmpty())

        val audioSec = pcm!!.size / 16_000.0
        val sb = StringBuilder()
        sb.appendLine("audio=" + audioSec + " detik")
        sb.appendLine("waktu proses=" + ok.elapsedMs + " ms, RTF=" + (ok.elapsedMs / 1000.0 / audioSec))
        sb.appendLine("segmen mentah=" + ok.segments.size + ", baris akhir=" + doc.lines.size + ", progres terakhir=" + lastProgress.get())
        sb.appendLine("--- baris ---")
        doc.lines.forEach { sb.appendLine("[" + stamp(it.timeMs) + "] " + it.text) }
        File(ctx.getExternalFilesDir(null), "whisper_report.txt").writeText(sb.toString(), Charsets.UTF_8)
    }

    @Test fun cancellation_stopsEngineQuickly() {
        val model = installedModel()
        assumeTrue("model belum terpasang", model != null)
        val pcm = songPcm()
        assumeTrue("lagu uji tidak ada", pcm != null)
        var latency = -1L
        var cancelled = false
        runBlocking {
            val job = launch(Dispatchers.Default) { recognizer.recognize(model!!, pcm!!, "auto") }
            delay(3_000)
            val t = SystemClock.elapsedRealtime()
            job.cancelAndJoin()
            latency = SystemClock.elapsedRealtime() - t
            cancelled = job.isCancelled
        }
        File(ctx.getExternalFilesDir(null), "whisper_cancel.txt").writeText("latensi batal=" + latency + " ms, dibatalkan=" + cancelled)
        assertTrue("tidak dibatalkan", cancelled)
        assertTrue("latensi batal terlalu lama: " + latency + " ms", latency < 10_000)
    }
}
