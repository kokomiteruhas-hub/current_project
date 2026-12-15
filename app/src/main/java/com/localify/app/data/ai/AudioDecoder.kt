package com.localify.app.data.ai

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import com.localify.app.domain.audio.AudioDecodeError
import com.localify.app.domain.audio.AudioDecodeResult
import com.localify.app.domain.audio.FloatPcmBuffer
import com.localify.app.domain.audio.Mono16kConverter
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.inject.Inject

/**
 * Membaca satu file lagu menjadi PCM mono 16 kHz di memori (batas 15 menit; keputusan pengguna untuk 8.4).
 * WAV (audio/raw) dibaca langsung; format lain dibongkar dengan MediaCodec.
 */
class AudioDecoder @Inject constructor(
    @ApplicationContext private val context: Context
) {
    suspend fun decode(uri: Uri): AudioDecodeResult = withContext(Dispatchers.IO) {
        decodeBlocking(uri) { !isActive }
    }

    /** Memblokir sampai selesai: panggil dari thread latar. [isCancelled] diperiksa berkala. */
    fun decodeBlocking(uri: Uri, isCancelled: () -> Boolean = { false }): AudioDecodeResult {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            try {
                extractor.setDataSource(context, uri, null)
            } catch (e: IOException) {
                return failed(AudioDecodeError.CANNOT_OPEN)
            } catch (e: SecurityException) {
                return failed(AudioDecodeError.CANNOT_OPEN)
            } catch (e: IllegalArgumentException) {
                return failed(AudioDecodeError.CANNOT_OPEN)
            }
            val track = (0 until extractor.trackCount).firstOrNull { i ->
                extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: return failed(AudioDecodeError.NO_AUDIO_TRACK)
            val format = extractor.getTrackFormat(track)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return failed(AudioDecodeError.UNSUPPORTED_FORMAT)
            if (!format.containsKey(MediaFormat.KEY_SAMPLE_RATE) || !format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                return failed(AudioDecodeError.UNSUPPORTED_FORMAT)
            }
            val rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            val channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            if (rate <= 0 || channels <= 0) return failed(AudioDecodeError.UNSUPPORTED_FORMAT)
            val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) else -1L
            if (durationUs > MAX_DURATION_US) return failed(AudioDecodeError.TOO_LONG)

            extractor.selectTrack(track)
            val expected = if (durationUs > 0) {
                ((durationUs / 1_000_000.0) * Mono16kConverter.TARGET_RATE).toInt() + Mono16kConverter.TARGET_RATE
            } else {
                1 shl 20
            }
            val buffer = FloatPcmBuffer(FloatPcmBuffer.MAX_SONG_SAMPLES, expected)
            val state = ConverterState(rate, channels)

            val error = if (mime == MediaFormat.MIMETYPE_AUDIO_RAW) {
                readRaw(extractor, format, state, buffer, isCancelled)
            } else {
                val c = MediaCodec.createDecoderByType(mime)
                codec = c
                c.configure(format, null, null, 0)
                c.start()
                readCoded(extractor, c, state, buffer, isCancelled)
            }
            if (error != null) return failed(error)
            buffer.append(state.converter.finish())
            if (buffer.overflowed) return failed(AudioDecodeError.TOO_LONG)
            if (buffer.size == 0) return failed(AudioDecodeError.DECODE_FAILED)
            return AudioDecodeResult.Ok(buffer.toExactArray())
        } catch (e: IllegalStateException) {
            return failed(AudioDecodeError.DECODE_FAILED)
        } catch (e: IOException) {
            return failed(AudioDecodeError.UNSUPPORTED_FORMAT)
        } catch (e: IllegalArgumentException) {
            return failed(AudioDecodeError.UNSUPPORTED_FORMAT)
        } finally {
            try {
                codec?.stop()
            } catch (e: IllegalStateException) {
                // sudah berhenti / belum dimulai: tidak masalah
            }
            codec?.release()
            extractor.release()
        }
    }

    private fun failed(error: AudioDecodeError): AudioDecodeResult = AudioDecodeResult.Failed(error)

    private class ConverterState(var rate: Int, var channels: Int) {
        var converter = Mono16kConverter(rate, channels)

        fun switchTo(newRate: Int, newChannels: Int, sink: FloatPcmBuffer) {
            sink.append(converter.finish())
            rate = newRate
            channels = newChannels
            converter = Mono16kConverter(newRate, newChannels)
        }
    }

    private fun pcmEncodingOrDefault(format: MediaFormat): Int =
        if (format.containsKey(MediaFormat.KEY_PCM_ENCODING)) format.getInteger(MediaFormat.KEY_PCM_ENCODING)
        else AudioFormat.ENCODING_PCM_16BIT

    private fun consume(bytes: ByteBuffer, state: ConverterState, sink: FloatPcmBuffer) {
        val shorts = bytes.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        val n = shorts.remaining()
        if (n == 0) return
        val arr = ShortArray(n)
        shorts.get(arr)
        sink.append(state.converter.process(arr, n))
    }

    private fun readRaw(
        extractor: MediaExtractor,
        format: MediaFormat,
        state: ConverterState,
        sink: FloatPcmBuffer,
        isCancelled: () -> Boolean
    ): AudioDecodeError? {
        if (pcmEncodingOrDefault(format) != AudioFormat.ENCODING_PCM_16BIT) return AudioDecodeError.UNSUPPORTED_FORMAT
        val bytes = ByteBuffer.allocateDirect(RAW_BUFFER_BYTES)
        while (true) {
            if (isCancelled()) return AudioDecodeError.CANCELLED
            val n = extractor.readSampleData(bytes, 0)
            if (n < 0) return null
            bytes.position(0)
            bytes.limit(n)
            consume(bytes, state, sink)
            if (sink.overflowed) return AudioDecodeError.TOO_LONG
            extractor.advance()
        }
    }

    private fun readCoded(
        extractor: MediaExtractor,
        codec: MediaCodec,
        state: ConverterState,
        sink: FloatPcmBuffer,
        isCancelled: () -> Boolean
    ): AudioDecodeError? {
        val info = MediaCodec.BufferInfo()
        var inputDone = false
        var idle = 0
        while (true) {
            if (isCancelled()) return AudioDecodeError.CANCELLED
            if (!inputDone) {
                val inIdx = codec.dequeueInputBuffer(TIMEOUT_US)
                if (inIdx >= 0) {
                    val inBuf = codec.getInputBuffer(inIdx) ?: return AudioDecodeError.DECODE_FAILED
                    val size = extractor.readSampleData(inBuf, 0)
                    if (size < 0) {
                        codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputDone = true
                    } else {
                        codec.queueInputBuffer(inIdx, 0, size, extractor.sampleTime, 0)
                        extractor.advance()
                    }
                    idle = 0
                }
            }
            val outIdx = codec.dequeueOutputBuffer(info, TIMEOUT_US)
            when {
                outIdx >= 0 -> {
                    idle = 0
                    if (info.size > 0) {
                        val out = codec.getOutputBuffer(outIdx)
                        if (out != null) {
                            out.position(info.offset)
                            out.limit(info.offset + info.size)
                            consume(out, state, sink)
                        }
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                    if (sink.overflowed) return AudioDecodeError.TOO_LONG
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) return null
                }
                outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    idle = 0
                    val f = codec.outputFormat
                    if (pcmEncodingOrDefault(f) != AudioFormat.ENCODING_PCM_16BIT) return AudioDecodeError.UNSUPPORTED_FORMAT
                    val r = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    val c = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    if (r != state.rate || c != state.channels) state.switchTo(r, c, sink)
                }
                else -> {
                    idle++
                    if (idle > MAX_IDLE_LOOPS) return AudioDecodeError.DECODE_FAILED
                }
            }
        }
    }

    private companion object {
        const val MAX_DURATION_US = 15L * 60L * 1_000_000L
        const val TIMEOUT_US = 10_000L
        const val MAX_IDLE_LOOPS = 1000
        const val RAW_BUFFER_BYTES = 256 * 1024
    }
}
