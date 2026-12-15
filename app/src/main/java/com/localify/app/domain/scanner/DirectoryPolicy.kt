package com.localify.app.domain.scanner

/** Keputusan untuk satu folder saat penelusuran SAF (SCANNER_DESIGN 6.1, keputusan D4). */
enum class DirectoryDecision {
    SCAN,

    /** Folder berisi `.nomedia`: folder dan seluruh subfoldernya dilewati. */
    SKIP_NOMEDIA,

    /** Nama folder diawali titik: tersembunyi, diperlakukan seperti MediaStore. */
    SKIP_HIDDEN
}

object DirectoryPolicy {
    const val NOMEDIA_FILE = ".nomedia"

    fun hasNoMedia(childNames: Collection<String>): Boolean = childNames.any { it.equals(NOMEDIA_FILE, ignoreCase = true) }

    fun isHiddenName(name: String): Boolean = name.startsWith(".")

    /**
     * [isScanRoot]: folder akar yang dipilih pengguna. Namanya tidak dinilai (pengguna sengaja memilihnya),
     * tetapi `.nomedia` di akar tetap berlaku; UI melaporkannya sebagai "0 media - folder berisi .nomedia".
     * `.nomedia` diperiksa lebih dulu daripada nama tersembunyi.
     *
     * [includeHidden] (saklar global "Sertakan Folder Tersembunyi dan .nomedia"): true = folder bertitik dan folder ber-`.nomedia` TETAP dipindai
     * (beserta subfolder); false (bawaan) = aturan D4 di atas tidak berubah.
     */
    fun decide(isScanRoot: Boolean, name: String, childNames: Collection<String>, includeHidden: Boolean = false): DirectoryDecision = when {
        includeHidden -> DirectoryDecision.SCAN
        hasNoMedia(childNames) -> DirectoryDecision.SKIP_NOMEDIA
        !isScanRoot && isHiddenName(name) -> DirectoryDecision.SKIP_HIDDEN
        else -> DirectoryDecision.SCAN
    }

    /** Subfolder bernama [name] boleh dimasukkan ke antrean penelusuran? Folder bertitik hanya bila [includeHidden]. */
    fun shouldDescend(name: String, includeHidden: Boolean): Boolean = includeHidden || !isHiddenName(name)
}
