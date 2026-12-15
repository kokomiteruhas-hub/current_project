package com.localify.app.feature.library

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.filled.MusicNote
import com.localify.app.domain.video.VideoViewMode
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Movie
import com.localify.app.core.design.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localify.app.core.design.Sizes
import com.localify.app.core.design.Spacing
import com.localify.app.core.design.components.MediaCard
import com.localify.app.core.design.components.OverflowMenu
import com.localify.app.core.design.components.TrackAction
import com.localify.app.domain.files.MediaFileKind
import com.localify.app.domain.library.MediaEntry
import com.localify.app.domain.library.MediaKind
import com.localify.app.domain.model.SongPlayStat
import com.localify.app.domain.model.Track
import com.localify.app.domain.repository.VideoItem
import com.localify.app.feature.common.MediaShare
import com.localify.app.feature.common.TrackActionsViewModel
import com.localify.app.feature.common.TrackListItem
import com.localify.app.feature.common.TrackMenu
import com.localify.app.feature.common.formatDurationMs
import com.localify.app.feature.common.formatFileSize
import com.localify.app.feature.video.MixedRef
import com.localify.app.feature.video.VideoLibraryViewModel
import com.localify.app.feature.video.VideoPlayerViewModel
import kotlinx.coroutines.launch

/** Lagu -> baris netral untuk urut/filter (kunci "s:id"). */
fun Track.toEntry(stat: SongPlayStat?, favorite: Boolean) = MediaEntry(
    key = "s:$id", kind = MediaKind.AUDIO, title = title, artist = artist, album = album, year = year, dateAdded = dateAdded, lastModified = lastModified,
    durationMs = durationMs, sizeBytes = sizeBytes, plays = stat?.plays ?: 0, lastPlayedAt = stat?.lastPlayedAt ?: 0L, mimeType = mimeType, favorite = favorite
)

/** Video -> baris netral (kunci "v:id"). */
fun VideoItem.toEntry() = MediaEntry(
    key = "v:$id", kind = MediaKind.VIDEO, title = title, dateAdded = dateAdded, lastModified = lastModified, durationMs = durationMs,
    sizeBytes = sizeBytes, plays = playCount, lastPlayedAt = lastPlayedAt, mimeType = mimeType, height = height
)

/** Baris folder pada penelusuran tab Media: jumlah audio dan video di seluruh cabangnya. */
class MediaFolderRow(val volume: String, val path: String, val name: String, val audio: Int, val video: Int, val sizeBytes: Long = 0L)

/** Sumber data baris: lagu dan video menurut kuncinya (satu kunci tidak pernah dobel). */
class MediaSource(val tracks: Map<String, Track>, val videos: Map<String, VideoItem>)

private fun VideoItem.subtitleLine() = listOf("Video", formatDurationMs(durationMs), formatFileSize(sizeBytes)).joinToString(" • ")

