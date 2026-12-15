package com.localify.app.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.AudioProcessor.UnhandledAudioFormatException
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.localify.app.domain.playback.SurroundLevel
import com.localify.app.domain.playback.VirtualSurround
import java.nio.ByteBuffer
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Spasial 3D di jalur audio ExoPlayer: menerapkan [VirtualSurround] pada PCM stereo 16-bit atau float sebelum suara dikirim ke driver
 * (terdengar di semua keluaran). Format selain stereo lolos tanpa perubahan. Mati = menyalin langsung tanpa pemrosesan. Satu instance
 * bersama (singleton) antara MusicService (memasang di sink) dan pengaturan (tingkat). Ini efek buatan Localify, bukan Dolby Atmos.
 */
@UnstableApi
@Singleton
class VirtualSurroundProcessor @Inject constructor() : BaseAudioProcessor() {
    @Volatile private var level = SurroundLevel.OFF
    /** Saklar induk "Efek suara": mati = lolos tanpa pemrosesan, tanpa mengubah tingkat pilihan pengguna. */
    @Volatile private var master = true
    private var surround: VirtualSurround? = null
    private var encoding = C.ENCODING_INVALID
    private var channels = 0
    private val frame = FloatArray(2)

    /** Dipanggil dari main thread; diterapkan pada thread pemutaran di buffer berikutnya. */
    fun setMaster(on: Boolean) { master = on }

    fun setLevel(l: SurroundLevel) {
        level = l
        surround?.setLevel(l)
    }

    @Throws(UnhandledAudioFormatException::class)
    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT && inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT) {
            throw UnhandledAudioFormatException(inputAudioFormat)
        }
        encoding = inputAudioFormat.encoding
        channels = inputAudioFormat.channelCount
        surround = if (channels == 2) VirtualSurround(inputAudioFormat.sampleRate).also { it.setLevel(level); it.reset() } else null
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val bytes = inputBuffer.remaining()
        if (bytes == 0) return
        val out = replaceOutputBuffer(bytes)
        val s = surround
        if (s == null || s.isBypass || !master) {
            out.put(inputBuffer)
        } else if (encoding == C.ENCODING_PCM_FLOAT) {
            while (inputBuffer.remaining() >= 8) {
                s.process(inputBuffer.getFloat(), inputBuffer.getFloat(), frame)
                out.putFloat(frame[0]); out.putFloat(frame[1])
            }
        } else {
            while (inputBuffer.remaining() >= 4) {
                s.process(inputBuffer.getShort() / 32768f, inputBuffer.getShort() / 32768f, frame)
                out.putShort((frame[0] * 32767f).toInt().coerceIn(-32768, 32767).toShort())
                out.putShort((frame[1] * 32767f).toInt().coerceIn(-32768, 32767).toShort())
            }
        }
        out.flip()
    }

    override fun onFlush() { surround?.reset() }

    override fun onReset() {
        surround = null
        encoding = C.ENCODING_INVALID
        channels = 0
    }
}
