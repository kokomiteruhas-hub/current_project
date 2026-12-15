package com.localify.app.data.subtitle

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import com.localify.app.domain.audio.AudioDecodeError
import com.localify.app.domain.audio.AudioDecodeResult
import com.localify.app.domain.audio.FloatPcmBuffer
import com.localify.app.domain.audio.Mono16kConverter
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.FileNotFoundException
import java.io.IOException
import java.nio.ByteOrder
import javax.inject.Inject

/** Hasil pra-pemeriksaan sumber video sebelum/di sela pekerjaan. */
sealed interface SourceCheck {
    data class Ok(val sizeBytes: Long, val audioDurationMs: Long) : SourceCheck
    /** Tidak bisa dikerjakan lagi tanpa tindakan pengguna: PERMISSION_REVOKED, FILE_MISSING, NO_AUDIO, atau CANNOT_OPEN. */
    data class Blocked(val reason: String) : SourceCheck
}

/**
 * Membaca audio video per rentang waktu menjadi PCM mono 16 kHz (seek ke titik sinkron sebelum awal, lalu buang bagian sebelum awal). Hanya satu rentang di memori
 * sekaligus. Mengganti AudioDecoder Lyrics (yang membaca seluruh berkas dengan batas 15 menit tanpa seek) hanya untuk video; AudioDecoder tidak diubah.
 */
class ChunkedAudioDecoder @Inject constructor(@ApplicationContext private val context: Context) {

    fun check(uri: Uri): SourceCheck {
        val size = try {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: return SourceCheck.Blocked("FILE_MISSING")
        } catch (e: FileNotFoundException) {
            return SourceCheck.Blocked("FILE_MISSING")
        } catch (e: SecurityException) {
            return SourceCheck.Blocked("PERMISSION_REVOKED")
        } catch (e: IOException) {
            return SourceCheck.Blocked("CANNOT_OPEN")
        }
        val ex = MediaExtractor()
        try {
            ex.setDataSource(context, uri, null)
            val i = (0 until ex.trackCount).firstOrNull { ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true }
                ?: return SourceCheck.Blocked("NO_AUDIO")
            val f = ex.getTrackFormat(i)
            val dur = if (f.containsKey(MediaFormat.KEY_DURATION)) f.getLong(MediaFormat.KEY_DURATION) / 1000 else 0L
            return SourceCheck.Ok(size, dur)
        } catch (e: SecurityException) {
            return SourceCheck.Blocked("PERMISSION_REVOKED")
        } catch (e: IOException) {
            return SourceCheck.Blocked("CANNOT_OPEN")
        } catch (e: IllegalArgumentException) {
            return SourceCheck.Blocked("CANNOT_OPEN")
        } finally {
            ex.release()
        }
    }