/**
 * Daftar/grid media campuran (lagu dan video) untuk tab Songs dan Media, satu implementasi. Lagu memakai [TrackListItem]/[TrackMenu] (menu standar),
 * video memakai menu ⋮ yang sama jenisnya (putar, detail, bagikan, ganti nama, hapus ke Sampah lewat sistem berkas yang ada). Memutar: bila daftar
 * hanya berisi lagu, antrean biasa; bila ada video, antrean campur sesuai urutan tampilan.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MediaEntryList(
    entries: List<MediaEntry>,
    source: MediaSource,
    density: VideoViewMode,
    scrollKey: String,
    /** true = baris Rincian seragam dengan tab Video (gambar 80x45, judul dan keterangan) untuk lagu, video, dan folder; false = baris lagu standar. */
    unifiedRows: Boolean = false,
    favoriteIds: Set<String>,
    actions: TrackActionsViewModel,
    header: (@Composable () -> Unit)? = null,
    folders: List<MediaFolderRow> = emptyList(),
    onOpenFolder: (MediaFolderRow) -> Unit = {},
    folderMenu: (MediaFolderRow) -> List<TrackAction> = { emptyList() },
    videoViewModel: VideoLibraryViewModel = hiltViewModel(),
    playerViewModel: VideoPlayerViewModel = hiltViewModel(),
    /** Asal sesi pemutaran (folder yang sedang dilihat) untuk overlay rekomendasi video; bawaan = tanpa sumber. */
    playSource: com.localify.app.domain.video.VideoPlaySource = com.localify.app.domain.video.VideoPlaySource.None
) {
    var detailVideo by remember { mutableStateOf<VideoItem?>(null) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val fileActions = com.localify.app.feature.files.LocalFileActions.current
    // Antrean pemutaran disusun SAAT DIKETUK (bukan tiap daftar berubah): ribuan objek MixedRef tidak perlu dibuat untuk baris yang tak pernah diketuk.
    fun playAt(entry: MediaEntry) {
        val hasVideos = entries.any { it.kind == MediaKind.VIDEO }
        val mixedRefs = entries.mapNotNull { e ->
            when (e.kind) {
                MediaKind.AUDIO -> source.tracks[e.key]?.let { MixedRef.Song(it) as MixedRef }
                MediaKind.VIDEO -> source.videos[e.key]?.let { MixedRef.VideoRef(it) as MixedRef }
            }
        }
        val trackList = entries.mapNotNull { source.tracks[it.key] }
        if (entry.kind == MediaKind.AUDIO) {
            val t = source.tracks[entry.key] ?: return
            if (hasVideos) playerViewModel.playMixed(mixedRefs, mixedRefs.indexOfFirst { it is MixedRef.Song && it.track.id == t.id }.coerceAtLeast(0), playSource)
            else actions.play(trackList, trackList.indexOfFirst { it.id == t.id }.coerceAtLeast(0))
        } else {
            val v = source.videos[entry.key] ?: return
            if (!v.playable) detailVideo = v
            else playerViewModel.playMixed(mixedRefs, mixedRefs.indexOfFirst { it is MixedRef.VideoRef && it.video.id == v.id }.coerceAtLeast(0), playSource)
        }
    }


    fun videoMenu(v: VideoItem): List<TrackAction> = listOf(
        TrackAction("Putar") { playAt(v.toEntry()) },
        TrackAction("Detail") { detailVideo = v },
        TrackAction("Bagikan") { scope.launch { videoViewModel.videoUri(v.id)?.let { MediaShare.share(context, it, v.mimeType ?: "video/*") } } },
        TrackAction("Ganti nama") { fileActions.rename(MediaFileKind.VIDEO, v.id) },
        TrackAction("Hapus ke Sampah") { fileActions.trash(MediaFileKind.VIDEO, listOf(v.id)) }
    )

    // Tombol Kembali immersive menimpa daftar (overlay): beri ruang di akhir daftar supaya item terakhir tetap terjangkau.
    val endPad = if (com.localify.app.core.window.rememberImmersiveHidden()) com.localify.app.core.window.ImmersiveBackSpace else 0.dp
    when {
        // Ikon besar/sedang/kecil: kisi dengan jumlah kolom tetap (sama dengan tab Video); folder dan media sebagai ubin 16:9.
        density.isGrid -> LazyVerticalGrid(
            state = com.localify.app.core.design.rememberRestoredGridState(scrollKey),
            columns = GridCells.Fixed(density.columns), modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(start = Spacing.md, top = Spacing.md, end = Spacing.md, bottom = Spacing.md + endPad),
            horizontalArrangement = Arrangement.spacedBy(Spacing.md), verticalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            header?.let { item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) { it() } }
            items(folders, key = { "f:" + it.volume + "|" + it.path }) { fd ->
                MediaTile(
                    title = fd.name, subtitle = fd.summary(), small = density == VideoViewMode.SMALL, menu = folderMenu(fd), onClick = { onOpenFolder(fd) },
                    art = { m -> FolderArt(m) }
                )
            }
            items(entries, key = { it.key }) { e ->
                if (e.kind == MediaKind.AUDIO) {
                    val t = source.tracks[e.key] ?: return@items
                    TrackMenu(t, favoriteIds, actions) { menu, _ ->
                        MediaTile(
                            title = t.title, subtitle = t.artist.orEmpty(), small = density == VideoViewMode.SMALL, menu = menu, onClick = { playAt(e) },
                            art = { m -> com.localify.app.core.design.components.ArtworkImage(t.artworkPath, m, Icons.Default.MusicNote, MaterialTheme.shapes.small) }
                        )
                    }
                } else {
                    val v = source.videos[e.key] ?: return@items
                    MediaTile(
                        title = v.title, subtitle = v.subtitleLine(), small = density == VideoViewMode.SMALL, menu = videoMenu(v), onClick = { playAt(e) },
                        onLongClick = { detailVideo = v }, art = { m -> com.localify.app.feature.video.VideoThumbnail(v, videoViewModel, m.clip(MaterialTheme.shapes.small)) }
                    )
                }
            }
        }
        // Daftar: baris padat satu garis (ikon jenis, judul, durasi, menu) seperti tab Video.
        density == VideoViewMode.LIST -> LazyColumn(Modifier.fillMaxSize(), state = com.localify.app.core.design.rememberRestoredListState(scrollKey), contentPadding = PaddingValues(bottom = endPad)) {
            header?.let { item { it() } }
            items(folders, key = { "f:" + it.volume + "|" + it.path }) { fd ->
                CompactLine(Icons.Default.Folder, fd.name, fd.summary(), folderMenu(fd), tintMuted = true) { onOpenFolder(fd) }
            }
            items(entries, key = { it.key }) { e ->
                if (e.kind == MediaKind.AUDIO) {
                    val t = source.tracks[e.key] ?: return@items
                    TrackMenu(t, favoriteIds, actions) { menu, _ -> CompactLine(Icons.Default.MusicNote, t.title, formatDurationMs(t.durationMs), menu) { playAt(e) } }
                } else {
                    val v = source.videos[e.key] ?: return@items
                    CompactLine(Icons.Default.Movie, v.title, formatDurationMs(v.durationMs), videoMenu(v), onLongClick = { detailVideo = v }) { playAt(e) }
                }
            }
        }
        // Rincian: sama dengan tab Video (gambar 80x45, judul bodyLarge, keterangan bodySmall); bila [unifiedRows] lagu memakai bentuk yang sama, selain itu baris lagu standar.
        else -> LazyColumn(Modifier.fillMaxSize(), state = com.localify.app.core.design.rememberRestoredListState(scrollKey), contentPadding = PaddingValues(bottom = endPad)) {
            header?.let { item { it() } }
            items(folders, key = { "f:" + it.volume + "|" + it.path }) { fd -> MediaFolderListRow(fd, folderMenu(fd)) { onOpenFolder(fd) } }
            items(entries, key = { it.key }) { e ->
                if (e.kind == MediaKind.AUDIO) {
                    val t = source.tracks[e.key] ?: return@items
                    if (unifiedRows) TrackMenu(t, favoriteIds, actions) { menu, _ ->
                        MediaDetailsRow(
                            title = t.title, subtitle = listOfNotNull(t.artist, formatDurationMs(t.durationMs)).joinToString(" • "), menu = menu, onClick = { playAt(e) },
                            thumb = { m -> com.localify.app.core.design.components.ArtworkImage(t.artworkPath, m, Icons.Default.MusicNote, MaterialTheme.shapes.small) }
                        )
                    } else TrackListItem(t, favoriteIds, actions, onPlay = { playAt(e) })
                } else {
                    val v = source.videos[e.key] ?: return@items
                    MediaDetailsRow(
                        title = v.title, subtitle = v.subtitleLine(), menu = videoMenu(v), onClick = { playAt(e) }, onLongClick = { detailVideo = v },
                        thumb = { m -> com.localify.app.feature.video.VideoThumbnail(v, videoViewModel, m.clip(MaterialTheme.shapes.small)) }
                    )
                }
            }
        }
    }
    com.localify.app.feature.video.VideoDetailHost(detailVideo, { detailVideo = null }, videoViewModel)
}

