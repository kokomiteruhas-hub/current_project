package com.localify.app.data.ai

import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.localify.app.domain.audio.AudioDecodeError
import com.localify.app.domain.audio.AudioDecodeResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

@RunWith(AndroidJUnit4::class)
class AudioDecoderTest {
    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext
    private fun decoder() = AudioDecoder(ctx)

    private fun writeWav(name: String, rate: Int, channels: Int, samples: ShortArray): Uri {
        val dataLen = samples.size * 2
        val bb = ByteBuffer.allocate(44 + dataLen).order(ByteOrder.LITTLE_ENDIAN)
        bb.put("RIFF".toByteArray()).putInt(36 + dataLen).put("WAVE".toByteArray())
        bb.put("fmt ".toByteArray()).putInt(16)
        bb.putShort(1.toShort()).putShort(channels.toShort())
        bb.putInt(rate).putInt(rate * channels * 2)
        bb.putShort((channels * 2).toShort()).putShort(16.toShort())
        bb.put("data".toByteArray()).putInt(dataLen)
        for (s in samples) bb.putShort(s)
        val f = File(ctx.cacheDir, name)
        f.writeBytes(bb.array())
        return Uri.fromFile(f)
    }

    private fun sine(rate: Int, freq: Double, seconds: Double, amp: Double, channels: Int): ShortArray {
        val frames = (rate * seconds).toInt()
        val data = ShortArray(frames * channels)
        for (n in 0 until frames) {
            val v = (amp * 32767.0 * sin(2.0 * PI * freq * n / rate)).toInt().toShort()
            for (c in 0 until channels) data[n * channels + c] = v
        }
        return data
    }

    private fun rms(a: FloatArray): Double = sqrt(a.map { (it * it).toDouble() }.average())

    private fun ok(r: AudioDecodeResult): FloatArray {
        assertTrue("hasil: " + r, r is AudioDecodeResult.Ok)
        return (r as AudioDecodeResult.Ok).pcm
    }

    @Test fun wavMono16k_decodesToSameLengthAndLevel() {
        val uri = writeWav("uji-mono16k.wav", 16_000, 1, sine(16_000, 440.0, 1.0, 0.5, 1))
        val pcm = ok(decoder().decodeBlocking(uri))
        assertTrue("panjang=" + pcm.size, abs(pcm.size - 16_000) <= 1)
        assertTrue("rms=" + rms(pcm), rms(pcm) in 0.34..0.37)
    }

    @Test fun wavStereo44k_isDownmixedAndResampled() {
        val uri = writeWav("uji-stereo44k.wav", 44_100, 2, sine(44_100, 440.0, 2.0, 0.5, 2))
        val pcm = ok(decoder().decodeBlocking(uri))
        assertTrue("panjang=" + pcm.size, abs(pcm.size - 32_000) <= 1)
        assertTrue("rms=" + rms(pcm), rms(pcm) in 0.33..0.37)
    }

    @Test fun nonAudioFile_isRejectedWithoutCrash() {
        val f = File(ctx.cacheDir, "uji-teks.wav")
        f.writeText("ini bukan audio, hanya teks biasa\n".repeat(50))
        val r = decoder().decodeBlocking(Uri.fromFile(f))
        assertTrue("hasil: " + r, r is AudioDecodeResult.Failed)
        val e = (r as AudioDecodeResult.Failed).error
        assertTrue("error=" + e, e in setOf(
            AudioDecodeError.CANNOT_OPEN, AudioDecodeError.NO_AUDIO_TRACK, AudioDecodeError.UNSUPPORTED_FORMAT
        ))
    }

    @Test fun missingFile_isCannotOpen() {
        val r = decoder().decodeBlocking(Uri.fromFile(File(ctx.cacheDir, "tidak-ada.wav")))
        assertEquals(AudioDecodeResult.Failed(AudioDecodeError.CANNOT_OPEN), r)
    }

    @Test fun songLongerThan15Minutes_isRejectedByDuration() {
        val uri = writeWav("uji-16menit.wav", 8_000, 1, ShortArray(8_000 * 16 * 60))
        assertEquals(AudioDecodeResult.Failed(AudioDecodeError.TOO_LONG), decoder().decodeBlocking(uri))
    }

    @Test fun cancellation_stopsDecoding() {
        val uri = writeWav("uji-batal.wav", 16_000, 1, sine(16_000, 440.0, 1.0, 0.5, 1))
        val r = decoder().decodeBlocking(uri) { true }
        assertEquals(AudioDecodeResult.Failed(AudioDecodeError.CANCELLED), r)
    }

    /** Opsional: taruh satu lagu asli (mp3/m4a/flac) di folder aplikasi; bila tidak ada, tes dilewati. */
    @Test fun realSong_ifProvided_matchesMetadataDuration() {
        val file = File(ctx.getExternalFilesDir(null), "uji_decoder_asli")
        assumeTrue("tidak ada berkas uji lagu asli", file.exists())
        val result = decoder().decodeBlocking(Uri.fromFile(file))
        val pcm = ok(result)
        val retriever = MediaMetadataRetriever()
        val metaMs = try {
            retriever.setDataSource(file.path)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLong() ?: -1L
        } finally {
            retriever.release()
        }
        val decodedMs = (result as AudioDecodeResult.Ok).durationMs
        assertTrue("durasi metadata tidak terbaca", metaMs > 0)
        val tolerance = maxOf(2_000L, metaMs * 3 / 100)
        assertTrue("decoded=" + decodedMs + " ms, metadata=" + metaMs + " ms", abs(decodedMs - metaMs) <= tolerance)
        assertTrue("senyap: rms=" + rms(pcm), rms(pcm) > 0.001)
        assertTrue("ada nilai di luar [-1,1] atau NaN", pcm.all { it.isFinite() && it >= -1.0f && it <= 1.0f })
    }
}
