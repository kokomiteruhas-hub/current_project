package com.localify.app.domain.tags

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream

/**
 * FLAC: komentar Vorbis (judul dst.) dan blok PICTURE. Blok lain (STREAMINFO, SEEKTABLE, APPLICATION, CUESHEET) disalin utuh; blok PADDING dibuang.
 * Frame audio tidak disentuh. Komentar yang tidak dikelola (mis. REPLAYGAIN_*, COMMENT, TRACKTOTAL) dipertahankan.
 */
object FlacCodec : TagCodec {
    override val format = TagFormat.FLAC

    private const val PADDING = 1
    private const val VORBIS = 4
    private const val PICTURE = 6

    private class Block(val type: Int, val data: ByteArray)
    private class Parsed(val blocks: List<Block>, val audioOffset: Long)

    private val keys = mapOf(
        TagField.TITLE to "TITLE", TagField.ARTIST to "ARTIST", TagField.ALBUM to "ALBUM", TagField.ALBUM_ARTIST to "ALBUMARTIST",
        TagField.GENRE to "GENRE", TagField.YEAR to "DATE", TagField.TRACK to "TRACKNUMBER"
    )

    private fun parse(input: InputStream): Parsed {
        val magic = TagFormats.readFully(input, 4)
        if (String(magic, Charsets.ISO_8859_1) != "fLaC") throw UnsupportedTagFileException("Bukan berkas FLAC.")
        val blocks = ArrayList<Block>()
        var offset = 4L
        while (true) {
            val h = TagFormats.readFully(input, 4)
            val last = h[0].toInt() and 0x80 != 0
            val type = h[0].toInt() and 0x7F
            val len = ((h[1].toInt() and 0xFF) shl 16) or ((h[2].toInt() and 0xFF) shl 8) or (h[3].toInt() and 0xFF)
            if (type == 127) throw UnsupportedTagFileException("Blok metadata FLAC tidak valid.")
            if (blocks.isEmpty() && type != 0) throw UnsupportedTagFileException("FLAC tanpa STREAMINFO di awal.")
            blocks += Block(type, TagFormats.readFully(input, len))
            offset += 4 + len
            if (last) break
            if (blocks.size > 4096) throw UnsupportedTagFileException("Metadata FLAC tidak wajar.")
        }
        return Parsed(blocks, offset)
    }

    private class Vorbis(val vendor: ByteArray, val comments: List<String>)

    private fun parseVorbis(d: ByteArray): Vorbis {
        fun le(o: Int): Int = (d[o].toInt() and 0xFF) or ((d[o + 1].toInt() and 0xFF) shl 8) or ((d[o + 2].toInt() and 0xFF) shl 16) or ((d[o + 3].toInt() and 0xFF) shl 24)
        try {
            var p = 0
            val vlen = le(p); p += 4
            if (vlen < 0 || p + vlen > d.size) throw UnsupportedTagFileException("Komentar Vorbis rusak.")
            val vendor = d.copyOfRange(p, p + vlen); p += vlen
            val n = le(p); p += 4
            if (n < 0 || n > 100_000) throw UnsupportedTagFileException("Komentar Vorbis rusak.")
            val list = ArrayList<String>(n)
            repeat(n) {
                val l = le(p); p += 4
                if (l < 0 || p + l > d.size) throw UnsupportedTagFileException("Komentar Vorbis rusak.")
                list += String(d, p, l, Charsets.UTF_8); p += l
            }
            return Vorbis(vendor, list)
        } catch (e: IndexOutOfBoundsException) { throw UnsupportedTagFileException("Komentar Vorbis rusak.") }
    }

    private fun buildVorbis(v: Vorbis): ByteArray {
        val o = ByteArrayOutputStream()
        fun le(x: Int) { o.write(x and 0xFF); o.write((x shr 8) and 0xFF); o.write((x shr 16) and 0xFF); o.write((x shr 24) and 0xFF) }
        le(v.vendor.size); o.write(v.vendor); le(v.comments.size)
        for (c in v.comments) { val b = c.toByteArray(Charsets.UTF_8); le(b.size); o.write(b) }
        return o.toByteArray()
    }

    private fun pictureOf(d: ByteArray): Triple<Int, String, ByteArray>? {
        fun be(o: Int): Int = ((d[o].toInt() and 0xFF) shl 24) or ((d[o + 1].toInt() and 0xFF) shl 16) or ((d[o + 2].toInt() and 0xFF) shl 8) or (d[o + 3].toInt() and 0xFF)
        return try {
            var p = 0
            val type = be(p); p += 4
            val ml = be(p); p += 4
            if (ml < 0 || p + ml > d.size) return null
            val mime = String(d, p, ml, Charsets.ISO_8859_1); p += ml
            val dl = be(p); p += 4
            if (dl < 0 || p + dl > d.size) return null
            p += dl + 16 // deskripsi + lebar/tinggi/kedalaman/jumlah warna
            val len = be(p); p += 4
            if (len < 0 || p + len > d.size) return null
            Triple(type, mime, d.copyOfRange(p, p + len))
        } catch (e: IndexOutOfBoundsException) { null }
    }

