package com.localify.app.domain.tags

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream

/**
 * ID3v2.3/2.4 untuk MP3. Hanya frame yang dikelola (judul, artis, album, album artist, genre, tahun, trek, sampul) yang diganti; frame lain
 * disalin byte-per-byte. Tag ID3v1 di akhir berkas dan semua audio tidak disentuh. Tidak didukung: ID3v2.2, unsynchronisation tingkat tag.
 */
object Id3v2Codec : TagCodec {
    override val format = TagFormat.MP3

    private val idOf = mapOf(
        TagField.TITLE to "TIT2", TagField.ARTIST to "TPE1", TagField.ALBUM to "TALB", TagField.ALBUM_ARTIST to "TPE2",
        TagField.GENRE to "TCON", TagField.TRACK to "TRCK"
    )
    private val managedIds = idOf.values.toSet() + setOf("TYER", "TDRC", "APIC")

    private class Frame(val id: String, val raw: ByteArray, val dataOffset: Int)
    private class Parsed(val major: Int, val frames: List<Frame>, val audioOffset: Long, val head: ByteArray, val hasTag: Boolean)

    private fun parse(input: InputStream): Parsed {
        val head = TagFormats.readFully(input, 10)
        if (!(head[0] == 'I'.code.toByte() && head[1] == 'D'.code.toByte() && head[2] == '3'.code.toByte())) {
            return Parsed(3, emptyList(), 0L, head, false)
        }
        val major = head[3].toInt() and 0xFF
        if (major != 3 && major != 4) throw UnsupportedTagFileException("ID3v2.$major belum didukung (hanya ID3v2.3 dan 2.4).")
        val flags = head[5].toInt() and 0xFF
        if (flags and 0x80 != 0) throw UnsupportedTagFileException("Tag memakai unsynchronisation; belum didukung.")
        val size = syncsafe(head, 6)
        if (size < 0 || size > 64 * 1024 * 1024) throw UnsupportedTagFileException("Ukuran tag tidak wajar.")
        val tag = TagFormats.readFully(input, size)
        var pos = 0
        if (flags and 0x40 != 0) { // header tambahan dilewati (akan dibuang pada penulisan)
            if (tag.size < 4) throw UnsupportedTagFileException("Header tambahan rusak.")
            pos = if (major == 4) syncsafe(tag, 0) else 4 + int32(tag, 0)
            if (pos < 4 || pos > tag.size) throw UnsupportedTagFileException("Header tambahan rusak.")
        }
        val frames = ArrayList<Frame>()
        while (pos + 10 <= tag.size && tag[pos].toInt() != 0) {
            val id = String(tag, pos, 4, Charsets.ISO_8859_1)
            if (!id.all { it in 'A'..'Z' || it in '0'..'9' }) throw UnsupportedTagFileException("Frame tag rusak.")
            val fsize = if (major == 4) syncsafe(tag, pos + 4) else int32(tag, pos + 4)
            if (fsize < 0 || pos + 10 + fsize > tag.size) throw UnsupportedTagFileException("Frame tag rusak.")
            frames += Frame(id, tag.copyOfRange(pos, pos + 10 + fsize), 10)
            pos += 10 + fsize
        }
        val footer = if (major == 4 && flags and 0x10 != 0) 10 else 0
        if (footer > 0) TagFormats.readFully(input, footer)
        return Parsed(major, frames, 10L + size + footer, head, true)
    }

    override fun read(input: InputStream): TagReadResult {
        val p = parse(input)
        val fields = LinkedHashMap<TagField, String>()
        fun text(id: String) = p.frames.firstOrNull { it.id == id }?.let { decodeText(it.raw, it.dataOffset) }?.takeIf { it.isNotEmpty() }
        for ((f, id) in idOf) {
            val v = text(id) ?: continue
            fields[f] = if (f == TagField.TRACK) v.substringBefore('/').trim() else v
        }
        (text("TDRC") ?: text("TYER"))?.let { v -> v.take(4).takeIf { y -> y.length == 4 && y.all { it.isDigit() } }?.let { fields[TagField.YEAR] = it } }
        val pics = p.frames.filter { it.id == "APIC" }
        var coverBytes: ByteArray? = null; var coverMime: String? = null
        val chosen = pics.firstOrNull { picType(it) == 3 } ?: pics.firstOrNull()
        if (chosen != null) decodePicture(chosen)?.let { coverBytes = it.first; coverMime = it.second }
        val fp = TagFormats.sha256Hex(p.frames.filter { it.id !in managedIds }.fold(ByteArrayOutputStream()) { b, f -> b.write(f.raw); b }.toByteArray())
        return TagReadResult(TagFormat.MP3, fields, coverBytes, coverMime, p.audioOffset, fp)
    }

