package com.localify.app.feature.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localify.app.core.design.components.TrackAction
import com.localify.app.core.design.components.TrackRow
import com.localify.app.domain.model.Track
import com.localify.app.navigation.LocalAppNavigator

/**
 * Menu ⋮ standar sebuah lagu (dipakai baris daftar dan kartu grid, satu sumber): antrean, playlist, radio, album/artis, favorit, detail, bagikan,
 * ganti nama, dan hapus ke Sampah (lewat sistem berkas yang sudah ada). [extraActions] menambah entri khusus layar (mis. "Hapus dari playlist",
 * yang berbeda dari "Hapus ke Sampah": hanya melepas dari playlist, berkas tidak disentuh). Dialog pilih playlist dan detail dipasang di sini.
 */
@Composable
fun TrackMenu(
    track: Track,
    favoriteIds: Set<String>,
    actions: TrackActionsViewModel,
    extraActions: List<TrackAction> = emptyList(),
    content: @Composable (menu: List<TrackAction>, favorite: Boolean) -> Unit
) {
    val navigator = LocalAppNavigator.current
    val fileActions = com.localify.app.feature.files.LocalFileActions.current
    val context = androidx.compose.ui.platform.LocalContext.current
    var showPicker by remember { mutableStateOf(false) }
    var showDetail by remember { mutableStateOf(false) }
    val favorite = track.id in favoriteIds

    val menu = buildList {
        add(TrackAction("Tambah ke antrean") { actions.addToQueue(track) })
        add(TrackAction("Tambah ke playlist") { showPicker = true })
        add(TrackAction(if (favorite) "Hapus dari favorit" else "Tambah ke favorit") { actions.setFavorite(track.id, !favorite) })
        add(TrackAction("Mulai radio") { actions.startRadio(track) })
        track.albumId?.let { id -> add(TrackAction("Buka album") { navigator.openAlbum(id) }) }
        track.artistId?.let { id -> add(TrackAction("Buka artis") { navigator.openArtist(id) }) }
        add(TrackAction("Edit Tags") { navigator.openTagEditor(track.id) })
        add(TrackAction("Detail") { showDetail = true })
        add(TrackAction("Bagikan") { MediaShare.share(context, track.uri, track.mimeType ?: "audio/*") })
        add(TrackAction("Ganti nama") { fileActions.rename(com.localify.app.domain.files.MediaFileKind.AUDIO, track.id) })
        add(TrackAction("Hapus ke Sampah") { fileActions.trash(com.localify.app.domain.files.MediaFileKind.AUDIO, listOf(track.id)) })
        addAll(extraActions)
    }

    content(menu, favorite)

    if (showPicker) {
        val playlists by actions.userPlaylists.collectAsStateWithLifecycle()
        AddToPlaylistDialog(
            playlists = playlists,
            onPick = { actions.addToPlaylist(it, track.id); showPicker = false },
            onCreate = { actions.createPlaylistAndAdd(it, track.id); showPicker = false },
            onDismiss = { showPicker = false }
        )
    }
    if (showDetail) TrackPropertiesDialog(track) { showDetail = false }
}

/**
 * Baris lagu standar aplikasi: klik memutar, ikon favorit, dan menu ⋮ ([TrackMenu]).
 * [extraActions] menambah entri menu khusus layar (mis. "Hapus dari playlist").
 */
@Composable
fun TrackListItem(
    track: Track,
    favoriteIds: Set<String>,
    actions: TrackActionsViewModel,
    onPlay: () -> Unit,
    modifier: Modifier = Modifier,
    extraActions: List<TrackAction> = emptyList()
) {
    TrackMenu(track, favoriteIds, actions, extraActions) { menu, favorite ->
        TrackRow(
            track = track,
            modifier = modifier,
            isFavorite = favorite,
            onToggleFavorite = { actions.setFavorite(track.id, !favorite) },
            actions = menu,
            onClick = onPlay
        )
    }
}
