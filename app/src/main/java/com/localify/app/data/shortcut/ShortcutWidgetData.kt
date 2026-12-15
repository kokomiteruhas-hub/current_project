package com.localify.app.data.shortcut

import android.content.Context
import com.localify.app.data.local.dao.FolderDao
import com.localify.app.data.local.dao.PlaylistDao
import com.localify.app.data.local.dao.VideoPlaylistDao
import com.localify.app.domain.shortcut.ShortcutLinks
import com.localify.app.domain.shortcut.ShortcutTarget
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** Satu item Widget Shortcut yang sudah diselesaikan dari data terkini: nama dan artwork selalu diambil saat ditampilkan (tidak disalin), jadi otomatis sinkron. */
class WidgetItem(val target: ShortcutTarget, val label: String, val artworkPath: String?, val isFolder: Boolean)

/** Menyelesaikan tujuan menjadi nama/artwork terkini; tujuan yang sumbernya sudah dihapus tidak dikembalikan (dilaporkan lewat [missing]). */
@Singleton
class ShortcutWidgetData @Inject constructor(
    @ApplicationContext private val context: Context,
    private val folderDao: FolderDao,
    private val playlistDao: PlaylistDao,
    private val videoPlaylistDao: VideoPlaylistDao
) {
    class Result(val items: List<WidgetItem>, val missing: List<ShortcutTarget>)

    suspend fun resolve(targets: List<ShortcutTarget>): Result {
        val items = ArrayList<WidgetItem>(); val missing = ArrayList<ShortcutTarget>()
        for (t in targets) {
            val item: WidgetItem? = when (t) {
                is ShortcutTarget.Folder -> folderDao.getById(t.id)?.let { WidgetItem(t, ShortcutLinks.cleanLabel(it.displayName), null, true) }
                is ShortcutTarget.Playlist -> playlistDao.observeRow(t.id).first()?.let { WidgetItem(t, ShortcutLinks.cleanLabel(it.name), it.artworkPath, false) }
                is ShortcutTarget.VideoPlaylist -> videoPlaylistDao.getPlaylist(t.id)?.let { p ->
                    val art = p.coverPath?.takeIf { File(it).exists() }
                        ?: videoPlaylistDao.getItems(t.id).firstNotNullOfOrNull { File(context.cacheDir, "video_thumbs/${it.videoId}.jpg").takeIf { f -> f.exists() }?.absolutePath }
                    WidgetItem(t, ShortcutLinks.cleanLabel(p.name), art, false)
                }
                is ShortcutTarget.MediaFolder -> WidgetItem(t, ShortcutLinks.cleanLabel(ShortcutLinks.mediaFolderLabel(t.volume, t.path)), null, true) // berbasis lokasi: tidak ada baris untuk dilacak
            }
            if (item != null) items += item else missing += t
        }
        return Result(items, missing)
    }
}
