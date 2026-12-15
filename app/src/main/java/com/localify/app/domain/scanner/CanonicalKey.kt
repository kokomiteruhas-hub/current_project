package com.localify.app.domain.scanner

/**
 * Kunci kanonik = LOKASI file: `volume|path/relatif/namafile`, semuanya huruf kecil (penyimpanan bersama
 * Android tidak peka huruf besar-kecil). Kunci ini mengidentifikasi lokasi, bukan membuktikan isi file sama
 * (DECISIONS D-R23): dua file berlainan isi di lokasi yang sama bisa memberi kunci sama.
 *
 * Murni (tanpa Android) supaya dapat diuji di JVM.
 */
object CanonicalKey {
    const val PRIMARY = "primary"
    const val EXTERNAL_STORAGE_AUTHORITY = "com.android.externalstorage.documents"

    private val LEGACY_PRIMARY_PREFIXES = listOf("/storage/emulated/0/", "/sdcard/", "/storage/self/primary/")

    /** "primary" dan "external_primary" (nama volume MediaStore) dianggap satu: [PRIMARY]; selain itu huruf kecil. */
    fun normalizeVolume(raw: String?): String? {
        val v = raw?.trim()?.lowercase().orEmpty()
        if (v.isEmpty()) return null
        return if (v == "external_primary" || v == PRIMARY) PRIMARY else v
    }

    /**
     * Bakukan path relatif: huruf kecil, pemisah `/` (juga `\`), segmen kosong dan `.` dibuang, selalu diakhiri `/`
     * (kecuali kosong = akar volume). Null bila memuat `..` (tidak boleh keluar dari volume).
     */
    fun normalizePath(raw: String?): String? {
        if (raw == null) return null
        val segments = raw.lowercase().replace('\\', '/').split('/')
            .map { it.trim() }
            .filter { it.isNotEmpty() && it != "." }
        if (segments.any { it == ".." }) return null
        return if (segments.isEmpty()) "" else segments.joinToString("/") + "/"
    }

    /** Null bila volume kosong, path tidak sah, atau nama file kosong atau memuat pemisah. */
    fun build(volume: String?, relativePath: String?, displayName: String?): String? {
        val vol = normalizeVolume(volume) ?: return null
        val path = normalizePath(relativePath) ?: return null
        val name = displayName?.trim()?.lowercase().orEmpty()
        if (name.isEmpty() || '/' in name || '\\' in name) return null
        return "$vol|$path$name"
    }

    /**
     * Dari document ID SAF milik penyedia penyimpanan eksternal, bentuk `<volume>:<path/file>`
     * (contoh `primary:Music/Rock/a.mp3`, `1A2B-3C4D:Movies/v.mp4`). Penyedia lain (Downloads, cloud, USB OTG)
     * atau ID khusus (`home:`, `raw:`, `msf:`) -> null.
     */
    fun fromSafDocumentId(authority: String?, documentId: String?): String? =
        locationFromSafDocumentId(authority, documentId)?.key

    /** Lokasi file terurai. [volume] dan [relativePath] sudah dibakukan; [displayName] tetap huruf asli. */
    data class Location(val volume: String, val relativePath: String, val displayName: String) {
        val key: String get() = "$volume|$relativePath${displayName.lowercase()}"
    }

    fun locationFromSafDocumentId(authority: String?, documentId: String?): Location? {
        if (authority != EXTERNAL_STORAGE_AUTHORITY || documentId == null) return null
        val colon = documentId.indexOf(':')
        if (colon <= 0) return null
        val volumeRaw = documentId.substring(0, colon)
        if (volumeRaw.lowercase() in NON_VOLUME_IDS) return null
        val rest = documentId.substring(colon + 1)
        val slash = rest.lastIndexOf('/')
        val dir = if (slash >= 0) rest.substring(0, slash) else ""
        val name = if (slash >= 0) rest.substring(slash + 1) else rest
        // Validasi lewat build(): menolak ".." dan nama kosong.
        if (build(volumeRaw, dir, name) == null) return null
        return Location(normalizeVolume(volumeRaw)!!, normalizePath(dir)!!, name.trim())
    }

    /**
     * Dari URI dokumen SAF teks, mis. `content://com.android.externalstorage.documents/tree/primary%3AMusic/document/primary%3AMusic%2Fa.mp3`.
     * Dipakai backfill migrasi dan pemindai (tanpa `android.net.Uri` supaya dapat diuji di JVM). URI lain -> null.
     */
    fun locationFromSafUri(uri: String?): Location? {
        if (uri != null && uri.startsWith(FILE_SCHEME)) return locationFromFileUri(uri)
        if (uri == null || !uri.startsWith("content://")) return null
        val rest = uri.removePrefix("content://")
        val slash = rest.indexOf('/')
        if (slash <= 0) return null
        val authority = rest.substring(0, slash)
        val marker = "/document/"
        val at = rest.indexOf(marker)
        if (at < 0) return null
        val encoded = rest.substring(at + marker.length).substringBefore('?').substringBefore('#')
        val docId = try {
            java.net.URLDecoder.decode(encoded.replace("+", "%2B"), "UTF-8")
        } catch (e: IllegalArgumentException) {
            return null
        }
        return locationFromSafDocumentId(authority, docId)
    }

