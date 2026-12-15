package com.localify.app.domain.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

class MfraIndexTest {
    private fun i32(v: Long) = byteArrayOf((v shr 24).toByte(), (v shr 16).toByte(), (v shr 8).toByte(), v.toByte())
    private fun i64(v: Long) = i32(v shr 32) + i32(v and 0xffffffffL)
    private fun box(type: String, vararg parts: ByteArray): ByteArray {
        val body = ByteArrayOutputStream().also { o -> parts.forEach { o.write(it) } }.toByteArray()
        return i32(8L + body.size) + type.toByteArray(Charsets.US_ASCII) + body
    }

    private fun trak(id: Int, scale: Long, dur: Long, handler: String, v1: Boolean = false): ByteArray {
        val tkhd = if (v1) box("tkhd", byteArrayOf(1, 0, 0, 3), i64(0), i64(0), i32(id.toLong()), i32(0), i64(0))
        else box("tkhd", byteArrayOf(0, 0, 0, 3), i32(0), i32(0), i32(id.toLong()), i32(0), i32(0))
        val mdhd = if (v1) box("mdhd", byteArrayOf(1, 0, 0, 0), i64(0), i64(0), i32(scale), i64(dur), i32(0))
        else box("mdhd", byteArrayOf(0, 0, 0, 0), i32(0), i32(0), i32(scale), i32(dur), i32(0))
        val hdlr = box("hdlr", byteArrayOf(0, 0, 0, 0), i32(0), handler.toByteArray(Charsets.US_ASCII), ByteArray(12))
        return box("trak", tkhd, box("mdia", mdhd, hdlr))
    }

    private fun tfra(id: Int, version: Int, entries: List<Pair<Long, Long>>): ByteArray {
        val body = ByteArrayOutputStream()
        body.write(byteArrayOf(version.toByte(), 0, 0, 0)); body.write(i32(id.toLong())); body.write(i32(0)); body.write(i32(entries.size.toLong()))
        for ((t, off) in entries) {
            if (version == 1) { body.write(i64(t)); body.write(i64(off)) } else { body.write(i32(t)); body.write(i32(off)) }
            body.write(byteArrayOf(1, 1, 1)) // traf, trun, sample number
        }
        return box("tfra", body.toByteArray())
    }

    private fun mfra(vararg tfras: ByteArray): ByteArray {
        val inner = tfras.fold(ByteArray(0)) { a, b -> a + b }
        val total = 8L + inner.size + 16
        return i32(total) + "mfra".toByteArray() + inner + i32(16) + "mfro".toByteArray() + i32(0) + i32(total)
    }

    @Test fun mfroTail_givesMfraSize() {
        val m = mfra(tfra(1, 0, listOf(0L to 100L)))
        assertEquals(m.size.toLong(), MfraIndex.mfraSizeFromTail(m.takeLast(16).toByteArray()))
    }

    @Test fun badTail_isNull() {
        assertNull(MfraIndex.mfraSizeFromTail(ByteArray(16)))
        assertNull(MfraIndex.mfraSizeFromTail(ByteArray(4)))
    }

    @Test fun moov_listsTracksWithScaleAndKind() {
        val moov = box("moov", box("mvhd", ByteArray(100)), trak(1, 90000, 0, "vide"), trak(2, 44100, 500, "soun", v1 = true))
        val t = MfraIndex.parseMoov(moov)!!
        assertEquals(2, t.size)
        assertEquals(1, t[0].trackId); assertEquals(true, t[0].isVideo); assertEquals(90000L, t[0].timescale)
        assertEquals(2, t[1].trackId); assertEquals(false, t[1].isVideo); assertEquals(44100L, t[1].timescale); assertEquals(500L, t[1].durationTicks)
    }

    @Test fun mfra_buildsVideoIndex_andEstimatesDurationWhenMoovHasNone() {
        val tracks = MfraIndex.parseMoov(box("moov", trak(1, 90000, 0, "vide"), trak(2, 44100, 0, "soun")))!!
        val m = mfra(tfra(2, 0, listOf(0L to 7L)), tfra(1, 0, listOf(0L to 1000L, 180000L to 5000L, 360000L to 9000L)))
        val idx = MfraIndex.parseMfra(m, tracks)!!
        assertEquals(3, idx.entries.size)
        assertEquals(2_000_000L, idx.entries[1].timeUs); assertEquals(5000L, idx.entries[1].moofOffset)
        assertEquals(6_000_000L, idx.durationUs) // 4 s terakhir + selang rata-rata 2 s
    }