    private fun buildPicture(img: CoverImage): ByteArray {
        val o = ByteArrayOutputStream()
        fun be(x: Int) { o.write((x ushr 24) and 0xFF); o.write((x ushr 16) and 0xFF); o.write((x ushr 8) and 0xFF); o.write(x and 0xFF) }
        val mime = img.mime.toByteArray(Charsets.ISO_8859_1)
        be(3); be(mime.size); o.write(mime); be(0); be(img.width); be(img.height); be(24); be(0); be(img.bytes.size); o.write(img.bytes)
        return o.toByteArray()
    }

    override fun read(input: InputStream): TagReadResult {
        val p = parse(input)
        val fields = LinkedHashMap<TagField, String>()
        p.blocks.firstOrNull { it.type == VORBIS }?.let { b ->
            val v = parseVorbis(b.data)
            for ((f, key) in keys) {
                val candidates = if (f == TagField.YEAR) listOf("DATE", "YEAR") else listOf(key)
                val raw = candidates.firstNotNullOfOrNull { k -> v.comments.firstOrNull { it.startsWith("$k=", ignoreCase = true) }?.substringAfter('=') } ?: continue
                val s = when (f) {
                    TagField.TRACK -> raw.substringBefore('/').trim()
                    TagField.YEAR -> raw.trim().take(4).takeIf { it.length == 4 && it.all { c -> c.isDigit() } } ?: continue
                    else -> raw.trim()
                }
                if (s.isNotEmpty()) fields[f] = s
            }
        }
        val pics = p.blocks.filter { it.type == PICTURE }.mapNotNull { pictureOf(it.data) }
        val chosen = pics.firstOrNull { it.first == 3 } ?: pics.firstOrNull()
        val fp = TagFormats.sha256Hex(p.blocks.filter { it.type != PADDING && it.type != VORBIS && it.type != PICTURE }
            .fold(ByteArrayOutputStream()) { b, x -> b.write(x.type); b.write(x.data); b }.toByteArray())
        return TagReadResult(TagFormat.FLAC, fields, chosen?.third, chosen?.second, p.audioOffset, fp)
    }

    override fun rewrite(input: InputStream, output: OutputStream, edit: TagEdit): RewriteResult {
        val p = parse(input)
        val kept = p.blocks.filter { it.type != PADDING && it.type != VORBIS && it.type != PICTURE }
        val oldVorbis = p.blocks.firstOrNull { it.type == VORBIS }?.let { parseVorbis(it.data) }
        val vorbis = Vorbis(oldVorbis?.vendor ?: "Localify".toByteArray(), (oldVorbis?.comments ?: emptyList()).toMutableList().also { list ->
            for ((field, value) in edit.fields) {
                val names = if (field == TagField.YEAR) listOf("DATE", "YEAR") else listOf(keys.getValue(field))
                list.removeAll { c -> names.any { n -> c.startsWith("$n=", ignoreCase = true) } }
                if (value.isNotEmpty()) list += "${keys.getValue(field)}=$value"
            }
        })
        val pictures: List<ByteArray> = when (val c = edit.cover) {
            CoverEdit.Keep -> p.blocks.filter { it.type == PICTURE }.map { it.data }
            CoverEdit.Remove -> emptyList()
            is CoverEdit.Replace -> listOf(buildPicture(c.image))
        }
        val all = ArrayList<Block>(kept)
        all += Block(VORBIS, buildVorbis(vorbis))
        pictures.forEach { all += Block(PICTURE, it) }
        for (b in all) if (b.data.size > 0xFFFFFF) throw UnsupportedTagFileException("Blok metadata terlalu besar untuk FLAC.")
        output.write("fLaC".toByteArray(Charsets.ISO_8859_1))
        var written = 4L
        all.forEachIndexed { i, b ->
            val len = b.data.size
            output.write((if (i == all.lastIndex) 0x80 else 0) or b.type)
            output.write((len ushr 16) and 0xFF); output.write((len ushr 8) and 0xFF); output.write(len and 0xFF)
            output.write(b.data)
            written += 4 + len
        }
        val (n, sha) = TagFormats.copyAudio(ByteArray(0), input, output)
        return RewriteResult(written, n, sha)
    }
}
