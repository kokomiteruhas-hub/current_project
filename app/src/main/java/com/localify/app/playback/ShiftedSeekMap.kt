package com.localify.app.playback

import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.SeekPoint

/**
 * EKSPERIMEN: membungkus peta seek (`sidx`) yang berada di garis waktu presentasi setelah edit list, sementara PTS sampel di Media3 1.4.1 tidak digeser
 * (edit list dua entri tidak didukung). [deltaUs] = PTS sampel mentah - waktu presentasi. Pertanyaan ke peta asli dikonversi ke garis waktu presentasi
 * (`t - delta`), dan waktu titik yang dikembalikan digeser kembali (`+ delta`), jadi waktu titik seek = PTS keyframe sebenarnya. Posisi byte, durasi,
 * dan PTS sampel tidak diubah.
 * Permintaan sebelum [deltaUs] (sebelum PTS keyframe pertama) diteruskan tanpa koreksi, sehingga seek ke awal berkas tetap ke waktu 0.
 */
@UnstableApi
class ShiftedSeekMap(
    private val base: SeekMap,
    private val deltaUs: Long,
) : SeekMap {
    override fun isSeekable(): Boolean = base.isSeekable
    override fun getDurationUs(): Long = base.durationUs

    override fun getSeekPoints(timeUs: Long): SeekMap.SeekPoints {
        if (timeUs < deltaUs) return base.getSeekPoints(timeUs.coerceAtLeast(0L))
        val r = base.getSeekPoints(timeUs - deltaUs)
        val first = SeekPoint(r.first.timeUs + deltaUs, r.first.position)
        return if (r.second == r.first) SeekMap.SeekPoints(first) else SeekMap.SeekPoints(first, SeekPoint(r.second.timeUs + deltaUs, r.second.position))
    }
}
