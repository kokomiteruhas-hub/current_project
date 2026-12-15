package com.localify.app.playback

import android.content.Context
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorInput
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.SeekPoint
import androidx.media3.extractor.mp4.FragmentedMp4Extractor
import com.localify.app.domain.video.MfraIndex

/**
 * MP4 terfragmentasi tanpa kotak 'sidx' tidak bisa di-seek oleh FragmentedMp4Extractor Media3 1.4.1 (peta seek = Unseekable), padahal banyak berkas
 * punya indeks 'mfra' di akhir berkas. Pembungkus ini meneruskan semuanya ke FragmentedMp4Extractor dan HANYA mengganti peta seek Unseekable dengan
 * peta dari mfra (waktu -> offset moof). Bila indeks tidak ada/tidak valid/gagal dibaca, peta asli diteruskan apa adanya (perilaku sama seperti sebelumnya).
 * Pembacaan indeks memakai DataSource terpisah dan hanya membaca moov (awal berkas) serta mfra (akhir berkas); dijalankan di thread pemuat Media3.
 */
@UnstableApi
class MfraSeekingExtractor(
    private val delegate: FragmentedMp4Extractor,
    private val dataSourceFactory: DataSource.Factory,
    private val uri: Uri,
) : Extractor {

    override fun sniff(input: ExtractorInput): Boolean = delegate.sniff(input)

    override fun getSniffFailureDetails() = delegate.sniffFailureDetails

    override fun init(output: ExtractorOutput) {
        delegate.init(object : ExtractorOutput by output {
            override fun seekMap(seekMap: SeekMap) {
                output.seekMap(if (seekMap.isSeekable) shiftedForEditList(seekMap) else mfraSeekMap(seekMap) ?: seekMap)
            }
        })
    }

    override fun read(input: ExtractorInput, seekPosition: PositionHolder): Int = delegate.read(input, seekPosition)

    override fun seek(position: Long, timeUs: Long) = delegate.seek(position, timeUs)

    override fun release() = delegate.release()

    /**
     * EKSPERIMEN: pada berkas dengan edit list dua entri (edit kosong + `media_time`), waktu `sidx` lebih kecil daripada PTS keyframe sebenarnya, sehingga seek
     * dalam buffer memilih keyframe segmen sebelumnya (dekode pra-gulung ratusan frame). Menggeser waktu titik seek sebesar `delta` dari `elst`; pola lain
     * atau struktur tak valid memakai peta asli apa adanya.
     */
    private fun shiftedForEditList(original: SeekMap): SeekMap = runCatching {
        val source = dataSourceFactory.createDataSource()
        val length = try { source.open(DataSpec(uri)) } finally { runCatching { source.close() } }
        if (length <= 0L) return original
        val delta = MfraIndex.editShiftUs(readMoov(length) ?: return original)
        if (delta <= 0L) original else ShiftedSeekMap(original, delta).also { android.util.Log.i(TAG, "peta seek sidx digeser $delta us (edit list dua entri)") }
    }.getOrDefault(original)

    private fun mfraSeekMap(original: SeekMap): SeekMap? = runCatching {
        val source = dataSourceFactory.createDataSource()
        val length = try { source.open(DataSpec(uri)) } finally { runCatching { source.close() } }
        if (length <= 0L) return null
        val mfroBytes = readRange(length - 16, 16) ?: return null
        val mfraSize = MfraIndex.mfraSizeFromTail(mfroBytes) ?: return null
        if (mfraSize > length || mfraSize > MAX_MFRA_BYTES) return null
        val mfra = readRange(length - mfraSize, mfraSize.toInt()) ?: return null
        val moov = readMoov(length) ?: return null
        val tracks = MfraIndex.parseMoov(moov) ?: return null
        val parsed = MfraIndex.parseMfra(mfra, tracks) ?: return null
        // moov tanpa durasi (umum pada fMP4): durasi tepat dari fragmen terakhir, bukan perkiraan rata-rata.
        val lastOffset = parsed.entries.last().moofOffset
        val lastMoof = if (lastOffset in 0 until length - 16) {
            val head = readRange(lastOffset, 8)
            val size = head?.let { ((it[0].toLong() and 0xff) shl 24) or ((it[1].toLong() and 0xff) shl 16) or ((it[2].toLong() and 0xff) shl 8) or (it[3].toLong() and 0xff) }
            if (size != null && size in 16..MAX_MOOF_BYTES && lastOffset + size <= length) readRange(lastOffset, size.toInt()) else null
        } else null
        val index = MfraIndex.refineDuration(parsed, lastMoof)
        android.util.Log.i(TAG, "peta seek dari mfra: ${index.entries.size} titik, durasi ${index.durationUs / 1000} ms")
        MfraSeekMap(index)
    }.onFailure { android.util.Log.w(TAG, "indeks mfra gagal dibaca; perilaku bawaan dipakai", it) }.getOrNull()

    private fun readRange(position: Long, length: Int): ByteArray? {
        val source = dataSourceFactory.createDataSource()
        return try {
            source.open(DataSpec(uri, position, length.toLong()))
            val buf = ByteArray(length)
            var n = 0
            while (n < length) {
                val r = source.read(buf, n, length - n)
                if (r == C.RESULT_END_OF_INPUT) return null
                n += r
            }
            buf
        } finally { runCatching { source.close() } }
    }

    /** Berjalan lewat kotak tingkat atas dari awal berkas sampai menemukan 'moov'. */
    private fun readMoov(fileLength: Long): ByteArray? {
        var pos = 0L
        repeat(MAX_TOP_BOXES) {
            if (pos + 16 > fileLength) return null
            val h = readRange(pos, 16) ?: return null
            var size = (((h[0].toLong() and 0xff) shl 24) or ((h[1].toLong() and 0xff) shl 16) or ((h[2].toLong() and 0xff) shl 8) or (h[3].toLong() and 0xff))
            if (size == 1L) size = h.copyOfRange(8, 16).fold(0L) { a, b -> (a shl 8) or (b.toLong() and 0xff) }
            else if (size == 0L) size = fileLength - pos
            if (size < 8) return null
            val isMoov = h[4] == 'm'.code.toByte() && h[5] == 'o'.code.toByte() && h[6] == 'o'.code.toByte() && h[7] == 'v'.code.toByte()
            if (isMoov) return if (size <= MAX_MOOV_BYTES) readRange(pos, size.toInt()) else null
            pos += size
        }
        return null
    }

    private class MfraSeekMap(private val index: MfraIndex.Index) : SeekMap {
        override fun isSeekable() = true
        override fun getDurationUs() = index.durationUs
        override fun getSeekPoints(timeUs: Long): SeekMap.SeekPoints {
            val e = index.entries
            var lo = 0; var hi = e.size - 1; var found = 0
            while (lo <= hi) { // entri terakhir dengan waktu <= timeUs
                val mid = (lo + hi) ushr 1
                if (e[mid].timeUs <= timeUs) { found = mid; lo = mid + 1 } else hi = mid - 1
            }
            val first = SeekPoint(e[found].timeUs, e[found].moofOffset)
            return if (found + 1 < e.size && e[found].timeUs < timeUs) SeekMap.SeekPoints(first, SeekPoint(e[found + 1].timeUs, e[found + 1].moofOffset)) else SeekMap.SeekPoints(first)
        }
    }

    private companion object {
        const val TAG = "MfraSeekingExtractor"
        const val MAX_MFRA_BYTES = 8L * 1024 * 1024
        const val MAX_MOOV_BYTES = 16L * 1024 * 1024
        const val MAX_MOOF_BYTES = 8L * 1024 * 1024
        const val MAX_TOP_BOXES = 32
    }
}

/** Pabrik ekstraktor bawaan Media3 yang hanya mengganti FragmentedMp4Extractor dengan [MfraSeekingExtractor]; ekstraktor lain tidak berubah. */
@UnstableApi
class MfraExtractorsFactory(context: Context) : ExtractorsFactory {
    private val base = DefaultExtractorsFactory()
    private val dataSources = DefaultDataSource.Factory(context.applicationContext)

    override fun createExtractors(): Array<Extractor> = base.createExtractors()

    override fun createExtractors(uri: Uri, responseHeaders: Map<String, List<String>>): Array<Extractor> =
        base.createExtractors(uri, responseHeaders).map {
            if (it is FragmentedMp4Extractor) MfraSeekingExtractor(it, dataSources, uri) else it
        }.toTypedArray()
}
