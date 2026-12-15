package com.localify.app.domain.video

/**
 * Video di folder musik juga ditampilkan di daftar lagu (hanya nama file, seperti lagu lain) tetapi tetap diputar
 * sebagai video. Folder dianggap folder musik bila SALAH SATU segmen path-nya mengandung kata "music"
 * (Music, music 1, My Music B, Download/Music/Klip, ...), huruf besar-kecil diabaikan. "Musik" (bahasa Indonesia) tidak dihitung.
 */
object VideoMusicFolders {
    fun isMusicFolder(relativePath: String?): Boolean =
        !relativePath.isNullOrBlank() && relativePath.split('/', '\\').any { it.contains("music", ignoreCase = true) }
}
