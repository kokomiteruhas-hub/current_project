package com.localify.app.domain.home

import com.localify.app.domain.scanner.CanonicalKey
import com.localify.app.domain.video.VideoTree

/**
 * Aturan folder untuk rekomendasi header: sebuah folder yang TIDAK diizinkan menyembunyikan semua isinya dari rekomendasi,
 * termasuk seluruh subfolder (hierarki). Murni (tanpa Android) agar mudah diuji.
 *
 * Kunci disimpan sebagai teks di app_settings (tanpa migrasi Room):
 * - lagu: "m|<idFolderMusik>" (folder musik yang ditambahkan, tampil di Your Library > Folders);
 * - video: "v|<volume>|<path/>" (folder di pohon Your Library > Video; path kosong = seluruh volume).
 */
object FeaturedFolderRules {
    fun musicKey(folderId: Long): String = "m|$folderId"

    fun videoKey(volume: String, path: String): String = "v|$volume|${CanonicalKey.normalizePath(path) ?: ""}"

    /** Kunci folder video dari lokasi sebuah video (volume + path relatif, sama seperti pohon video). */
    fun videoKeyOf(volume: String?, relativePath: String?): String {
        val (vol, path) = VideoTree.locationOf(volume, relativePath)
        return videoKey(vol, path)
    }

    fun isSongAllowed(blocked: Set<String>, folderId: Long?): Boolean = folderId == null || musicKey(folderId) !in blocked

    /** Diizinkan bila folder video itu sendiri maupun SALAH SATU induknya tidak diblokir. */
    fun isVideoAllowed(blocked: Set<String>, volume: String?, relativePath: String?): Boolean {
        if (blocked.isEmpty()) return true
        val (vol, path) = VideoTree.locationOf(volume, relativePath)
        if (videoKey(vol, "") in blocked) return false
        var acc = ""
        for (seg in path.split('/').filter { it.isNotEmpty() }) {
            acc += "$seg/"
            if (videoKey(vol, acc) in blocked) return false
        }
        return true
    }

    /** Folder video ([volume], [path]) itu sendiri diizinkan? (hanya melihat aturannya sendiri dan induknya). */
    fun isVideoFolderAllowed(blocked: Set<String>, volume: String, path: String): Boolean =
        isVideoAllowed(blocked, volume, if (volume == VideoTree.OTHER) null else path.ifEmpty { "/" })

    /** Apakah aturan yang menghalangi berasal dari folder INDUK (bukan folder ini sendiri)? Untuk keterangan di UI. */
    fun blockedByParent(blocked: Set<String>, volume: String, path: String): Boolean {
        if (videoKey(volume, path) in blocked) return false
        val segs = (CanonicalKey.normalizePath(path) ?: "").split('/').filter { it.isNotEmpty() }
        if (videoKey(volume, "") in blocked && (segs.isNotEmpty())) return true
        var acc = ""
        for (seg in segs.dropLast(1)) {
            acc += "$seg/"
            if (videoKey(volume, acc) in blocked) return true
        }
        return false
    }

    fun encode(blocked: Set<String>): String = blocked.sorted().joinToString("\n")

    fun decode(text: String?): Set<String> = text.orEmpty().split('\n').map { it.trim() }.filter { it.isNotEmpty() }.toSet()

    fun with(blocked: Set<String>, key: String, allowed: Boolean): Set<String> = if (allowed) blocked - key else blocked + key
}
