package com.localify.app.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.AudioProcessor.UnhandledAudioFormatException
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.localify.app.domain.playback.DigitalBass
import com.localify.app.domain.playback.LowShelfFilter
import java.nio.ByteBuffer
import kotlin.math.pow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Bass digital di jalur audio ExoPlayer: menerapkan [LowShelfFilter] pada PCM 16-bit atau float sebelum suara
 * dikirim ke driver, sehingga efeknya terdengar di semua keluaran (speaker, kabel, Bluetooth). Tidak mengubah
 * format. Dorongan diatur lewat [setBass]; 0 dB = lolos tanpa perubahan. Satu instance bersama (singleton) antara
 * MusicService (memasang di sink audio) dan EqualizerManager (mengatur kekuatan dari slider).
 */
@UnstableApi
@Singleton
class DigitalBassProcessor @Inject constructor() : BaseAudioProcessor() {
    @Volatile private var targetGainDb = 0f
    private var smoothedGainDb = 0f
    /** Preamp Equalizer (dB, <= 0), terpisah dari gain bass agar headroom tidak berkurang dua kali. Dihaluskan seperti gain bass. */
    @Volatile private var targetPreampDb = 0f
    private var smoothedPreampDb = 0f
    private var filter: LowShelfFilter? = null
    private var encoding = C.ENCODING_INVALID
    private var channels = 0

    /** Preamp Equalizer; 0 dB = tanpa perubahan. Dipanggil dari main thread. */
    fun setPreampDb(db: Float) { targetPreampDb = db.coerceIn(-MAX_PREAMP_DB, 0f) }

    /** Dipanggil dari main thread; diterapkan pada thread pemutaran di awal buffer berikutnya. */
    fun setBass(enabled: Boolean, strength: Int) {
        targetGainDb = DigitalBass.gainDb(enabled, strength)
    }

    @Throws(UnhandledAudioFormatException::class)
    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT && inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT) {
            throw UnhandledAudioFormatException(inputAudioFormat)
        }
        if (inputAudioFormat.channelCount < 1 || inputAudioFormat.channelCount > MAX_CHANNELS) {
            throw UnhandledAudioFormatException(inputAudioFormat)
        }
        encoding = inputAudioFormat.encoding
        channels = inputAudioFormat.channelCount
        smoothedGainDb = targetGainDb
        smoothedPreampDb = targetPreampDb
        filter = LowShelfFilter(inputAudioFormat.sampleRate, channels).also { it.setGainDb(smoothedGainDb) }
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val f = filter ?: return
        smoothedGainDb = DigitalBass.slew(smoothedGainDb, targetGainDb)
        smoothedPreampDb = DigitalBass.slew(smoothedPreampDb, targetPreampDb)
        f.setGainDb(smoothedGainDb)
        val pre = if (smoothedPreampDb == 0f) 1f else 10f.pow(smoothedPreampDb / 20f)
        val bytes = inputBuffer.remaining()
        if (bytes == 0) return
        val out = replaceOutputBuffer(bytes)
        if (f.gainDb == 0f && pre == 1f) {
            out.put(inputBuffer)      // lolos tanpa pemrosesan (bit-exact)
        } else if (encoding == C.ENCODING_PCM_FLOAT) {
            var ch = 0
            while (inputBuffer.remaining() >= 4) {
                out.putFloat(f.process(inputBuffer.getFloat() * pre, ch))
                if (++ch == channels) ch = 0
            }
        } else {
            var ch = 0
            while (inputBuffer.remaining() >= 2) {
                val s = inputBuffer.getShort() / 32768f * pre
                val y = (f.process(s, ch) * 32767f).toInt().coerceIn(-32768, 32767)
                out.putShort(y.toShort())
                if (++ch == channels) ch = 0
            }
        }
        out.flip()
    }

    override fun onFlush() {
        filter?.reset()
    }

    override fun onReset() {
        filter = null
        encoding = C.ENCODING_INVALID
        channels = 0
    }

    private companion object {
        const val MAX_CHANNELS = 8
        const val MAX_PREAMP_DB = 12f
    }
}
