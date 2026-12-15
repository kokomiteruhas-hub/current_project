package com.localify.app.domain.tags

import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest

/**
 * Tag Editor (Phase 10.7): model dan kontrak penulis tag. Murni (tanpa Android) supaya dapat dites JVM.
 * Penulis hanya membangun ulang blok tag di awal berkas; byte audio disalin utuh (tanpa re-encode) dan di-hash untuk validasi.
 */
enum class TagField { TITLE, ARTIST, ALBUM, ALBUM_ARTIST, GENRE, YEAR, TRACK }

enum class TagFormat(val label: String) { MP3("MP3"), FLAC("FLAC") }

/** Gambar sampul yang sudah siap disimpan (sudah diperkecil/dikompres). */
class CoverImage(val bytes: ByteArray, val mime: String, val width: Int, val height: Int)

sealed interface CoverEdit {
    /** Sampul yang ada dibiarkan apa adanya. */
    data object Keep : CoverEdit
    data object Remove : CoverEdit
    class Replace(val image: CoverImage) : CoverEdit
}

/**
 * Perubahan yang diminta. [fields] hanya memuat field yang BERUBAH; nilai kosong = hapus field itu. Field/frame lain tidak disentuh.
 * Nilai YEAR dan TRACK harus berupa angka (divalidasi pemanggil).
 */
class TagEdit(val fields: Map<TagField, String>, val cover: CoverEdit = CoverEdit.Keep) {
    val isEmpty: Boolean get() = fields.isEmpty() && cover is CoverEdit.Keep
}

class TagReadResult(
    val format: TagFormat,
    val fields: Map<TagField, String>,
    val cover: ByteArray?,
    val coverMime: String?,
    /** Posisi byte pertama audio (setelah blok tag). */
    val audioOffset: Long,
    /** Sidik jari (SHA-256) seluruh blok/frame yang tidak dikelola editor; harus sama sebelum dan sesudah penulisan. */
    val preservedFingerprint: String
)

class RewriteResult(val audioOffset: Long, val audioBytes: Long, val audioSha256: String)

/** Berkas tidak dapat diedit dengan aman (format/versi tidak didukung atau struktur tag rusak). [message] aman ditampilkan. */
class UnsupportedTagFileException(message: String) : Exception(message)

interface TagCodec {
    val format: TagFormat
    /** Membaca tag. [input] diposisikan di awal berkas. */
    fun read(input: InputStream): TagReadResult
    /** Menulis berkas baru ke [output] dengan [edit]; audio disalin utuh. [input] di awal berkas. */
    fun rewrite(input: InputStream, output: OutputStream, edit: TagEdit): RewriteResult
}

object TagFormats {
    /** Mengenali format dari beberapa byte awal; null = tidak didukung (M4A, OGG/Opus, WAV, dll.). */
    fun detect(head: ByteArray, length: Int = head.size): TagCodec? {
        if (length >= 4 && head[0] == 'f'.code.toByte() && head[1] == 'L'.code.toByte() && head[2] == 'a'.code.toByte() && head[3] == 'C'.code.toByte()) return FlacCodec
        if (length >= 3 && head[0] == 'I'.code.toByte() && head[1] == 'D'.code.toByte() && head[2] == '3'.code.toByte()) return Id3v2Codec
        // MP3 tanpa tag: sinkron bingkai MPEG audio (0xFFE) dengan layer bukan 00 (00 = ADTS/AAC).
        if (length >= 2 && (head[0].toInt() and 0xFF) == 0xFF && (head[1].toInt() and 0xE0) == 0xE0 && ((head[1].toInt() shr 1) and 0x03) != 0) return Id3v2Codec
        return null
    }

    fun readFully(input: InputStream, n: Int): ByteArray {
        val buf = ByteArray(n)
        var off = 0
        while (off < n) {
            val r = input.read(buf, off, n - off)
            if (r < 0) throw UnsupportedTagFileException("Berkas terpotong atau tag rusak.")
            off += r
        }
        return buf
    }

    fun sha256Hex(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    /** Menyalin sisa [input] ke [output] sambil menghitung SHA-256 dan jumlah byte; [prefix] ditulis dulu (byte audio yang sudah terbaca). */
    fun copyAudio(prefix: ByteArray, input: InputStream, output: OutputStream): Pair<Long, String> {
        val md = MessageDigest.getInstance("SHA-256")
        var total = 0L
        if (prefix.isNotEmpty()) { output.write(prefix); md.update(prefix); total += prefix.size }
        val buf = ByteArray(64 * 1024)
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            output.write(buf, 0, n); md.update(buf, 0, n); total += n
        }
        return total to md.digest().joinToString("") { "%02x".format(it) }
    }

    fun sha256OfTail(input: InputStream, skip: Long): String {
        var left = skip
        while (left > 0) { val s = input.skip(left); if (s <= 0) { if (input.read() < 0) break else left-- } else left -= s }
        val md = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(64 * 1024)
        while (true) { val n = input.read(buf); if (n < 0) break; md.update(buf, 0, n) }
        return md.digest().joinToString("") { "%02x".format(it) }
    }
}