/** Satu baris folder: ikon folder, nama, dan penanda jenis isi (jumlah audio dan video) agar jenis media jelas sebelum dibuka. */
/** Satu baris folder: ukuran dan susunan sama dengan baris folder tab Video (ubin abu-abu 80x45), ditambah jumlah audio/video dan ukuran total. */
@Composable
fun MediaFolderListRow(folder: MediaFolderRow, menu: List<TrackAction> = emptyList(), onClick: () -> Unit) {
    MediaDetailsRow(
        title = folder.name,
        subtitle = "Folder · " + folder.summary() + if (folder.sizeBytes > 0) " · " + formatFileSize(folder.sizeBytes) else "",
        menu = menu, onClick = onClick, thumb = { m -> FolderArt(m) }
    )
}

/** Baris Rincian seragam dengan tab Video: gambar 80x45 dp, judul (maks. 2 baris) dan keterangan, menu ⋮ di ujung; padding sama dengan DetailsRow tab Video. */
@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun MediaDetailsRow(
    title: String, subtitle: String, menu: List<TrackAction>, onClick: () -> Unit, onLongClick: () -> Unit = {}, thumb: @Composable (Modifier) -> Unit
) {
    androidx.compose.foundation.layout.Row(
        Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = onLongClick).padding(horizontal = Spacing.md, vertical = Spacing.sm),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)
    ) {
        thumb(Modifier.size(width = 80.dp, height = 45.dp).clip(MaterialTheme.shapes.small))
        androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
            Text(title, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (menu.isNotEmpty()) OverflowMenu(menu)
    }
}

