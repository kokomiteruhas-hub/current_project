package com.localify.app.domain.shortcut

/**
 * Tujuan shortcut Home Screen. Identitas selalu ID unik (bukan nama): folder musik, playlist lagu, dan playlist video memakai id baris;
 * folder tab Media (tanpa id baris) memakai pasangan volume + jalur relatif yang dibakukan. Murni (tanpa Android) agar bisa diuji di JVM.
 */
sealed class ShortcutTarget {
    data class Folder(val id: Long) : ShortcutTarget()
    data class Playlist(val id: Long) : ShortcutTarget()
    data class VideoPlaylist(val id: Long) : ShortcutTarget()
    data class MediaFolder(val volume: String, val path: String) : ShortcutTarget()
}

object ShortcutLinks {
    const val ACTION = "com.localify.app.action.OPEN_SHORTCUT"
    const val EXTRA_KIND = "sc_kind"
    const val EXTRA_ID = "sc_id"
    const val EXTRA_VOLUME = "sc_volume"
    const val EXTRA_PATH = "sc_path"

    private const val K_FOLDER = "folder"
    private const val K_PLAYLIST = "playlist"
    private const val K_VPLAYLIST = "vplaylist"
    private const val K_MEDIA = "mfolder"

    fun kindOf(t: ShortcutTarget): String = when (t) {
        is ShortcutTarget.Folder -> K_FOLDER
        is ShortcutTarget.Playlist -> K_PLAYLIST
        is ShortcutTarget.VideoPlaylist -> K_VPLAYLIST
        is ShortcutTarget.MediaFolder -> K_MEDIA
    }

    /** ID shortcut di Android: stabil per tujuan, sehingga permintaan ulang untuk tujuan yang sama memperbarui shortcut yang ada dan tidak menggandakan. */
    fun shortcutId(t: ShortcutTarget): String = when (t) {
        is ShortcutTarget.Folder -> "$K_FOLDER:${t.id}"
        is ShortcutTarget.Playlist -> "$K_PLAYLIST:${t.id}"
        is ShortcutTarget.VideoPlaylist -> "$K_VPLAYLIST:${t.id}"
        is ShortcutTarget.MediaFolder -> "$K_MEDIA:${t.volume}|${t.path}"
    }

    /** Kebalikan [shortcutId]: id teks -> tujuan; null bila tidak valid. Dipakai penyimpanan daftar Widget Shortcut. */
    fun fromShortcutId(id: String): ShortcutTarget? {
        val i = id.indexOf(':')
        if (i <= 0) return null
        val kind = id.substring(0, i); val rest = id.substring(i + 1)
        return when (kind) {
            K_MEDIA -> rest.indexOf('|').takeIf { it > 0 }?.let { j -> ShortcutTarget.MediaFolder(rest.substring(0, j), rest.substring(j + 1)) }
            else -> parse(ACTION, kind, rest, null, null)
        }
    }

    /** True bila [id] dibuat oleh aplikasi ini (awalan dikenal): shortcut lain tidak pernah disentuh. */
    fun isOurs(id: String): Boolean = listOf(K_FOLDER, K_PLAYLIST, K_VPLAYLIST, K_MEDIA).any { id.startsWith("$it:") }

    /** Mengurai extra intent; null bila aksi/jenis/id tidak valid (intent asing diabaikan). */
    fun parse(action: String?, kind: String?, id: String?, volume: String?, path: String?): ShortcutTarget? {
        if (action != ACTION) return null
        return when (kind) {
            K_FOLDER -> id?.toLongOrNull()?.takeIf { it > 0 }?.let { ShortcutTarget.Folder(it) }
            K_PLAYLIST -> id?.toLongOrNull()?.takeIf { it > 0 }?.let { ShortcutTarget.Playlist(it) }
            K_VPLAYLIST -> id?.toLongOrNull()?.takeIf { it > 0 }?.let { ShortcutTarget.VideoPlaylist(it) }
            K_MEDIA -> if (!volume.isNullOrEmpty() && path != null) ShortcutTarget.MediaFolder(volume, path) else null
            else -> null
        }
    }

    /** Nama folder tab Media: segmen terakhir jalur; bila akar volume, nama volume. */
    fun mediaFolderLabel(volume: String, path: String): String =
        path.trim('/').substringAfterLast('/').ifBlank { volume }

    /** Label yang dianjurkan launcher: ringkas, tanpa spasi tepi. */
    fun cleanLabel(name: String): String = name.trim().ifEmpty { "Localify" }.take(40)
}
