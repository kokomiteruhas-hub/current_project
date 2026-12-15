package com.localify.app.domain.video

/** Satu bab dalam video. [startMs] dalam milidetik sejak awal. */
data class Chapter(val startMs: Long, val title: String)

/** Sumber byte acak (berkas); diganti larik di tes. */
interface RandomAccessSource {
    val length: Long

    /** Membaca sampai [len] byte mulai [pos]; bisa lebih pendek di ujung berkas. */
    fun read(pos: Long, len: Int): ByteArray
}

class ByteArraySource(private val data: ByteArray) : RandomAccessSource {
    override val length: Long get() = data.size.toLong()
    override fun read(pos: Long, len: Int): ByteArray {
        if (pos < 0 || pos >= data.size) return ByteArray(0)
        return data.copyOfRange(pos.toInt(), minOf(data.size.toLong(), pos + len).toInt())
    }
}

/**
 * Membaca bab (chapter) dari penampung video, murni Kotlin: Matroska/WebM (elemen Chapters) dan MP4/MOV (kotak "chpl" gaya Nero
 * di moov/udta). Trek bab QuickTime dan bab yang diletakkan setelah data media di MKV tidak dibaca. Kegagalan apa pun = daftar kosong.
 */
object ChapterReader {
    private const val MAX_CHAPTERS = 500
    private const val MAX_ELEMENT_SCAN = 4_000

    fun read(src: RandomAccessSource): List<Chapter> = runCatching {
        val head = src.read(0, 12)
        when {
            head.size >= 4 && head[0] == 0x1A.toByte() && head[1] == 0x45.toByte() && head[2] == 0xDF.toByte() && head[3] == 0xA3.toByte() -> readMkv(src)
            head.size >= 8 && String(head, 4, 4, Charsets.ISO_8859_1) in setOf("ftyp", "moov", "mdat", "free", "wide") -> readMp4(src)
            else -> emptyList()
        }
    }.getOrDefault(emptyList()).sortedBy { it.startMs }.distinctBy { it.startMs }.take(MAX_CHAPTERS)

    // ---------- MP4 ----------

    private fun readMp4(src: RandomAccessSource): List<Chapter> {
        val moov = findBox(src, 0, src.length, "moov") ?: return emptyList()
        val udta = findBox(src, moov.first, moov.second, "udta") ?: return emptyList()
        val chpl = findBox(src, udta.first, udta.second, "chpl") ?: return emptyList()
        val body = src.read(chpl.first, (chpl.second - chpl.first).coerceAtMost(1_000_000L).toInt())
        if (body.size < 9) return emptyList()
        val version = body[0].toInt() and 0xFF
        var p = 4 + if (version == 1) 4 else 0 // versi+bendera, lalu 4 byte cadangan pada versi 1
        val count = body[p++].toInt() and 0xFF
        val out = ArrayList<Chapter>()
        repeat(count) {
            if (p + 9 > body.size) return@repeat
            var t = 0L
            for (i in 0 until 8) t = (t shl 8) or (body[p + i].toLong() and 0xFF)
            p += 8
            val len = body[p++].toInt() and 0xFF
            if (p + len > body.size) return@repeat
            out += Chapter(t / 10_000L, String(body, p, len, Charsets.UTF_8).trim()) // satuan 100 ns
            p += len
        }
        return out
    }

    /** Mencari kotak [type] langsung di dalam rentang [from, to); mengembalikan rentang isinya (tanpa kepala kotak). */
    private fun findBox(src: RandomAccessSource, from: Long, to: Long, type: String): Pair<Long, Long>? {
        var pos = from
        var guard = 0
        while (pos + 8 <= to && guard++ < MAX_ELEMENT_SCAN) {
            val h = src.read(pos, 16)
            if (h.size < 8) return null
            var size = u32(h, 0)
            val name = String(h, 4, 4, Charsets.ISO_8859_1)
            var headLen = 8L
            if (size == 1L) { // ukuran 64 bit
                if (h.size < 16) return null
                size = 0
                for (i in 8 until 16) size = (size shl 8) or (h[i].toLong() and 0xFF)
                headLen = 16
            } else if (size == 0L) size = to - pos // sampai akhir
            if (size < headLen) return null
            if (name == type) return (pos + headLen) to minOf(to, pos + size)
            pos += size
        }
        return null
    }

    private fun u32(b: ByteArray, o: Int): Long =
        ((b[o].toLong() and 0xFF) shl 24) or ((b[o + 1].toLong() and 0xFF) shl 16) or ((b[o + 2].toLong() and 0xFF) shl 8) or (b[o + 3].toLong() and 0xFF)

    // ---------- Matroska ----------

