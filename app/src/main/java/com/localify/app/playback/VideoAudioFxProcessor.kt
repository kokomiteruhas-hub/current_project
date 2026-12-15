package com.localify.app.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.AudioProcessor.UnhandledAudioFormatException
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.localify.app.domain.audio.AudioDelayPlanner
import com.localify.app.domain.audio.StereoMode
import java.nio.ByteBuffer
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Mode stereo dan penyelarasan audio (sinkronisasi) untuk VIDEO di jalur audio ExoPlayer, dipasang paling awal di sink yang sama dengan bass digital dan
 * surround (satu pemutar). Tidak aktif untuk musik ([active] = false): buffer diteruskan tanpa perubahan. Format tidak diubah. Satu instance bersama
 * antara MusicService (memasang) dan pengaturan (mengubah nilai).
 */
@UnstableApi
@Singleton
class VideoAudioFxProcessor @Inject constructor() : BaseAudioProcessor() {
    private val lock = Any()
    private val planner = AudioDelayPlanner()
    private var active = false
    private var delayMs = 0
    @Volatile private var mode = StereoMode.NORMAL
    private var sampleRate = 48_000
    private var channels = 0
    private var encoding = C.ENCODING_INVALID

    /** Mode stereo global untuk video; dipanggil dari main thread. */
    fun setStereoMode(m: StereoMode) { mode = m }

    /** Item baru: [isVideo] menentukan apakah efek berlaku; penundaan [ms] diterapkan dari awal item. */
    fun onItemChanged(isVideo: Boolean, ms: Int) = synchronized(lock) {
        active = isVideo
        delayMs = if (isVideo) ms else 0
        planner.reset(delayMs, sampleRate)
    }

    /** Pengguna menggeser penundaan selagi memutar video: hanya selisihnya yang diterapkan. */
    fun setDelayMs(ms: Int) = synchronized(lock) {
        if (!active) return@synchronized
        delayMs = ms
        planner.change(ms, sampleRate)
    }

    @Throws(UnhandledAudioFormatException::class)
    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT && inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT) throw UnhandledAudioFormatException(inputAudioFormat)
        if (inputAudioFormat.channelCount < 1 || inputAudioFormat.channelCount > 8) throw UnhandledAudioFormatException(inputAudioFormat)
        encoding = inputAudioFormat.encoding
        channels = inputAudioFormat.channelCount
        synchronized(lock) { sampleRate = inputAudioFormat.sampleRate; planner.reset(delayMs, sampleRate) }
        return inputAudioFormat
    }

    override fun onFlush() { synchronized(lock) { planner.reset(delayMs, sampleRate) } }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val bytesPerSample = if (encoding == C.ENCODING_PCM_FLOAT) 4 else 2
        val frameSize = channels * bytesPerSample
        var skip = 0L
        var silence = 0L
        var useMode = StereoMode.NORMAL
        synchronized(lock) {
            if (active) {
                skip = planner.takeSkip((inputBuffer.remaining() / frameSize).toLong())
                silence = planner.takeSilence()
                useMode = mode
            }
        }
        if (skip > 0) inputBuffer.position(inputBuffer.position() + (skip * frameSize).toInt())
        val remaining = inputBuffer.remaining()
        // Tidak ada yang dikeluarkan (masukan kosong dan tanpa hening): jangan memanggil replaceOutputBuffer. Dengan jumlah 0 ia mengembalikan EMPTY_BUFFER yang bisa sama dengan masukan.
        if (remaining == 0 && silence == 0L) return
        val silenceBytes = (silence * frameSize).coerceAtMost(Int.MAX_VALUE.toLong() - remaining).toInt()
        val out = replaceOutputBuffer(silenceBytes + remaining)
        if (silenceBytes > 0) out.put(ByteArray(silenceBytes)) // hening disisipkan di awal (buffer yang dipakai ulang tidak dijamin nol)
        if (useMode == StereoMode.NORMAL || channels != 2) {
            out.put(inputBuffer)
        } else {
            while (inputBuffer.remaining() >= frameSize) {
                if (bytesPerSample == 2) {
                    val l = inputBuffer.short.toFloat(); val r = inputBuffer.short.toFloat()
                    out.putShort(useMode.left(l, r).toInt().coerceIn(-32768, 32767).toShort()); out.putShort(useMode.right(l, r).toInt().coerceIn(-32768, 32767).toShort())
                } else {
                    val l = inputBuffer.float; val r = inputBuffer.float
                    out.putFloat(useMode.left(l, r)); out.putFloat(useMode.right(l, r))
                }
            }
            out.put(inputBuffer) // sisa (kurang dari satu frame) diteruskan apa adanya
        }
        out.flip()
    }

}
