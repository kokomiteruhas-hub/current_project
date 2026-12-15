package com.localify.app.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.AudioProcessor.UnhandledAudioFormatException
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Sadapan untuk Visualizer: meneruskan suara apa adanya, dan HANYA bila [active] menyalin campuran mono sampel terakhir ke cincin kecil
 * yang dibaca UI. Tanpa izin RECORD_AUDIO (bukan android.media.audiofx.Visualizer). Saat tidak aktif tidak ada pekerjaan tambahan
 * selain menyalin buffer. Satu instance bersama (singleton) antara MusicService (sink) dan UI (aktif hanya saat visualizer tampil).
 */
@UnstableApi
@Singleton
class SpectrumTapProcessor @Inject constructor() : BaseAudioProcessor() {
    private val users = java.util.concurrent.atomic.AtomicInteger(0)

    /** true selama sedikitnya satu visualizer (musik atau video) sedang tampil. */
    val active: Boolean get() = users.get() > 0

    fun retain() { users.incrementAndGet() }
    fun release() { users.updateAndGet { if (it > 0) it - 1 else 0 } }
    @Volatile var sampleRate = 44_100
        private set

    private val ring = FloatArray(RING)
    @Volatile private var writePos = 0
    private var encoding = C.ENCODING_INVALID
    private var channels = 1

    /** Menyalin [dest].size sampel mono terbaru (urut waktu) ke [dest]; false bila belum cukup data. */
    fun snapshot(dest: FloatArray): Boolean {
        val n = dest.size
        if (n > RING) return false
        val end = writePos
        for (i in 0 until n) dest[i] = ring[(end - n + i + RING * 2) % RING]
        return true
    }

    @Throws(UnhandledAudioFormatException::class)
    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT && inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT) {
            throw UnhandledAudioFormatException(inputAudioFormat)
        }
        encoding = inputAudioFormat.encoding
        channels = inputAudioFormat.channelCount.coerceAtLeast(1)
        sampleRate = inputAudioFormat.sampleRate
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val bytes = inputBuffer.remaining()
        if (bytes == 0) return
        if (users.get() > 0) copyToRing(inputBuffer)
        val out = replaceOutputBuffer(bytes)
        out.put(inputBuffer)
        out.flip()
    }

    /**
     * Membaca [buf] tanpa menggeser posisinya, lewat indeks absolut. Jangan memakai `duplicate()`: salinan itu selalu BIG_ENDIAN, sedangkan
     * Media3 memberi buffer dengan urutan byte NATIVE (little-endian di perangkat Android), sehingga sampel terbaca tertukar byte (derau).
     */
    private fun copyToRing(buf: ByteBuffer) {
        val bytesPerSample = if (encoding == C.ENCODING_PCM_FLOAT) 4 else 2
        val frameBytes = bytesPerSample * channels
        var i = buf.position()
        val end = buf.limit()
        var pos = writePos
        while (i + frameBytes <= end) {
            var sum = 0f
            for (c in 0 until channels) {
                val o = i + c * bytesPerSample
                sum += if (bytesPerSample == 4) buf.getFloat(o) else buf.getShort(o) / 32768f
            }
            ring[pos] = sum / channels
            pos = (pos + 1) % RING
            i += frameBytes
        }
        writePos = pos
    }

    override fun onFlush() { ring.fill(0f) }

    private companion object { const val RING = 4096 }
}