    private const val ID_SEGMENT = 0x18538067L
    private const val ID_CLUSTER = 0x1F43B675L
    private const val ID_CHAPTERS = 0x1043A770L
    private const val ID_EDITION = 0x45B9L
    private const val ID_ATOM = 0xB6L
    private const val ID_TIME_START = 0x91L
    private const val ID_DISPLAY = 0x80L
    private const val ID_CHAP_STRING = 0x85L
    private const val ID_HIDDEN = 0x98L

    private class Elem(val id: Long, val dataStart: Long, val dataEnd: Long)

    private fun readElem(src: RandomAccessSource, pos: Long, limit: Long): Elem? {
        val h = src.read(pos, 12)
        if (h.isEmpty()) return null
        val idLen = vintLen(h[0].toInt() and 0xFF).takeIf { it in 1..4 } ?: return null
        if (h.size < idLen + 1) return null
        var id = 0L
        for (i in 0 until idLen) id = (id shl 8) or (h[i].toLong() and 0xFF)
        val first = h[idLen].toInt() and 0xFF
        val sizeLen = vintLen(first).takeIf { it in 1..8 } ?: return null
        if (h.size < idLen + sizeLen) return null
        var size = (first and (0xFF shr sizeLen)).toLong()
        var unknown = size == (0xFF shr sizeLen).toLong()
        for (i in 1 until sizeLen) {
            val b = h[idLen + i].toLong() and 0xFF
            size = (size shl 8) or b
            if (b != 0xFFL) unknown = false
        }
        val start = pos + idLen + sizeLen
        val end = if (unknown) limit else minOf(limit, start + size)
        return Elem(id, start, end)
    }

    private fun vintLen(first: Int): Int = if (first == 0) 0 else Integer.numberOfLeadingZeros(first) - 24 + 1

    private fun readMkv(src: RandomAccessSource): List<Chapter> {
        var pos = 0L
        val end = src.length
        var guard = 0
        // Lewati kepala EBML lalu masuk Segment.
        while (pos < end && guard++ < 20) {
            val e = readElem(src, pos, end) ?: return emptyList()
            if (e.id == ID_SEGMENT) return scanSegment(src, e.dataStart, e.dataEnd)
            pos = e.dataEnd
        }
        return emptyList()
    }

    private fun scanSegment(src: RandomAccessSource, from: Long, to: Long): List<Chapter> {
        var pos = from
        var guard = 0
        while (pos < to && guard++ < MAX_ELEMENT_SCAN) {
            val e = readElem(src, pos, to) ?: return emptyList()
            if (e.id == ID_CLUSTER) return emptyList() // bab di setelah data media tidak dibaca
            if (e.id == ID_CHAPTERS) return readChapters(src, e.dataStart, e.dataEnd)
            if (e.dataEnd <= pos) return emptyList()
            pos = e.dataEnd
        }
        return emptyList()
    }

    private fun readChapters(src: RandomAccessSource, from: Long, to: Long): List<Chapter> {
        val out = ArrayList<Chapter>()
        forEachChild(src, from, to) { ed ->
            if (ed.id == ID_EDITION && out.isEmpty()) forEachChild(src, ed.dataStart, ed.dataEnd) { atom ->
                if (atom.id == ID_ATOM) readAtom(src, atom)?.let { out += it }
            }
        }
        return out
    }

    private fun readAtom(src: RandomAccessSource, atom: Elem): Chapter? {
        var start: Long? = null
        var title = ""
        var hidden = false
        forEachChild(src, atom.dataStart, atom.dataEnd) { c ->
            when (c.id) {
                ID_TIME_START -> start = readUInt(src, c) / 1_000_000L // nanodetik ke milidetik
                ID_HIDDEN -> hidden = readUInt(src, c) != 0L
                ID_DISPLAY -> forEachChild(src, c.dataStart, c.dataEnd) { d ->
                    if (d.id == ID_CHAP_STRING && title.isEmpty()) title = String(src.read(d.dataStart, (d.dataEnd - d.dataStart).coerceAtMost(500).toInt()), Charsets.UTF_8).trim()
                }
            }
        }
        val s = start ?: return null
        return if (hidden) null else Chapter(s, title)
    }

    private fun readUInt(src: RandomAccessSource, e: Elem): Long {
        val b = src.read(e.dataStart, (e.dataEnd - e.dataStart).coerceIn(0, 8).toInt())
        var v = 0L
        for (x in b) v = (v shl 8) or (x.toLong() and 0xFF)
        return v
    }

    private inline fun forEachChild(src: RandomAccessSource, from: Long, to: Long, block: (Elem) -> Unit) {
        var pos = from
        var guard = 0
        while (pos < to && guard++ < MAX_ELEMENT_SCAN) {
            val e = readElem(src, pos, to) ?: return
            block(e)
            if (e.dataEnd <= pos) return
            pos = e.dataEnd
        }
    }
}