    override fun rewrite(input: InputStream, output: OutputStream, edit: TagEdit): RewriteResult {
        val p = parse(input)
        val dropIds = HashSet<String>()
        edit.fields.keys.forEach { f -> if (f == TagField.YEAR) { dropIds += "TYER"; dropIds += "TDRC" } else dropIds += idOf.getValue(f) }
        if (edit.cover !is CoverEdit.Keep) dropIds += "APIC"
        val out = ByteArrayOutputStream()
        for (f in p.frames) if (f.id !in dropIds) out.write(f.raw)
        for ((field, value) in edit.fields) {
            if (value.isEmpty()) continue
            val id = if (field == TagField.YEAR) (if (p.major == 4) "TDRC" else "TYER") else idOf.getValue(field)
            out.write(frame(p.major, id, textData(p.major, value)))
        }
        (edit.cover as? CoverEdit.Replace)?.let { out.write(frame(p.major, "APIC", pictureData(it.image))) }
        val frames = out.toByteArray()
        val header = ByteArray(10)
        "ID3".toByteArray(Charsets.ISO_8859_1).copyInto(header)
        header[3] = p.major.toByte(); header[4] = 0; header[5] = 0
        putSyncsafe(header, 6, frames.size)
        output.write(header); output.write(frames)
        // Tanpa tag lama, 10 byte yang sudah terbaca adalah awal audio.
        val (n, sha) = TagFormats.copyAudio(if (p.hasTag) ByteArray(0) else p.head, input, output)
        return RewriteResult((header.size + frames.size).toLong(), n, sha)
    }

    // ---- util ----
    private fun syncsafe(b: ByteArray, o: Int): Int {
        for (i in 0..3) if (b[o + i].toInt() and 0x80 != 0) return -1
        return (b[o].toInt() shl 21) or (b[o + 1].toInt() shl 14) or (b[o + 2].toInt() shl 7) or b[o + 3].toInt()
    }
    private fun putSyncsafe(b: ByteArray, o: Int, v: Int) {
        b[o] = ((v shr 21) and 0x7F).toByte(); b[o + 1] = ((v shr 14) and 0x7F).toByte(); b[o + 2] = ((v shr 7) and 0x7F).toByte(); b[o + 3] = (v and 0x7F).toByte()
    }
    private fun int32(b: ByteArray, o: Int): Int =
        ((b[o].toInt() and 0xFF) shl 24) or ((b[o + 1].toInt() and 0xFF) shl 16) or ((b[o + 2].toInt() and 0xFF) shl 8) or (b[o + 3].toInt() and 0xFF)

    private fun frame(major: Int, id: String, data: ByteArray): ByteArray {
        val b = ByteArray(10 + data.size)
        id.toByteArray(Charsets.ISO_8859_1).copyInto(b)
        if (major == 4) putSyncsafe(b, 4, data.size) else { b[4] = (data.size ushr 24).toByte(); b[5] = (data.size ushr 16).toByte(); b[6] = (data.size ushr 8).toByte(); b[7] = data.size.toByte() }
        data.copyInto(b, 10)
        return b
    }

    private fun textData(major: Int, s: String): ByteArray {
        if (s.all { it.code < 0x80 }) return byteArrayOf(0) + s.toByteArray(Charsets.ISO_8859_1)
        return if (major == 4) byteArrayOf(3) + s.toByteArray(Charsets.UTF_8)
        else byteArrayOf(1, 0xFF.toByte(), 0xFE.toByte()) + s.toByteArray(Charsets.UTF_16LE)
    }

    private fun decodeText(raw: ByteArray, off: Int): String? {
        if (raw.size <= off) return null
        val enc = raw[off].toInt()
        val body = raw.copyOfRange(off + 1, raw.size)
        val s = when (enc) {
            0 -> String(body, Charsets.ISO_8859_1)
            1 -> decodeUtf16(body)
            2 -> String(body, Charsets.UTF_16BE)
            3 -> String(body, Charsets.UTF_8)
            else -> return null
        }
        return s.trimEnd('\u0000').trim()
    }

    private fun decodeUtf16(b: ByteArray): String {
        if (b.size >= 2 && (b[0].toInt() and 0xFF) == 0xFF && (b[1].toInt() and 0xFF) == 0xFE) return String(b, 2, b.size - 2, Charsets.UTF_16LE)
        if (b.size >= 2 && (b[0].toInt() and 0xFF) == 0xFE && (b[1].toInt() and 0xFF) == 0xFF) return String(b, 2, b.size - 2, Charsets.UTF_16BE)
        return String(b, Charsets.UTF_16LE)
    }

    private fun pictureData(img: CoverImage): ByteArray {
        val o = ByteArrayOutputStream()
        o.write(0); o.write(img.mime.toByteArray(Charsets.ISO_8859_1)); o.write(0); o.write(3); o.write(0); o.write(img.bytes)
        return o.toByteArray()
    }

    /** Memecah APIC: (jenis gambar, mime, data). */
    private fun splitPicture(f: Frame): Triple<Int, String, ByteArray>? {
        val d = f.raw; var i = f.dataOffset
        if (d.size <= i + 4) return null
        val enc = d[i].toInt(); i++
        val mimeEnd = (i until d.size).firstOrNull { d[it].toInt() == 0 } ?: return null
        val mime = String(d, i, mimeEnd - i, Charsets.ISO_8859_1)
        i = mimeEnd + 1
        if (i >= d.size) return null
        val type = d[i].toInt() and 0xFF; i++
        // Deskripsi: berakhir dengan satu null (enc 0/3) atau dua null berpasangan (enc 1/2).
        if (enc == 0 || enc == 3) { while (i < d.size && d[i].toInt() != 0) i++; i++ }
        else { while (i + 1 < d.size && !(d[i].toInt() == 0 && d[i + 1].toInt() == 0)) i += 2; i += 2 }
        if (i > d.size) return null
        return Triple(type, mime, d.copyOfRange(i, d.size))
    }
    private fun picType(f: Frame): Int = splitPicture(f)?.first ?: -1
    private fun decodePicture(f: Frame): Pair<ByteArray, String>? = splitPicture(f)?.let { it.third to it.second }
}