    /** Memblokir: panggil dari thread latar. PCM mulai tepat di [startMs] dan berakhir di [endMs] (atau akhir audio). */
    fun decodeRange(uri: Uri, startMs: Long, endMs: Long, isCancelled: () -> Boolean): AudioDecodeResult {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            try {
                extractor.setDataSource(context, uri, null)
            } catch (e: IOException) { return fail(AudioDecodeError.CANNOT_OPEN) } catch (e: SecurityException) { return fail(AudioDecodeError.CANNOT_OPEN) } catch (e: IllegalArgumentException) { return fail(AudioDecodeError.CANNOT_OPEN) }
            val track = (0 until extractor.trackCount).firstOrNull { extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true }
                ?: return fail(AudioDecodeError.NO_AUDIO_TRACK)
            val format = extractor.getTrackFormat(track)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return fail(AudioDecodeError.UNSUPPORTED_FORMAT)
            if (mime == MediaFormat.MIMETYPE_AUDIO_RAW) return fail(AudioDecodeError.UNSUPPORTED_FORMAT)
            if (!format.containsKey(MediaFormat.KEY_SAMPLE_RATE) || !format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) return fail(AudioDecodeError.UNSUPPORTED_FORMAT)
            var rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            extractor.selectTrack(track)
            extractor.seekTo(startMs * 1000, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            val c = MediaCodec.createDecoderByType(mime)
            codec = c
            c.configure(format, null, null, 0)
            c.start()

            val wantSamples = ((endMs - startMs) * Mono16kConverter.TARGET_RATE / 1000).toInt() + 1
            val buffer = FloatPcmBuffer(wantSamples + 8 * Mono16kConverter.TARGET_RATE, wantSamples)
            var converter = Mono16kConverter(rate, channels)
            var firstPtsUs = -1L
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var idle = 0
            val endUs = endMs * 1000
            while (true) {
                if (isCancelled()) return fail(AudioDecodeError.CANCELLED)
                if (!inputDone) {
                    val inIdx = c.dequeueInputBuffer(TIMEOUT_US)
                    if (inIdx >= 0) {
                        val inBuf = c.getInputBuffer(inIdx) ?: return fail(AudioDecodeError.DECODE_FAILED)
                        val size = extractor.readSampleData(inBuf, 0)
                        val t = extractor.sampleTime
                        if (size < 0 || t > endUs + MARGIN_US) {
                            c.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM); inputDone = true
                        } else { c.queueInputBuffer(inIdx, 0, size, t, 0); extractor.advance() }
                        idle = 0
                    }
                }
                val out = c.dequeueOutputBuffer(info, TIMEOUT_US)
                when {
                    out >= 0 -> {
                        idle = 0
                        if (info.size > 0) {
                            if (firstPtsUs < 0) firstPtsUs = info.presentationTimeUs
                            val ob = c.getOutputBuffer(out)
                            if (ob != null) {
                                ob.position(info.offset); ob.limit(info.offset + info.size)
                                val shorts = ob.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                                val arr = ShortArray(shorts.remaining()); shorts.get(arr)
                                buffer.append(converter.process(arr, arr.size))
                            }
                        }
                        c.releaseOutputBuffer(out, false)
                        if (buffer.size >= wantSamples + skipSamples(startMs, firstPtsUs)) return finish(buffer, converter, startMs, firstPtsUs, wantSamples)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) return finish(buffer, converter, startMs, firstPtsUs, wantSamples)
                    }
                    out == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        idle = 0
                        val f = c.outputFormat
                        val r = f.getInteger(MediaFormat.KEY_SAMPLE_RATE); val ch = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        if (r != rate || ch != channels) { buffer.append(converter.finish()); rate = r; channels = ch; converter = Mono16kConverter(r, ch) }
                    }
                    else -> { idle++; if (idle > MAX_IDLE_LOOPS) return fail(AudioDecodeError.DECODE_FAILED) }
                }
            }
        } catch (e: IllegalStateException) {
            return fail(AudioDecodeError.DECODE_FAILED)
        } catch (e: IOException) {
            return fail(AudioDecodeError.UNSUPPORTED_FORMAT)
        } finally {
            try { codec?.stop() } catch (e: IllegalStateException) { }
            codec?.release()
            extractor.release()
        }
    }

    /** Sampel (16 kHz) di awal buffer yang harus dibuang karena titik sinkron sebelum [startMs]. */
    private fun skipSamples(startMs: Long, firstPtsUs: Long): Int =
        if (firstPtsUs < 0) 0 else (((startMs * 1000 - firstPtsUs).coerceAtLeast(0L)) * Mono16kConverter.TARGET_RATE / 1_000_000L).toInt()

    private fun finish(buffer: FloatPcmBuffer, converter: Mono16kConverter, startMs: Long, firstPtsUs: Long, wantSamples: Int): AudioDecodeResult {
        buffer.append(converter.finish())
        val all = buffer.toExactArray()
        val skip = skipSamples(startMs, firstPtsUs).coerceAtMost(all.size)
        val n = (all.size - skip).coerceAtMost(wantSamples)
        if (n <= 0) return fail(AudioDecodeError.DECODE_FAILED)
        return AudioDecodeResult.Ok(all.copyOfRange(skip, skip + n))
    }

    private fun fail(e: AudioDecodeError): AudioDecodeResult = AudioDecodeResult.Failed(e)

    private companion object {
        const val TIMEOUT_US = 10_000L
        const val MAX_IDLE_LOOPS = 1000
        const val MARGIN_US = 1_000_000L
    }
}
