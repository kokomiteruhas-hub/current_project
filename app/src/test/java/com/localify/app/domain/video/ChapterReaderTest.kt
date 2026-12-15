package com.localify.app.domain.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

class ChapterReaderTest {
    private fun be(v: Long, n: Int) = ByteArray(n) { ((v shr (8 * (n - 1 - it))) and 0xFF).toByte() }
    private fun box(type: String, body: ByteArray) = be(8L + body.size, 4) + type.toByteArray(Charsets.ISO_8859_1) + body

    private fun chpl(chapters: List<Pair<Long, String>>): ByteArray {
        val b = ByteArrayOutputStream()
        b.write(byteArrayOf(1, 0, 0, 0)); b.write(ByteArray(4)); b.write(chapters.size)
        for ((ms, t) in chapters) { b.write(be(ms * 10_000L, 8)); val tb = t.toByteArray(); b.write(tb.size); b.write(tb) }
        return box("chpl", b.toByteArray())
    }

    @Test fun mp4Chpl_readsChapters() {
        val file = box("ftyp", "isom0000".toByteArray()) + box("mdat", ByteArray(50)) +
            box("moov", box("mvhd", ByteArray(20)) + box("udta", chpl(listOf(0L to "Awal", 65_000L to "Tengah", 130_500L to "Akhir"))))
        val ch = ChapterReader.read(ByteArraySource(file))
        assertEquals(listOf(Chapter(0, "Awal"), Chapter(65_000, "Tengah"), Chapter(130_500, "Akhir")), ch)
    }

    @Test fun mp4WithoutChapters_isEmpty() {
        val file = box("ftyp", "isom0000".toByteArray()) + box("moov", box("mvhd", ByteArray(20)))
        assertTrue(ChapterReader.read(ByteArraySource(file)).isEmpty())
    }

    // Elemen EBML: id mentah, ukuran vint 1 byte (sampai 126 byte isi).
    private fun el(id: Long, body: ByteArray): ByteArray {
        val idLen = if (id > 0xFFFFFF) 4 else if (id > 0xFFFF) 3 else if (id > 0xFF) 2 else 1
        return be(id, idLen) + byteArrayOf((0x80 or body.size).toByte()) + body
    }

    private fun atom(ns: Long, title: String) = el(0xB6, el(0x91, be(ns, 8)) + el(0x80, el(0x85, title.toByteArray())))

    @Test fun mkv_readsChaptersBeforeClusters() {
        val chapters = el(0x1043A770, el(0x45B9, atom(0, "Intro") + atom(5_000_000_000L, "Bagian dua")))
        val segBody = el(0x1549A966, ByteArray(10)) + chapters + el(0x1F43B675, ByteArray(20))
        val file = el(0x1A45DFA3, ByteArray(6)) + segment(segBody)
        val ch = ChapterReader.read(ByteArraySource(file))
        assertEquals(listOf(Chapter(0, "Intro"), Chapter(5_000, "Bagian dua")), ch)
    }

    // Segment dengan ukuran 2 byte (0x4000 | n) agar muat isi > 126 byte.
    private fun segment(body: ByteArray) = be(0x18538067, 4) + byteArrayOf((0x40 or (body.size shr 8)).toByte(), (body.size and 0xFF).toByte()) + body

    @Test fun mkv_noChaptersBeforeCluster_isEmpty() {
        val segBody = el(0x1F43B675, ByteArray(20)) + el(0x1043A770, el(0x45B9, atom(0, "Terlambat")))
        val file = el(0x1A45DFA3, ByteArray(6)) + segment(segBody)
        assertTrue(ChapterReader.read(ByteArraySource(file)).isEmpty())
    }

    @Test fun garbageAndEmpty_areEmpty() {
        assertTrue(ChapterReader.read(ByteArraySource(ByteArray(0))).isEmpty())
        assertTrue(ChapterReader.read(ByteArraySource(ByteArray(100) { it.toByte() })).isEmpty())
    }
}
