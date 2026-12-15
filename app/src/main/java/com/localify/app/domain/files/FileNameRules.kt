package com.localify.app.domain.files

/** Hasil validasi nama baru: [Ok] membawa nama lengkap (dengan ekstensi) atau [Error] dengan pesan untuk pengguna. */
sealed interface RenameCheck {
    data class Ok(val fullName: String) : RenameCheck
    data class Error(val message: String) : RenameCheck
}

/** Aturan murni ganti nama berkas (tanpa Android) agar bisa diuji di JVM. */
object FileNameRules {
    private const val MAX_BYTES = 255
    private val FORBIDDEN = charArrayOf('/', '\\', ':', '*', '?', '"', '<', '>', '|')

    /** Pisahkan nama menjadi (dasar, ekstensi dengan titik). Nama tanpa titik, atau berawalan titik saja, tidak punya ekstensi. */
    fun split(name: String): Pair<String, String> {
        val dot = name.lastIndexOf('.')
        return if (dot <= 0) name to "" else name.substring(0, dot) to name.substring(dot)
    }

    /** Ekstensi dipertahankan; pengguna hanya mengubah bagian dasar. [siblings] = nama lain di folder yang sama (boleh kosong bila tak diketahui). */
    fun validate(currentName: String, newBase: String, siblings: Collection<String> = emptyList()): RenameCheck {
        val base = newBase.trim().trimEnd('.')
        val (_, ext) = split(currentName)
        if (base.isEmpty()) return RenameCheck.Error("Nama tidak boleh kosong.")
        if (base == "." || base == "..") return RenameCheck.Error("Nama tidak valid.")
        if (base.any { it in FORBIDDEN || it.code < 32 }) return RenameCheck.Error("Nama tidak boleh memuat / \\ : * ? \" < > | atau karakter kontrol.")
        val full = base + ext
        if (full.toByteArray(Charsets.UTF_8).size > MAX_BYTES) return RenameCheck.Error("Nama terlalu panjang.")
        if (full == currentName) return RenameCheck.Error("Nama tidak berubah.")
        if (siblings.any { it != currentName && it.equals(full, ignoreCase = true) }) return RenameCheck.Error("Sudah ada berkas dengan nama itu di folder ini.")
        return RenameCheck.Ok(full)
    }

    /** Document ID baru setelah ganti nama: bagian sebelum nama (sampai `/` atau `:` terakhir) tetap, nama diganti. */
    fun renamedDocumentId(docId: String, newName: String): String {
        val cut = maxOf(docId.lastIndexOf('/'), docId.lastIndexOf(':'))
        return docId.substring(0, cut + 1) + newName
    }

    /** Kunci kanonik baru: segmen nama (setelah `/` terakhir) diganti nama baru huruf kecil; null bila kunci lama null atau tak berbentuk lokasi. */
    fun newCanonicalKey(oldKey: String?, newName: String): String? {
        val key = oldKey ?: return null
        val slash = key.lastIndexOf('/')
        val bar = key.indexOf('|')
        if (bar < 0) return null
        return if (slash > bar) key.substring(0, slash + 1) + newName.lowercase() else key.substring(0, bar + 1) + newName.lowercase()
    }
}