private fun MediaFolderRow.summary() =
    listOfNotNull(audio.takeIf { it > 0 }?.let { "$it audio" }, video.takeIf { it > 0 }?.let { "$it video" }).joinToString(", ")

/** Ubin folder abu-abu (sama dengan tab Video): bidang surfaceVariant dan ikon folder keabuan. */
@Composable
private fun FolderArt(modifier: Modifier) {
    androidx.compose.foundation.layout.Box(modifier.clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = androidx.compose.ui.Alignment.Center) {
        androidx.compose.material3.Icon(Icons.Default.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Ubin kisi: gambar 16:9 dengan menu ⋮ di pojok, lalu judul dan (bila bukan Ikon kecil) keterangan. */
@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun MediaTile(
    title: String, subtitle: String, small: Boolean, menu: List<TrackAction>, onClick: () -> Unit,
    onLongClick: () -> Unit = {}, art: @Composable (Modifier) -> Unit
) {
    androidx.compose.foundation.layout.Column(Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        androidx.compose.foundation.layout.Box {
            art(Modifier.fillMaxWidth().androidx_aspect())
            if (menu.isNotEmpty()) OverflowMenu(
                menu, Modifier.align(androidx.compose.ui.Alignment.TopEnd).padding(2.dp).clip(androidx.compose.foundation.shape.CircleShape).background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.45f))
            )
        }
        Text(title, maxLines = if (small) 1 else 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, style = if (small) MaterialTheme.typography.labelMedium else MaterialTheme.typography.bodyMedium)
        if (!small && subtitle.isNotEmpty()) Text(subtitle, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun Modifier.androidx_aspect(): Modifier = this.aspectRatio(16f / 9f)

/** Baris padat satu garis: ikon jenis, judul, keterangan singkat, dan menu ⋮ (mode Daftar). */
@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun CompactLine(
    icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, trailing: String, menu: List<TrackAction>, tintMuted: Boolean = false,
    onLongClick: () -> Unit = {}, onClick: () -> Unit
) {
    androidx.compose.foundation.layout.Row(
        Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = onLongClick).padding(start = Spacing.md, top = 2.dp, bottom = 2.dp, end = Spacing.xs),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)
    ) {
        androidx.compose.material3.Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(title, Modifier.weight(1f), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
        if (trailing.isNotEmpty()) Text(trailing, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (menu.isNotEmpty()) OverflowMenu(menu)
    }
}