    @Test fun version1Entries_andMoovDuration() {
        val tracks = MfraIndex.parseMoov(box("moov", trak(1, 1000, 10_000, "vide", v1 = true)))!!
        val idx = MfraIndex.parseMfra(mfra(tfra(1, 1, listOf(0L to 40L, 5000L to 99_000_000_000L))), tracks)!!
        assertEquals(99_000_000_000L, idx.entries[1].moofOffset)
        assertEquals(10_000_000L, idx.durationUs)
    }

    private fun moof(trackId: Int, base: Long, durations: List<Long>, tfdtV1: Boolean = true): ByteArray {
        val tfhd = box("tfhd", byteArrayOf(0, 2, 0, 0), i32(trackId.toLong()))
        val tfdt = if (tfdtV1) box("tfdt", byteArrayOf(1, 0, 0, 0), i64(base)) else box("tfdt", byteArrayOf(0, 0, 0, 0), i32(base))
        val trun = box("trun", byteArrayOf(0, 0, 1, 0), i32(durations.size.toLong()), *durations.map { i32(it) }.toTypedArray())
        return box("moof", box("mfhd", ByteArray(8)), box("traf", tfhd, tfdt, trun))
    }

    @Test fun lastFragmentEnd_isBaseTimePlusSampleDurations() {
        val tracks = MfraIndex.parseMoov(box("moov", trak(1, 15360, 0, "vide")))!!
        assertEquals(15360L * 10 + 3 * 512, MfraIndex.fragmentEndTicks(moof(1, 15360L * 10, listOf(512, 512, 512)), tracks[0]))
        assertEquals(1000L + 2 * 40, MfraIndex.fragmentEndTicks(moof(1, 1000, listOf(40, 40), tfdtV1 = false), tracks[0]))
        assertNull(MfraIndex.fragmentEndTicks(moof(2, 0, listOf(10)), tracks[0])) // trek lain
        assertNull(MfraIndex.fragmentEndTicks(ByteArray(20), tracks[0]))
    }

    @Test fun defaultSampleDuration_fromTrex_isUsedWhenTrunHasNone() {
        val moovBytes = box("moov", trak(1, 1000, 0, "vide"), box("mvex", box("trex", byteArrayOf(0, 0, 0, 0), i32(1), i32(1), i32(33), i32(0), i32(0))))
        val tracks = MfraIndex.parseMoov(moovBytes)!!
        assertEquals(33L, tracks[0].defaultSampleDuration)
    }

    @Test fun refineDuration_extendsEstimate_butNeverShortensMoovDuration() {
        val tracks = MfraIndex.parseMoov(box("moov", trak(1, 15360, 0, "vide")))!!
        val idx = MfraIndex.parseMfra(mfra(tfra(1, 0, listOf(0L to 100L, 153600L to 5000L))), tracks)!!
        val refined = MfraIndex.refineDuration(idx, moof(1, 153600, List(100) { 1536L }))
        assertEquals(20_000_000L, refined.durationUs) // 10 dtk + 100 x 0,1 dtk
        assertEquals(idx.durationUs, MfraIndex.refineDuration(idx, null).durationUs)
        val withMoov = MfraIndex.parseMoov(box("moov", trak(1, 15360, 15360L * 15, "vide")))!!
        val idx2 = MfraIndex.parseMfra(mfra(tfra(1, 0, listOf(0L to 100L))), withMoov)!!
        assertEquals(15_000_000L, MfraIndex.refineDuration(idx2, moof(1, 0, listOf(99999))).durationUs)
    }

    @Test fun invalidInputs_returnNull() {
        val tracks = MfraIndex.parseMoov(box("moov", trak(1, 1000, 0, "vide")))!!
        assertNull(MfraIndex.parseMfra(ByteArray(40), tracks))
        assertNull(MfraIndex.parseMfra(mfra(tfra(9, 0, listOf(0L to 1L))), tracks)) // tak ada tfra untuk trek video
        val truncated = mfra(tfra(1, 0, listOf(0L to 1L, 10L to 2L))).let { it.copyOf(it.size - 30) }
        assertNull(MfraIndex.parseMfra(truncated, tracks))
        assertNull(MfraIndex.parseMoov(ByteArray(8)))
    }

