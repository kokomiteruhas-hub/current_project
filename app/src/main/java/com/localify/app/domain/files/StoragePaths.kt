package com.localify.app.domain.files

/** Pemetaan murni document ID penyimpanan eksternal ke path berkas (tanpa Android). */
object StoragePaths {
    /** `primary:Music/a.mp3` -> `/storage/emulated/0/Music/a.mp3`; `1A2B-3C4D:Movies/v.mp4` -> `/storage/1A2B-3C4D/Movies/v.mp4`; selain itu null. */
    fun fromDocumentId(docId: String?): String? {
        val id = docId ?: return null
        val colon = id.indexOf(':')
        if (colon <= 0) return null
        val volume = id.substring(0, colon)
        val rest = id.substring(colon + 1)
        if (rest.isEmpty() || rest.split('/').any { it == ".." }) return null
        val root = if (volume.equals("primary", ignoreCase = true)) "/storage/emulated/0" else if (volume.lowercase() in setOf("home", "raw", "msf", "downloads")) return null else "/storage/$volume"
        return "$root/$rest"
    }
}
