package com.localify.app.domain.files

/** Urutan daftar File Manager (pemilih berkas). Hanya mengubah urutan tampil; data berkas dan hierarki tidak berubah. */
enum class PickerSort(val label: String) {
    NAME_ASC("Nama A–Z"), NAME_DESC("Nama Z–A"), NEWEST("Terbaru"), OLDEST("Terlama"), SIZE_DESC("Ukuran terbesar"), SIZE_ASC("Ukuran terkecil");

    companion object {
        fun fromStored(v: String?): PickerSort = entries.firstOrNull { it.name == v } ?: NAME_ASC
    }

    /**
     * Folder selalu di atas. Untuk urutan tanggal folder ikut tanggal ubahnya; untuk urutan ukuran folder (tanpa ukuran) diurut nama A–Z.
     * Hasil seri diurut nama agar stabil.
     */
    fun comparator(): Comparator<PickItem> {
        val byName = compareBy<PickItem> { it.name.lowercase() }
        val dirsFirst = compareBy<PickItem> { !it.isDir }
        return when (this) {
            NAME_ASC -> dirsFirst.then(byName)
            NAME_DESC -> dirsFirst.then(compareByDescending<PickItem> { it.name.lowercase() })
            NEWEST -> dirsFirst.then(compareByDescending<PickItem> { it.modified }).then(byName)
            OLDEST -> dirsFirst.then(compareBy<PickItem> { it.modified }).then(byName)
            SIZE_DESC -> dirsFirst.then { a, b -> if (a.isDir && b.isDir) byName.compare(a, b) else b.size.compareTo(a.size) }.then(byName)
            SIZE_ASC -> dirsFirst.then { a, b -> if (a.isDir && b.isDir) byName.compare(a, b) else a.size.compareTo(b.size) }.then(byName)
        }
    }
}