    /** Pisahkan `<volume>:<path>` dokumen SAF menjadi (volume, path folder) tanpa nama file; null bila tidak dikenal. */
    fun splitSafDirectoryId(authority: String?, directoryId: String?): Pair<String, String>? {
        if (authority != EXTERNAL_STORAGE_AUTHORITY || directoryId == null) return null
        val colon = directoryId.indexOf(':')
        if (colon <= 0) return null
        val volume = normalizeVolume(directoryId.substring(0, colon)) ?: return null
        if (volume in NON_VOLUME_IDS) return null
        val path = normalizePath(directoryId.substring(colon + 1)) ?: return null
        return volume to path
    }

    /**
     * Dari URI pohon SAF folder pilihan pengguna, mis. `content://com.android.externalstorage.documents/tree/primary%3AMusic`
     * (boleh diikuti `/document/...`). Hasil: (volume, path folder) dibakukan. Penyedia lain atau ID khusus (`home:`) -> null.
     */
    fun locationFromSafTreeUri(uri: String?): Pair<String, String>? {
        if (uri != null && uri.startsWith(FILE_SCHEME)) return folderFromFileUri(uri)
        if (uri == null || !uri.startsWith("content://")) return null
        val rest = uri.removePrefix("content://")
        val slash = rest.indexOf('/')
        if (slash <= 0) return null
        val authority = rest.substring(0, slash)
        val marker = "/tree/"
        val at = rest.indexOf(marker)
        if (at < 0) return null
        val encoded = rest.substring(at + marker.length).substringBefore('/').substringBefore('?')
        val id = try {
            java.net.URLDecoder.decode(encoded.replace("+", "%2B"), "UTF-8")
        } catch (e: IllegalArgumentException) {
            return null
        }
        return splitSafDirectoryId(authority, id)
    }

    /**
     * Android 8-9 (API 26-28): kolom `DATA` MediaStore berisi path penuh. `/storage/emulated/0/Music/a.mp3` -> primary,
     * `/storage/1A2B-3C4D/Music/a.mp3` -> `1a2b-3c4d`. Profil pengguna lain (`/storage/emulated/10/`) dan path tak dikenal -> null.
     */
    fun fromLegacyDataPath(dataPath: String?): String? = locationFromLegacyDataPath(dataPath)?.key

    fun locationFromLegacyDataPath(dataPath: String?): Location? {
        if (dataPath == null) return null
        val path = dataPath.replace('\\', '/')
        for (prefix in LEGACY_PRIMARY_PREFIXES) {
            if (path.startsWith(prefix)) return fromVolumeAndFullRelative(PRIMARY, path.removePrefix(prefix))
        }
        if (path.startsWith("/storage/")) {
            val rest = path.removePrefix("/storage/")
            val slash = rest.indexOf('/')
            if (slash <= 0) return null
            val volume = rest.substring(0, slash)
            if (volume.lowercase() == "emulated" || volume.lowercase() == "self") return null
            return fromVolumeAndFullRelative(volume, rest.substring(slash + 1))
        }
        return null
    }

    private fun fromVolumeAndFullRelative(volume: String, relativeWithName: String): Location? {
        val slash = relativeWithName.lastIndexOf('/')
        val dir = if (slash >= 0) relativeWithName.substring(0, slash) else ""
        val name = if (slash >= 0) relativeWithName.substring(slash + 1) else relativeWithName
        if (build(volume, dir, name) == null) return null
        return Location(normalizeVolume(volume)!!, normalizePath(dir)!!, name.trim())
    }

    // ---- Folder/berkas berbasis jalur file (izin "Akses semua berkas"): URI `file:///storage/<volume>/<path>` ----

    const val FILE_SCHEME = "file://"

    private fun decodeFilePath(uri: String): String? = try {
        java.net.URLDecoder.decode(uri.removePrefix(FILE_SCHEME).substringBefore('?').substringBefore('#').replace("+", "%2B"), "UTF-8")
    } catch (e: IllegalArgumentException) { null }

    /** Lokasi file dari `file:///storage/<volume>/<path>/nama.ext` (atau `/storage/emulated/0/...`, `/sdcard/...`). Selain itu null. */
    fun locationFromFileUri(uri: String?): Location? {
        if (uri == null || !uri.startsWith(FILE_SCHEME)) return null
        return locationFromLegacyDataPath(decodeFilePath(uri))
    }

    /** (volume, path folder) dibakukan dari `file:///storage/<volume>[/<path>]` -- folder akar yang dipilih lewat penjelajah berkas. */
    fun folderFromFileUri(uri: String?): Pair<String, String>? {
        if (uri == null || !uri.startsWith(FILE_SCHEME)) return null
        val path = decodeFilePath(uri)?.replace('\\', '/')?.trimEnd('/') ?: return null
        for (prefix in LEGACY_PRIMARY_PREFIXES) {
            val bare = prefix.trimEnd('/')
            if (path == bare) return PRIMARY to ""
            if (path.startsWith(prefix)) return PRIMARY to (normalizePath(path.removePrefix(prefix)) ?: return null)
        }
        if (!path.startsWith("/storage/")) return null
        val rest = path.removePrefix("/storage/")
        val slash = rest.indexOf('/')
        val volumeRaw = if (slash < 0) rest else rest.substring(0, slash)
        if (volumeRaw.isEmpty() || volumeRaw.lowercase() == "emulated" || volumeRaw.lowercase() == "self") return null
        val dir = if (slash < 0) "" else rest.substring(slash + 1)
        return (normalizeVolume(volumeRaw) ?: return null) to (normalizePath(dir) ?: return null)
    }

    private val NON_VOLUME_IDS = setOf("home", "raw", "msf", "downloads", "document", "image", "video", "audio")
}
