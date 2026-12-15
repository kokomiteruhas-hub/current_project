package com.localify.app.domain.tags

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

/** Berkas uji dibuat dengan penyusun byte mandiri (bukan dari kode codec) supaya pengujian tidak berputar-putar. */
object TagFixtures {
    fun syncsafe(v: Int) = byteArrayOf(((v shr 21) and 0x7F).toByte(), ((v shr 14) and 0x7F).toByte(), ((v shr 7) and 0x7F).toByte(), (v and 0x7F).toByte())
    fun be32(v: Int) = byteArrayOf((v ushr 24).toByte(), (v ushr 16).toByte(), (v ushr 8).toByte(), v.toByte())
    fun le32(v: Int) = byteArrayOf(v.toByte(), (v ushr 8).toByte(), (v ushr 16).toByte(), (v ushr 24).toByte())

    fun frame(major: Int, id: String, data: ByteArray, flags: Int = 0): ByteArray =
        id.toByteArray() + (if (major == 4) syncsafe(data.size) else be32(data.size)) + byteArrayOf((flags shr 8).toByte(), flags.toByte()) + data

    fun latin1(s: String) = byteArrayOf(0) + s.toByteArray(Charsets.ISO_8859_1)

    fun audio(n: Int = 6000, seed: Int = 7): ByteArray {
        val r = java.util.Random(seed.toLong())
        return ByteArray(n).also { r.nextBytes(it); it[0] = 0xFF.toByte(); it[1] = 0xFB.toByte() }
    }

    fun id3(major: Int, frames: List<ByteArray>, flags: Int = 0, pad: Int = 0): ByteArray {
        val body = frames.fold(ByteArray(0)) { a, f -> a + f } + ByteArray(pad)
        return "ID3".toByteArray() + byteArrayOf(major.toByte(), 0, flags.toByte()) + syncsafe(body.size) + body
    }

    fun apic(major: Int, mime: String, type: Int, img: ByteArray): ByteArray =
        frame(major, "APIC", byteArrayOf(0) + mime.toByteArray() + byteArrayOf(0, type.toByte(), 0) + img)

    /** MP3 uji: tag lama + audio acak + ID3v1 palsu di akhir. */
    fun mp3(major: Int = 3, withCover: Boolean = true, audio: ByteArray = audio()): ByteArray {
        val frames = mutableListOf(
            frame(major, "TIT2", latin1("Lama")), frame(major, "TPE1", latin1("Artis Lama")), frame(major, "TALB", latin1("Album Lama")),
            frame(major, if (major == 4) "TDRC" else "TYER", latin1("1999")), frame(major, "TRCK", latin1("3/12")),
            frame(major, "TXXX", byteArrayOf(0) + "REPLAYGAIN".toByteArray() + byteArrayOf(0) + "-3 dB".toByteArray()),
            frame(major, "PRIV", "owner".toByteArray() + byteArrayOf(0, 1, 2, 3)),
            frame(major, "COMM", byteArrayOf(0) + "eng".toByteArray() + byteArrayOf(0) + "catatan".toByteArray())
        )
        if (withCover) frames += apic(major, "image/png", 3, byteArrayOf(1, 2, 3, 4, 5))
        val v1 = "TAG".toByteArray() + ByteArray(125) { 0x20 }
        return id3(major, frames, pad = 64) + audio + v1
    }

    fun flac(withPicture: Boolean = true, audio: ByteArray = audio(5000, 11)): ByteArray {
        val o = ByteArrayOutputStream()
        o.write("fLaC".toByteArray())
        fun block(type: Int, data: ByteArray, last: Boolean) { o.write((if (last) 0x80 else 0) or type); o.write((data.size ushr 16) and 0xFF); o.write((data.size ushr 8) and 0xFF); o.write(data.size and 0xFF); o.write(data) }
        block(0, ByteArray(34) { (it + 1).toByte() }, false)
        val v = ByteArrayOutputStream()
        val vendor = "ref libFLAC".toByteArray(); v.write(le32(vendor.size)); v.write(vendor)
        val cs = listOf("TITLE=Lama", "ARTIST=Artis Lama", "ALBUM=Album Lama", "DATE=1999-05-01", "TRACKNUMBER=3", "TRACKTOTAL=12", "REPLAYGAIN_TRACK_GAIN=-3 dB")
        v.write(le32(cs.size)); cs.forEach { val b = it.toByteArray(); v.write(le32(b.size)); v.write(b) }
        block(4, v.toByteArray(), false)
        block(3, byteArrayOf(9, 8, 7, 6), false) // SEEKTABLE (tidak dikelola)
        if (withPicture) {
            val pic = ByteArrayOutputStream(); val mime = "image/png".toByteArray(); val img = byteArrayOf(5, 4, 3, 2, 1)
            pic.write(be32(3)); pic.write(be32(mime.size)); pic.write(mime); pic.write(be32(0)); pic.write(be32(10)); pic.write(be32(10)); pic.write(be32(24)); pic.write(be32(0)); pic.write(be32(img.size)); pic.write(img)
            block(6, pic.toByteArray(), false)
        }
        block(1, ByteArray(100), true) // PADDING terakhir
        o.write(audio)
        return o.toByteArray()
    }

