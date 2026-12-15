package com.localify.app.playback

import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.SeekPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class ShiftedSeekMapTest {
    /** Meniru ChunkIndex: pertama = titik terbesar <= t; kedua = titik berikutnya bila pertama sebelum t, selain itu sama dengan pertama. */
    private class FakeMap(val times: List<Long>) : SeekMap {
        override fun isSeekable() = true
        override fun getDurationUs() = 176_000_000L
        override fun getSeekPoints(timeUs: Long): SeekMap.SeekPoints {
            val i = times.indexOfLast { it <= timeUs }.coerceAtLeast(0)
            val first = SeekPoint(times[i], 1000L + i)
            return if (times[i] >= timeUs || i + 1 >= times.size) SeekMap.SeekPoints(first) else SeekMap.SeekPoints(first, SeekPoint(times[i + 1], 1000L + i + 1))
        }
    }
    private val sidx = FakeMap(listOf(40_046_000L, 45_046_000L, 50_046_000L))
    private val delta = 87_000L

    @Test fun pointTimesBecomeKeyframePts_andBytePositionsStayUntouched() {
        val r = ShiftedSeekMap(sidx, delta).getSeekPoints(45_133_000L)
        assertEquals(45_133_000L, r.first.timeUs)
        assertEquals(1001L, r.first.position)
    }

    @Test fun queryBeforeKeyframePts_selectsPreviousSegmentCorrectly() {
        val r = ShiftedSeekMap(sidx, delta).getSeekPoints(45_100_000L) // 33 ms sebelum keyframe segmen ini
        assertEquals(40_133_000L, r.first.timeUs)
        assertEquals(45_133_000L, r.second.timeUs)
    }

    @Test fun adjustedSeekToSegmentStart_isAtOrAfterKeyframe_soSampleQueueFindsIt() {
        // CLOSEST_SYNC memilih salah satu titik; keduanya kini bernilai PTS keyframe, jadi "keyframe terakhir dengan PTS <= posisi" adalah keyframe segmen itu.
        val r = ShiftedSeekMap(sidx, delta).getSeekPoints(46_225_000L)
        val chosen = r.first.timeUs
        assertEquals(45_133_000L, chosen)
        val keyframePts = listOf(40_133_000L, 45_133_000L, 50_133_000L)
        assertEquals(45_133_000L, keyframePts.last { it <= chosen })
    }

    @Test fun queryBeforeDelta_isPassThrough_soSeekToStartStaysAtZero() {
        val base = FakeMap(listOf(0L, 5_000_000L))
        val m = ShiftedSeekMap(base, delta)
        assertEquals(base.getSeekPoints(0L).first, m.getSeekPoints(0L).first)
        assertEquals(base.getSeekPoints(50_000L).first, m.getSeekPoints(50_000L).first)
        assertEquals(base.getSeekPoints(0L).first, m.getSeekPoints(-5L).first)
    }

    @Test fun queryExactlyAtDelta_usesShiftedPath() {
        val r = ShiftedSeekMap(FakeMap(listOf(0L, 5_000_000L)), delta).getSeekPoints(delta)
        assertEquals(delta, r.first.timeUs)
    }

    @Test fun singlePointStaysSingle() {
        val r = ShiftedSeekMap(sidx, delta).getSeekPoints(60_000_000L) // setelah titik terakhir
        assertEquals(r.first, r.second)
    }

    @Test fun durationAndSeekableDelegate() {
        val m = ShiftedSeekMap(sidx, delta)
        assertEquals(176_000_000L, m.durationUs); assertEquals(true, m.isSeekable)
        assertSame(sidx.isSeekable, m.isSeekable)
    }
}
