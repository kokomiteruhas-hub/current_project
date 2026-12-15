package com.localify.app.domain.tags

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/** Berkas tujuan (SAF/MediaStore/File) sebagai dua akses saja, supaya algoritma penulisan aman dapat dites JVM dengan kegagalan buatan. */
interface TagTarget {
    fun openRead(): InputStream
    /** Membuka untuk menimpa isi (terpotong). Dipanggil hanya setelah hasil tervalidasi. */
    fun openWrite(): OutputStream
    /** Uji akses tulis TANPA mengubah isi berkas. Dipanggil sebelum apa pun; false = ditolak dengan alasan izin. */
    fun canWrite(): Boolean = true
}

/**
 * Penulisan tag yang aman terhadap berkas asli. Android SAF/DocumentProvider TIDAK menjamin rename/replace atomik, jadi:
 * 1) salin asli ke cadangan permanen (di penyimpanan aplikasi), 2) tulis hasil ke berkas sementara, 3) validasi hasil sementara
 * (tag terbaca ulang sama persis, frame/blok lain utuh, hash audio sama dengan asli), 4) baru menimpa berkas asli, 5) baca ulang dan cocokkan hash;
 * bila langkah 4-5 gagal, asli dipulihkan dari cadangan. Cadangan dihapus hanya setelah penulisan terverifikasi (atau pemulihan terverifikasi).
 * Bila pemulihan juga gagal, cadangan dipertahankan dan lokasinya dilaporkan. Tidak ada status berhasil tanpa verifikasi pembacaan ulang.
 */
class SafeTagWriter(private val workDir: File, private val backupDir: File) {

    sealed interface Outcome {
        /** Tersimpan dan terverifikasi. [fields] = isi tag sesudah penulisan. */
        class Saved(val fields: Map<TagField, String>, val cover: ByteArray?, val format: TagFormat, val sizeBytes: Long) : Outcome
        /** Ditolak sebelum berkas asli disentuh. */
        class Rejected(val reason: String) : Outcome
        /** Menulis gagal setelah berkas asli mulai ditimpa; asli sudah dipulihkan dan diverifikasi. */
        class FailedRestored(val reason: String) : Outcome
        /** Menulis gagal DAN pemulihan gagal: cadangan asli tersimpan di [backup]. */
        class FailedNotRestored(val reason: String, val backup: File) : Outcome
    }