    @Test fun tracksWithoutVideo_fallBackToFirstTrack() {
        val tracks = MfraIndex.parseMoov(box("moov", trak(3, 1000, 0, "soun")))!!
        assertNotNull(MfraIndex.parseMfra(mfra(tfra(3, 0, listOf(0L to 1L))), tracks))
    }
}

class MfraIndexEditShiftTest {
    private fun i32(v: Long) = byteArrayOf((v shr 24).toByte(), (v shr 16).toByte(), (v shr 8).toByte(), v.toByte())
    private fun i64(v: Long) = i32(v shr 32) + i32(v and 0xffffffffL)
    private fun box(type: String, vararg parts: ByteArray): ByteArray {
        val body = ByteArrayOutputStream().also { o -> parts.forEach { o.write(it) } }.toByteArray()
        return i32(8L + body.size) + type.toByteArray(Charsets.US_ASCII) + body
    }
    private fun mvhd(ts: Long) = box("mvhd", byteArrayOf(0, 0, 0, 0), i32(0), i32(0), i32(ts), ByteArray(80))
    private fun elstV0(vararg e: Pair<Long, Long>) = box("elst", byteArrayOf(0, 0, 0, 0), i32(e.size.toLong()), *e.map { i32(it.first) + i32(it.second and 0xffffffffL) + i32(0x10000) }.toTypedArray())
    private fun elstV1(vararg e: Pair<Long, Long>) = box("elst", byteArrayOf(1, 0, 0, 0), i32(e.size.toLong()), *e.map { i64(it.first) + i64(it.second) + i32(0x10000) }.toTypedArray())
    private fun trak(handler: String, scale: Long, elst: ByteArray?): ByteArray {
        val tkhd = box("tkhd", byteArrayOf(0, 0, 0, 3), i32(0), i32(0), i32(1), i32(0), i32(0))
        val mdhd = box("mdhd", byteArrayOf(0, 0, 0, 0), i32(0), i32(0), i32(scale), i32(0), i32(0))
        val hdlr = box("hdlr", byteArrayOf(0, 0, 0, 0), i32(0), handler.toByteArray(Charsets.US_ASCII), ByteArray(12))
        return if (elst == null) box("trak", tkhd, box("mdia", mdhd, hdlr)) else box("trak", tkhd, box("edts", elst), box("mdia", mdhd, hdlr))
    }
    private fun moov(movieTs: Long, vararg traks: ByteArray) = box("moov", mvhd(movieTs), *traks)

    @Test fun twoEntryPattern_giveMediaTimeMinusEmptyEdit() {
        // DLBunny: edit kosong 46 ms (timescale film 1000), media_time 2128 tick (timescale trek 16000) -> 133 ms - 46 ms = 87 ms
        assertEquals(87_000L, MfraIndex.editShiftUs(moov(1000, trak("vide", 16000, elstV0(46L to -1L, 0L to 2128L)))))
        assertEquals(87_000L, MfraIndex.editShiftUs(moov(1000, trak("vide", 16000, elstV1(46L to -1L, 0L to 2128L)))))
    }

    @Test fun unsupportedOrAbsentPatterns_keepOriginalBehavior() {
        assertEquals(0L, MfraIndex.editShiftUs(moov(1000, trak("vide", 16000, elstV0(0L to 1001L))))) // satu edit: sudah ditangani Media3
        assertEquals(0L, MfraIndex.editShiftUs(moov(1000, trak("vide", 16000, null))))
        assertEquals(0L, MfraIndex.editShiftUs(moov(1000, trak("vide", 16000, elstV0(46L to -1L, 100L to 2128L, 0L to 5000L))))) // tiga entri
        assertEquals(0L, MfraIndex.editShiftUs(moov(1000, trak("vide", 16000, elstV0(46L to 10L, 0L to 2128L))))) // entri pertama bukan edit kosong
        assertEquals(0L, MfraIndex.editShiftUs(moov(1000, trak("soun", 16000, elstV0(46L to -1L, 0L to 2128L))))) // bukan trek video
    }

