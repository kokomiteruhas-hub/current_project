package com.localify.app.data.shortcut

import android.content.Context
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import com.localify.app.core.shortcut.HomeShortcuts
import com.localify.app.data.local.dao.FolderDao
import com.localify.app.data.local.dao.PlaylistDao
import com.localify.app.data.local.dao.VideoPlaylistDao
import com.localify.app.domain.shortcut.ShortcutLinks
import com.localify.app.domain.shortcut.ShortcutTarget
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Menyelaraskan pinned shortcut buatan aplikasi dengan data: nama shortcut mengikuti nama folder/playlist; tujuan yang dihapus membuat shortcut dinonaktifkan
 * (pesan "tidak tersedia" dari launcher, bukan shortcut rusak). Hanya shortcut berawalan milik aplikasi yang disentuh. Perilaku akhir bergantung launcher:
 * sebagian launcher menunda pembaruan label atau tetap menampilkan ikon shortcut yang dinonaktifkan.
 */
@Singleton
class ShortcutSync @Inject constructor(
    @ApplicationContext private val context: Context,
    private val folderDao: FolderDao,
    private val playlistDao: PlaylistDao,
    private val videoPlaylistDao: VideoPlaylistDao
) {
    private class Snapshot(val folders: Map<Long, String>, val playlists: Map<Long, String>, val videoPlaylists: Map<Long, String>, val art: Int = 0)

    @OptIn(ExperimentalCoroutinesApi::class, kotlinx.coroutines.FlowPreview::class)
    fun start(scope: CoroutineScope) {
        scope.launch {
            combine(folderDao.observeAll(), playlistDao.observeAll(), videoPlaylistDao.observePlaylists()) { f, p, v ->
                Snapshot(f.associate { it.id to it.displayName }, p.associate { it.id to it.name }, v.associate { it.id to it.name }, p.map { it.artworkPath }.hashCode() * 31 + v.map { it.coverPath }.hashCode())
            }.debounce(1_000).collect { runCatching { reconcile(it) } }
        }
    }

    private fun reconcile(s: Snapshot) {
        syncWidget(s)
        syncLegacyPinned(s)
    }

    /** Widget Shortcut: sumber yang sudah dihapus dikeluarkan dari daftar; lalu widget digambar ulang (nama dan artwork terkini diambil saat tampil). */
    private fun syncWidget(s: Snapshot) {
        ShortcutWidgetPrefs.init(context)
        val gone = ShortcutWidgetPrefs.items.value.filter {
            when (it) {
                is ShortcutTarget.Folder -> it.id !in s.folders
                is ShortcutTarget.Playlist -> it.id !in s.playlists
                is ShortcutTarget.VideoPlaylist -> it.id !in s.videoPlaylists
                is ShortcutTarget.MediaFolder -> false
            }
        }
        ShortcutWidgetPrefs.removeAll(context, gone) // menyegarkan widget bila ada yang dikeluarkan
        com.localify.app.widget.shortcuts.ShortcutsWidget.refresh(context)
    }

    /** Shortcut individual lama yang sudah ada di Home Screen: nama diperbarui dan yang tujuannya dihapus dinonaktifkan (tidak ada yang baru dibuat). */
    private fun syncLegacyPinned(s: Snapshot) {
        val pinned = ShortcutManagerCompat.getShortcuts(context, ShortcutManagerCompat.FLAG_MATCH_PINNED).filter { ShortcutLinks.isOurs(it.id) }
        if (pinned.isEmpty()) return
        val gone = ArrayList<String>()
        val updates = ArrayList<ShortcutInfoCompat>()
        for (sc in pinned) {
            val i = sc.intent
            val target = ShortcutLinks.parse(
                i.action, i.getStringExtra(ShortcutLinks.EXTRA_KIND), i.getStringExtra(ShortcutLinks.EXTRA_ID),
                i.getStringExtra(ShortcutLinks.EXTRA_VOLUME), i.getStringExtra(ShortcutLinks.EXTRA_PATH)
            ) ?: continue
            val name: String? = when (target) {
                is ShortcutTarget.Folder -> s.folders[target.id]
                is ShortcutTarget.Playlist -> s.playlists[target.id]
                is ShortcutTarget.VideoPlaylist -> s.videoPlaylists[target.id]
                is ShortcutTarget.MediaFolder -> continue // berbasis lokasi: tidak ada baris untuk dilacak
            }
            if (name == null) { if (sc.isEnabled) gone += sc.id; continue }
            val label = ShortcutLinks.cleanLabel(name)
            if (sc.shortLabel.toString() != label) {
                // Hanya label yang diganti; ikon dan tujuan shortcut yang ada dipertahankan.
                updates += ShortcutInfoCompat.Builder(context, sc.id).setShortLabel(label).setLongLabel(label).setIntent(HomeShortcuts.intentFor(context, target)).build()
            }
        }
        if (updates.isNotEmpty()) ShortcutManagerCompat.updateShortcuts(context, updates)
        if (gone.isNotEmpty()) ShortcutManagerCompat.disableShortcuts(context, gone, "Folder atau playlist ini sudah tidak tersedia.")
    }

    /** Apakah tujuan masih ada (dipakai sebelum membuka dari shortcut). Folder tab Media berbasis lokasi: dibuka apa adanya. */
    suspend fun exists(target: ShortcutTarget): Boolean = when (target) {
        is ShortcutTarget.Folder -> folderDao.getById(target.id) != null
        is ShortcutTarget.Playlist -> playlistDao.observeRow(target.id).first() != null
        is ShortcutTarget.VideoPlaylist -> videoPlaylistDao.getPlaylist(target.id) != null
        is ShortcutTarget.MediaFolder -> true
    }
}