    fun write(target: TagTarget, edit: TagEdit, extraValidate: (File) -> String? = { null }): Outcome {
        if (edit.isEmpty) return Outcome.Rejected("Tidak ada perubahan.")
        if (!target.canWrite()) return Outcome.Rejected("Tidak ada izin menulis ke berkas ini.")
        workDir.mkdirs(); backupDir.mkdirs()
        val stamp = System.nanoTime().toString()
        val orig = File(backupDir, "$stamp.orig")
        val out = File(workDir, "$stamp.new")
        var keepBackup = false
        try {
            // 1. Salin asli ke cadangan (sekaligus uji akses baca).
            val origSha = try {
                target.openRead().use { copyTo(it, orig) }
            } catch (e: Exception) { return Outcome.Rejected("Berkas tidak dapat dibaca.") }
            if (orig.length() == 0L) return Outcome.Rejected("Berkas kosong.")
            if (orig.length() > MAX_BYTES) return Outcome.Rejected("Berkas terlalu besar untuk diedit dengan aman.")
            if (workDir.usableSpace < orig.length() * 2 + 8_000_000L) return Outcome.Rejected("Ruang penyimpanan tidak cukup untuk menyimpan dengan aman.")

            // 2. Kenali format dan baca tag asli.
            val head = orig.inputStream().use { s -> val b = ByteArray(16); val n = s.read(b); b.copyOf(maxOf(n, 0)) }
            val codec = TagFormats.detect(head, head.size) ?: return Outcome.Rejected("Format berkas ini belum didukung (hanya MP3 dan FLAC).")
            val before = try { orig.inputStream().buffered().use { codec.read(it) } } catch (e: UnsupportedTagFileException) { return Outcome.Rejected(e.message ?: "Tag tidak dapat dibaca.") }

            // 3. Tulis ke berkas sementara.
            val rr = try {
                orig.inputStream().buffered().use { i -> out.outputStream().buffered().use { o -> codec.rewrite(i, o, edit) } }
            } catch (e: UnsupportedTagFileException) { return Outcome.Rejected(e.message ?: "Tag tidak dapat ditulis.") }
            catch (e: IOException) { return Outcome.Rejected("Gagal menyiapkan salinan sementara.") }

            // 4. Validasi hasil sementara.
            val after = try { out.inputStream().buffered().use { codec.read(it) } } catch (e: Exception) { return Outcome.Rejected("Hasil penulisan tidak dapat dibaca ulang; berkas asli tidak diubah.") }
            val expected = before.fields.toMutableMap()
            for ((f, v) in edit.fields) if (v.isEmpty()) expected.remove(f) else expected[f] = v
            if (after.fields != expected) return Outcome.Rejected("Validasi tag gagal; berkas asli tidak diubah.")
            when (val c = edit.cover) {
                CoverEdit.Keep -> if (!sameBytes(before.cover, after.cover)) return Outcome.Rejected("Validasi sampul gagal; berkas asli tidak diubah.")
                CoverEdit.Remove -> if (after.cover != null) return Outcome.Rejected("Validasi sampul gagal; berkas asli tidak diubah.")
                is CoverEdit.Replace -> if (!sameBytes(c.image.bytes, after.cover)) return Outcome.Rejected("Validasi sampul gagal; berkas asli tidak diubah.")
            }
            if (after.preservedFingerprint != before.preservedFingerprint) return Outcome.Rejected("Validasi metadata lain gagal; berkas asli tidak diubah.")
            val origAudio = orig.inputStream().buffered().use { TagFormats.sha256OfTail(it, before.audioOffset) }
            val newAudio = out.inputStream().buffered().use { TagFormats.sha256OfTail(it, after.audioOffset) }
            if (origAudio != newAudio || newAudio != rr.audioSha256) return Outcome.Rejected("Validasi audio gagal (audio berbeda); berkas asli tidak diubah.")
            extraValidate(out)?.let { return Outcome.Rejected(it) }
            val newSha = out.inputStream().buffered().use { sha(it) }

            // 5. Timpa berkas asli lalu verifikasi dengan membaca ulang dari tujuan.
            val problem: String? = try {
                target.openWrite().use { o -> out.inputStream().buffered().use { it.copyTo(o) }; o.flush() }
                val back = target.openRead().use { sha(it) }
                if (back != newSha) "Isi berkas tujuan tidak cocok setelah ditulis." else null
            } catch (e: Exception) { "Penulisan ke berkas tujuan gagal." }
            if (problem == null) {
                return Outcome.Saved(after.fields, after.cover, codec.format, out.length())
            }

            // 6. Gagal sesudah berkas asli mungkin berubah: pulihkan dari cadangan dan verifikasi.
            val restored = try {
                target.openWrite().use { o -> orig.inputStream().buffered().use { it.copyTo(o) }; o.flush() }
                target.openRead().use { sha(it) } == origSha
            } catch (e: Exception) { false }
            return if (restored) Outcome.FailedRestored("$problem Berkas asli sudah dipulihkan.")
            else { keepBackup = true; Outcome.FailedNotRestored("$problem Pemulihan otomatis gagal.", orig) }
        } finally {
            out.delete()
            if (!keepBackup) orig.delete()
        }
    }

    private fun sameBytes(a: ByteArray?, b: ByteArray?): Boolean = (a == null && b == null) || (a != null && b != null && a.contentEquals(b))

    private fun copyTo(input: InputStream, file: File): String {
        val md = java.security.MessageDigest.getInstance("SHA-256")
        file.outputStream().buffered().use { o ->
            val buf = ByteArray(64 * 1024)
            while (true) { val n = input.read(buf); if (n < 0) break; o.write(buf, 0, n); md.update(buf, 0, n) }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    private fun sha(input: InputStream): String {
        val md = java.security.MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(64 * 1024)
        while (true) { val n = input.read(buf); if (n < 0) break; md.update(buf, 0, n) }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    private companion object { const val MAX_BYTES = 512L * 1024 * 1024 }
}