    fun sha(b: ByteArray) = TagFormats.sha256Hex(b)
}

class TagCodecTest {
    private val img = CoverImage(byteArrayOf(9, 9, 9, 9, 9, 9), "image/jpeg", 600, 600)

    private fun rewrite(codec: TagCodec, src: ByteArray, edit: TagEdit): ByteArray {
        val out = ByteArrayOutputStream()
        codec.rewrite(ByteArrayInputStream(src), out, edit)
        return out.toByteArray()
    }
    private fun read(codec: TagCodec, b: ByteArray) = codec.read(ByteArrayInputStream(b))
    private fun audioOf(codec: TagCodec, b: ByteArray): ByteArray = b.copyOfRange(read(codec, b).audioOffset.toInt(), b.size)

    @Test fun detect_formats() {
        assertEquals(Id3v2Codec, TagFormats.detect(TagFixtures.mp3()))
        assertEquals(Id3v2Codec, TagFormats.detect(TagFixtures.audio()))                 // MP3 tanpa tag
        assertEquals(FlacCodec, TagFormats.detect(TagFixtures.flac()))
        assertNull(TagFormats.detect("OggS....".toByteArray()))
        assertNull(TagFormats.detect(byteArrayOf(0xFF.toByte(), 0xF1.toByte(), 0, 0)))   // ADTS/AAC
        assertNull(TagFormats.detect("RIFF....WAVE".toByteArray()))
        assertNull(TagFormats.detect(byteArrayOf(0, 0, 0, 0x20, 'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte())))  // MP4/M4A
    }

    @Test fun mp3_read_fields() {
        val r = read(Id3v2Codec, TagFixtures.mp3())
        assertEquals(mapOf(TagField.TITLE to "Lama", TagField.ARTIST to "Artis Lama", TagField.ALBUM to "Album Lama", TagField.YEAR to "1999", TagField.TRACK to "3"), r.fields)
        assertArrayEquals(byteArrayOf(1, 2, 3, 4, 5), r.cover)
        assertEquals("image/png", r.coverMime)
    }

    @Test fun mp3_edit_changesOnlyRequested_keepsOtherFramesAudioAndId3v1() {
        for (major in listOf(3, 4)) {
            val src = TagFixtures.mp3(major)
            val before = read(Id3v2Codec, src)
            val out = rewrite(Id3v2Codec, src, TagEdit(mapOf(TagField.TITLE to "Baru", TagField.GENRE to "Rock", TagField.YEAR to "2024")))
            val after = read(Id3v2Codec, out)
            assertEquals("Baru", after.fields[TagField.TITLE]); assertEquals("Rock", after.fields[TagField.GENRE]); assertEquals("2024", after.fields[TagField.YEAR])
            assertEquals("Artis Lama", after.fields[TagField.ARTIST]); assertEquals("3", after.fields[TagField.TRACK])
            assertEquals(before.preservedFingerprint, after.preservedFingerprint)                 // TXXX, PRIV, COMM utuh
            assertArrayEquals(audioOf(Id3v2Codec, src), audioOf(Id3v2Codec, out))                // audio + ID3v1 byte-per-byte
            assertArrayEquals(before.cover, after.cover)                                          // sampul dibiarkan
            assertTrue(String(out, Charsets.ISO_8859_1).contains(if (major == 4) "TDRC" else "TYER"))
        }
    }

    @Test fun mp3_unicode_roundTrip_inBothVersions() {
        for (major in listOf(3, 4)) {
            val out = rewrite(Id3v2Codec, TagFixtures.mp3(major), TagEdit(mapOf(TagField.TITLE to "日本語の歌 ☕", TagField.ARTIST to "Café Ñandú")))
            val r = read(Id3v2Codec, out)
            assertEquals("日本語の歌 ☕", r.fields[TagField.TITLE]); assertEquals("Café Ñandú", r.fields[TagField.ARTIST])
        }
    }

    @Test fun mp3_cover_replace_remove_keep() {
        val src = TagFixtures.mp3()
        val rep = read(Id3v2Codec, rewrite(Id3v2Codec, src, TagEdit(emptyMap(), CoverEdit.Replace(img))))
        assertArrayEquals(img.bytes, rep.cover); assertEquals("image/jpeg", rep.coverMime)
        assertNull(read(Id3v2Codec, rewrite(Id3v2Codec, src, TagEdit(emptyMap(), CoverEdit.Remove))).cover)
        assertArrayEquals(byteArrayOf(1, 2, 3, 4, 5), read(Id3v2Codec, rewrite(Id3v2Codec, src, TagEdit(mapOf(TagField.ALBUM to "X")))).cover)
    }

    @Test fun mp3_removeField_empty_deletesFrame() {
        val out = rewrite(Id3v2Codec, TagFixtures.mp3(), TagEdit(mapOf(TagField.ALBUM to "", TagField.TRACK to "")))
        val f = read(Id3v2Codec, out).fields
        assertNull(f[TagField.ALBUM]); assertNull(f[TagField.TRACK]); assertEquals("Lama", f[TagField.TITLE])
    }

    @Test fun mp3_withoutTag_getsTagPrepended_audioIdentical() {
        val a = TagFixtures.audio()
        val out = rewrite(Id3v2Codec, a, TagEdit(mapOf(TagField.TITLE to "Baru")))
        val r = read(Id3v2Codec, out)
        assertEquals("Baru", r.fields[TagField.TITLE])
        assertArrayEquals(a, out.copyOfRange(r.audioOffset.toInt(), out.size))
    }

    @Test fun mp3_unsupported_orCorrupt_isRejected_neverGuessed() {
        fun rejects(b: ByteArray) { try { read(Id3v2Codec, b); fail("harus ditolak") } catch (e: UnsupportedTagFileException) { assertTrue(e.message!!.isNotEmpty()) } }
        rejects("ID3".toByteArray() + byteArrayOf(2, 0, 0) + TagFixtures.syncsafe(20) + ByteArray(20))                      // ID3v2.2
        rejects(TagFixtures.id3(3, listOf(TagFixtures.frame(3, "TIT2", TagFixtures.latin1("x"))), flags = 0x80) + TagFixtures.audio())   // unsynchronisation
        rejects(TagFixtures.mp3().copyOf(40))                                                                                // terpotong
        val badFrame = TagFixtures.id3(3, listOf("TIT2".toByteArray() + TagFixtures.be32(5000) + byteArrayOf(0, 0, 0, 65)))   // ukuran frame melampaui tag
        rejects(badFrame + TagFixtures.audio())
    }

    @Test fun flac_read_and_edit_keepsEverythingElse() {
        val src = TagFixtures.flac()
        val before = read(FlacCodec, src)
        assertEquals(mapOf(TagField.TITLE to "Lama", TagField.ARTIST to "Artis Lama", TagField.ALBUM to "Album Lama", TagField.YEAR to "1999", TagField.TRACK to "3"), before.fields)
        val out = rewrite(FlacCodec, src, TagEdit(mapOf(TagField.TITLE to "日本語", TagField.TRACK to "7", TagField.YEAR to "2025", TagField.ALBUM_ARTIST to "VA")))
        val after = read(FlacCodec, out)
        assertEquals("日本語", after.fields[TagField.TITLE]); assertEquals("7", after.fields[TagField.TRACK]); assertEquals("2025", after.fields[TagField.YEAR]); assertEquals("VA", after.fields[TagField.ALBUM_ARTIST])
        assertEquals(before.preservedFingerprint, after.preservedFingerprint)                  // STREAMINFO + SEEKTABLE utuh
        assertArrayEquals(audioOf(FlacCodec, src), audioOf(FlacCodec, out))
        assertArrayEquals(before.cover, after.cover)
        val text = String(out, Charsets.UTF_8)
        assertTrue(text.contains("REPLAYGAIN_TRACK_GAIN=-3 dB")); assertTrue(text.contains("TRACKTOTAL=12"))   // komentar lain dipertahankan
        assertEquals(0, out[4].toInt() and 0x7F)                                                // STREAMINFO tetap pertama
    }

    @Test fun flac_cover_replace_remove_andLastFlag() {
        val src = TagFixtures.flac()
        val rep = read(FlacCodec, rewrite(FlacCodec, src, TagEdit(emptyMap(), CoverEdit.Replace(img))))
        assertArrayEquals(img.bytes, rep.cover); assertEquals("image/jpeg", rep.coverMime)
        val removed = rewrite(FlacCodec, src, TagEdit(emptyMap(), CoverEdit.Remove))
        assertNull(read(FlacCodec, removed).cover)
        assertArrayEquals(audioOf(FlacCodec, src), audioOf(FlacCodec, removed))
        val noPic = rewrite(FlacCodec, TagFixtures.flac(withPicture = false), TagEdit(mapOf(TagField.GENRE to "Jazz")))
        assertEquals("Jazz", read(FlacCodec, noPic).fields[TagField.GENRE])
    }

    @Test fun flac_unsupported_isRejected() {
        try { read(FlacCodec, "fLaC".toByteArray() + byteArrayOf(0x84.toByte(), 0, 0, 2, 1, 2)); fail("harus ditolak") } catch (e: UnsupportedTagFileException) { assertNotNull(e.message) }  // tanpa STREAMINFO
        try { read(FlacCodec, TagFixtures.flac().copyOf(30)); fail("harus ditolak") } catch (e: UnsupportedTagFileException) { assertNotNull(e.message) }
    }
}