    @Test fun deltaOutOfRange_isIgnored() {
        assertEquals(0L, MfraIndex.editShiftUs(moov(1000, trak("vide", 16000, elstV0(0L to -1L, 0L to 16000L * 2))))) // 2 dtk > batas
        assertEquals(0L, MfraIndex.editShiftUs(moov(1000, trak("vide", 16000, elstV0(500L to -1L, 0L to 100L))))) // negatif
        assertEquals(0L, MfraIndex.editShiftUs(moov(1000, trak("vide", 16000, elstV0(46L to -1L, 0L to 736L))))) // nol (46 ms = 46 ms)
    }

    private fun elstRate(version: Int, rate0: Long, rate1: Long): ByteArray {
        fun entry(d: Long, m: Long, r: Long) = if (version == 1) i64(d) + i64(m) + i32(r) else i32(d) + i32(m and 0xffffffffL) + i32(r)
        return box("elst", byteArrayOf(version.toByte(), 0, 0, 0), i32(2), entry(46, -1, rate0), entry(0, 2128, rate1))
    }

    @Test fun mediaRateNotOne_isIgnored_onEitherEntry_bothVersions() {
        for (v in 0..1) {
            assertEquals(87_000L, MfraIndex.editShiftUs(moov(1000, trak("vide", 16000, elstRate(v, 0x10000L, 0x10000L)))))
            assertEquals(0L, MfraIndex.editShiftUs(moov(1000, trak("vide", 16000, elstRate(v, 0x10000L, 0x20000L))))) // 2,0x pada edit media
            assertEquals(0L, MfraIndex.editShiftUs(moov(1000, trak("vide", 16000, elstRate(v, 0x20000L, 0x10000L))))) // laju tidak 1 pada edit kosong
            assertEquals(0L, MfraIndex.editShiftUs(moov(1000, trak("vide", 16000, elstRate(v, 0x10000L, 0x8000L))))) // 0,5x (fraksi)
            assertEquals(0L, MfraIndex.editShiftUs(moov(1000, trak("vide", 16000, elstRate(v, 0x10000L, 0L))))) // laju 0 (diam)
        }
    }

    @Test fun invalidInput_returnsZero() {
        assertEquals(0L, MfraIndex.editShiftUs(ByteArray(10)))
        assertEquals(0L, MfraIndex.editShiftUs(box("moov", trak("vide", 16000, elstV0(46L to -1L, 0L to 2128L))))) // tanpa mvhd
        assertEquals(0L, MfraIndex.editShiftUs(moov(0, trak("vide", 16000, elstV0(46L to -1L, 0L to 2128L)))))
    }

    @Test fun mediaTimeAboveBound_isIgnored() {
        assertTrue(MfraIndex.MAX_EDIT_SHIFT_US == 500_000L)
        assertEquals(0L, MfraIndex.editShiftUs(moov(1000, trak("vide", 16000, elstV0(0L to -1L, 0L to 16000L)))))
    }

    @Test fun hugeTicksV1_doNotOverflowIntoValidDelta() {
        // media_time besar sekali: tanpa batas, ticks * 1_000_000 meluap dan bisa kebetulan masuk 1..500 ms.
        assertEquals(0L, MfraIndex.editShiftUs(moov(1000, trak("vide", 16000, elstV1(0L to -1L, 0L to 0x7FFF_FFFF_FFFF_0000L)))))
        assertEquals(0L, MfraIndex.editShiftUs(moov(1000, trak("vide", 16000, elstV1(0x7FFF_FFFF_FFFF_0000L to -1L, 0L to 2128L)))))
        assertEquals(0L, MfraIndex.editShiftUs(moov(1000, trak("vide", 16000, elstV1(-5L to -1L, 0L to 2128L)))))
    }

    @Test fun exactBoundaryDeltas_oneMicrosecondAndMax() {
        assertEquals(500_000L, MfraIndex.editShiftUs(moov(1000, trak("vide", 1000, elstV0(0L to -1L, 0L to 500L)))))
        assertEquals(0L, MfraIndex.editShiftUs(moov(1000, trak("vide", 1000, elstV0(0L to -1L, 0L to 501L)))))
        assertEquals(1_000L, MfraIndex.editShiftUs(moov(1000, trak("vide", 1000, elstV0(0L to -1L, 0L to 1L)))))
        assertEquals(0L, MfraIndex.editShiftUs(moov(1000, trak("vide", 1000, elstV0(100L to -1L, 0L to 100L))))) // delta 0
    }
}
