package com.localify.app.feature.video

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import com.localify.app.core.design.components.TrackAction
import com.localify.app.domain.files.MediaFileKind
import com.localify.app.domain.repository.VideoItem
import com.localify.app.feature.common.MediaShare
import kotlinx.coroutines.launch

/**
 * Menu ⋮ standar sebuah video (satu sumber untuk tab Video dan tab Media): Putar, Detail, Bagikan, Ganti nama, dan Hapus ke Sampah. Ganti nama dan Hapus
 * memakai sistem berkas yang sudah ada ([com.localify.app.feature.files.LocalFileActions]; Sampah meminta persetujuan sistem dan tidak menghapus data playlist/riwayat).
 */
@Composable
fun rememberVideoMenu(video: VideoItem, viewModel: VideoLibraryViewModel, onPlay: () -> Unit, onDetail: () -> Unit): List<TrackAction> {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val fileActions = com.localify.app.feature.files.LocalFileActions.current
    val playlistUi = com.localify.app.feature.playlist.LocalVideoPlaylistUi.current
    return listOf(
        TrackAction("Putar", onPlay),
        TrackAction("Detail", onDetail),
    ) + listOfNotNull(
        playlistUi?.let { ui -> TrackAction(if (video.id in ui.favorites) "Hapus dari Favorit" else "Tambah ke Favorit") { ui.setFavorite(video.id, video.id !in ui.favorites) } },
        playlistUi?.let { ui -> TrackAction("Simpan ke playlist") { ui.addToPlaylist(listOf(video.id)) } }
    ) + listOf(
        TrackAction("Bagikan") { scope.launch { viewModel.videoUri(video.id)?.let { MediaShare.share(context, it, video.mimeType ?: "video/*") } } },
        TrackAction("Ganti nama") { fileActions.rename(MediaFileKind.VIDEO, video.id) },
        TrackAction("Hapus ke Sampah") { fileActions.trash(MediaFileKind.VIDEO, listOf(video.id)) }
    )
}

/**
 * Menu ⋮ sebuah folder: pintasan pemutaran isi folder dan pengaturan rekomendasi. [allowed] = isi folder boleh tampil di header rekomendasi Home
 * (aturan yang sama dengan dialog tekan-lama di tab Video; berlaku sampai subfolder). [onInfo] membuka dialog penjelasan.
 */
fun folderMenu(allowed: Boolean, onToggleAllowed: () -> Unit, onPlayAll: () -> Unit, onShuffle: () -> Unit, onInfo: () -> Unit, onShortcut: (() -> Unit)? = null, shortcutLabel: String = "Tambahkan ke Widget Shortcut"): List<TrackAction> = listOfNotNull(
    TrackAction("Putar semua", onPlayAll),
    TrackAction("Acak semua", onShuffle),
    TrackAction(if (allowed) "Sembunyikan dari rekomendasi" else "Tampilkan di rekomendasi", onToggleAllowed),
    TrackAction("Info rekomendasi", onInfo),
    onShortcut?.let { TrackAction(shortcutLabel, it) }
)
