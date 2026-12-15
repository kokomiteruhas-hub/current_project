package com.localify.app.domain.files

/** Satu butir daftar pemilih berkas: folder atau berkas, tanpa tipe Android (agar mudah diuji). */
data class PickItem(val id: String, val name: String, val isDir: Boolean, val size: Long = 0L, val modified: Long = 0L)

/**
 * Aturan saring dan urut pemilih berkas dalam aplikasi: hanya berkas dengan ekstensi yang dibutuhkan yang tampil (folder tetap tampil agar bisa
 * dijelajahi), nama yang cocok dengan pencarian, folder lebih dulu lalu berkas, masing-masing menurut nama (tanpa membedakan huruf besar kecil).
 */
object PickerFilter {
    fun extensionOf(name: String): String = name.substringAfterLast('.', "").lowercase()

    fun matches(name: String, extensions: List<String>): Boolean {
        if (extensions.isEmpty()) return true
        val ext = extensionOf(name)
        return ext.isNotEmpty() && extensions.any { it.trimStart('.').lowercase() == ext }
    }

    fun filter(items: List<PickItem>, extensions: List<String>, query: String = "", sort: PickerSort = PickerSort.NAME_ASC): List<PickItem> {
        val q = query.trim()
        return items
            .filter { it.isDir || matches(it.name, extensions) }
            .filter { q.isEmpty() || it.name.contains(q, ignoreCase = true) }
            .sortedWith(sort.comparator())
    }

    /** Teks petunjuk, mis. "Hanya berkas .srt, .vtt". */
    fun hint(extensions: List<String>): String =
        if (extensions.isEmpty()) "Semua berkas" else "Hanya berkas " + extensions.joinToString(", ") { "." + it.trimStart('.').lowercase() }
}
