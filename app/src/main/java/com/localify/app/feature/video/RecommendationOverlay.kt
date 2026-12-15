package com.localify.app.feature.video

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localify.app.core.util.formatDuration
import com.localify.app.domain.video.RecoTab

/**
 * Overlay rekomendasi video (dibuka dengan swipe-up dari zona bawah layar penuh). Dirender DI ATAS video sebagai lapisan terpisah: tidak mengubah ukuran atau posisi kotak video.
 * [progress] (0..1) dibaca hanya di fase gambar (graphicsLayer), jadi menyeret tidak memicu recomposition tiap frame. Menutup overlay tidak menghentikan video.
 */
@Composable
internal fun BoxScope.RecommendationOverlay(
    progress: () -> Float,
    panelHeight: Dp,
    panelHeightPx: Float,
    videoViewModel: VideoPlayerViewModel,
    onDragBy: (dyPx: Float) -> Unit,
    onSettle: () -> Unit,
    onClose: () -> Unit,
    overlayViewModel: RecommendationOverlayViewModel = hiltViewModel(),
    libraryViewModel: VideoLibraryViewModel = hiltViewModel()
) {
    val visible by remember { derivedStateOf { progress() > 0.001f } }
    DisposableEffect(visible) { overlayViewModel.setActive(visible); onDispose { } }
    if (!visible) return
    BackHandler(enabled = true) { onClose() }
    val ui by overlayViewModel.ui.collectAsStateWithLifecycle()
    var tabIndex by remember { mutableIntStateOf(0) }
    val tabs = ui.tabs
    val safeIndex = tabIndex.coerceIn(0, (tabs.size - 1).coerceAtLeast(0))
    LaunchedEffect(tabs.size) { if (tabIndex >= tabs.size) tabIndex = 0 }

    val landscape = androidx.compose.ui.platform.LocalConfiguration.current.let { it.screenWidthDp > it.screenHeightDp }
    val cardWidth = if (landscape) 220.dp else 240.dp
    val panel = com.localify.app.core.window.overlayPanelColors()
    val white = panel.fg // isi panel: putih di tema gelap (tampilan lama), onSurface di tema terang

    // Latar tipis: video tetap terlihat; ketuk menutup; menyerap semua sentuhan sehingga gestur video di bawahnya tidak ikut bereaksi.
    Box(
        Modifier.fillMaxSize()
            .graphicsLayer { alpha = progress().coerceIn(0f, 1f) * 0.25f }
            .background(Color.Black)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onClose() }
    )
    // Panel translusen gaya YouTube: header "Video lainnya" + tombol tutup, tab horizontal, kartu video berjajar horizontal.
    Column(
        Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(panelHeight)
            .graphicsLayer { translationY = (1f - progress().coerceIn(0f, 1f)) * panelHeightPx }
            // Latar panel mengikuti Transparansi window Video Player (menu ⋮): pola yang sama dengan panel kecepatan dan A-B; hanya latar, bukan teks/thumbnail/tombol.
            .background(panel.bg)
            .pointerInput(Unit) { detectTapGestures { } } // panel tidak meneruskan ketukan ke video; TIDAK mengonsumsi gerak (konsumsi di Main pass membatalkan drag LazyRow di bawah touch slop)
            .navigationBarsPadding()
    ) {
        // Header: judul kiri, tutup (X) kanan; menyeret header ke bawah menutup (mengikuti jari).
        Row(
            Modifier.fillMaxWidth().pointerInput(Unit) {
                detectVerticalDragGestures(onDragEnd = onSettle, onDragCancel = onSettle) { change, dy -> change.consume(); onDragBy(dy) }
            }.padding(start = 20.dp, end = 8.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Video lainnya", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = white)
            IconButton(onClick = onClose) { Icon(Icons.Default.Close, contentDescription = "Tutup", tint = white) }
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            tabs.forEachIndexed { i, t ->
                val sel = i == safeIndex
                Text(
                    t.label, maxLines = 1, style = MaterialTheme.typography.labelLarge, color = if (sel) panel.bg.copy(alpha = 1f) else white,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(if (sel) white else white.copy(alpha = 0.16f)).clickable { tabIndex = i }.padding(horizontal = 16.dp, vertical = 10.dp)
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        val tab: RecoTab? = tabs.getOrNull(safeIndex)
        if (tab == null || tab.ids.isEmpty()) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Text(if (ui.loaded) "Belum ada video lain untuk ditampilkan." else "Memuat…", color = white.copy(alpha = 0.7f))
            }
        } else {
            // Kartu berjajar horizontal (geser kiri-kanan); lazy, thumbnail dari cache yang ada.
            LazyRow(
                Modifier.fillMaxWidth(), state = androidx.compose.runtime.remember(tab.kind) { androidx.compose.foundation.lazy.LazyListState() },
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(tab.ids, key = { it }) { id ->
                    val v = ui.items[id] ?: return@items
                    Column(
                        Modifier.width(cardWidth).clip(RoundedCornerShape(12.dp)).clickable {
                            videoViewModel.playFromOverlay(tab.ids, id) // antrean = daftar tab; sumber sesi tidak berubah
                            onClose()
                        }
                    ) {
                        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(12.dp))) {
                            VideoThumbnail(v, libraryViewModel, Modifier.fillMaxSize())
                            if (v.durationMs > 0) Text(
                                formatDuration(v.durationMs), color = white, style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp).background(Color.Black.copy(alpha = 0.75f), RoundedCornerShape(4.dp)).padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                        Text(v.title, Modifier.padding(top = 8.dp, start = 2.dp, end = 2.dp), maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium, color = white)
                        Text(com.localify.app.feature.common.formatFileSize(v.sizeBytes), Modifier.padding(top = 2.dp, start = 2.dp), style = MaterialTheme.typography.labelSmall, color = white.copy(alpha = 0.7f))
                    }
                }
            }
        }
    }
}
