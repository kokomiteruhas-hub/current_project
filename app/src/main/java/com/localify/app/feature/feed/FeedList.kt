package com.localify.app.feature.feed

import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.flow.first
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localify.app.core.design.components.ArtworkImage
import com.localify.app.core.design.components.OverflowMenu
import com.localify.app.domain.model.Track
import com.localify.app.domain.repository.VideoItem
import com.localify.app.feature.common.TrackActionsViewModel
import com.localify.app.feature.video.VideoDetailHost
import com.localify.app.feature.video.VideoLibraryViewModel
import com.localify.app.feature.video.VideoPlayerViewModel
import com.localify.app.feature.video.VideoThumbnail
import com.localify.app.feature.video.VideoUi
import com.localify.app.domain.video.VideoMediaIds
import com.localify.app.feature.video.rememberVideoMenu

// Ukuran sesuai susunan mockup yang dipilih pemilik: margin samping 16 dp, radius thumbnail 6 dp, jarak kartu 10 dp, judul 12 sp.
private val MARGIN = 16.dp
private val THUMB_RADIUS = 6.dp
private val CARD_GAP = 10.dp
/** Jarak tambahan HANYA di Media Feed Home di bawah grup kartu Shorts/musik agar terpisah dari video biasa yang menempel di bawahnya. */
private val HOME_GROUP_GAP = 12.dp

/**
 * Daftar Media Feed (LazyColumn): kunci stabil dan contentType per jenis item; thumbnail diambil dari cache yang sudah ada;
 * batch berikutnya dimuat saat sisa 4 item dari akhir. Scroll hanya aktif saat feed terbuka penuh ([userScroll]).
 */
@Composable
fun FeedList(
    vm: MediaFeedViewModel,
    videoVm: VideoPlayerViewModel,
    libVm: VideoLibraryViewModel,
    actions: TrackActionsViewModel,
    userScroll: Boolean,
    /** true = Media Feed dari Home (instance ViewModel sendiri): Shorts grid dan dibuka tanpa Sedang Diputar, landscape selebar layar dan diputar di jendela mini tanpa refresh, tanpa terbang kartu ke slot mini Sedang Diputar. */
    home: Boolean = false,
    /** Ruang di atas isi daftar (bilah tab Home Media Feed yang melapisi bagian atas). 0 = tanpa bilah (Media Player). */
    topPadding: androidx.compose.ui.unit.Dp = 0.dp,
    modifier: Modifier = Modifier
) {
    val entries by vm.entries.collectAsStateWithLifecycle()
    val loading by vm.loading.collectAsStateWithLifecycle()
    val state = vm.listState // Home memakai instance ViewModel sendiri ([MediaFeedViewModel.HOME_KEY]): daftar, posisi, dan rak tidak bercampur
    val shelfState: (String) -> androidx.compose.foundation.lazy.LazyListState = vm::shelfState
    val nearEnd by remember(state) {
        derivedStateOf {
            val info = state.layoutInfo
            info.totalItemsCount > 0 && (info.visibleItemsInfo.lastOrNull()?.index ?: 0) >= info.totalItemsCount - 4
        }
    }
    LaunchedEffect(nearEnd, entries.size) { if (nearEnd) vm.loadMore() }
    var detail by remember { mutableStateOf<VideoItem?>(null) }
    val ctx = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val preview = remember { FramePreviewHolder(scope, ctx.applicationContext) { id -> libVm.videoUri(id) } }
    val feedSettings by vm.feedSettings.collectAsStateWithLifecycle()
    val previewOn = feedSettings.previewEnabled
    val previewSeconds = feedSettings.previewSeconds
    val previewFps = feedSettings.previewFps
    LaunchedEffect(previewOn) { if (!previewOn) preview.cancel() }
    // Preview dibatalkan oleh: scroll, feed ditutup/dikecilkan, aplikasi tidak tampil, atau daftar meninggalkan komposisi.
    LaunchedEffect(state) { androidx.compose.runtime.snapshotFlow { state.isScrollInProgress }.collect { if (it) preview.cancel() } }
    // Preview batal saat feed bergeser keluar: panel Media Player (progres panel) atau halaman Feed Home (progres halaman).
    LaunchedEffect(home) { androidx.compose.runtime.snapshotFlow { if (home) HomeFeedUi.progress.floatValue < 0.9f else VideoUi.feedProgress.floatValue < 0.9f }.collect { if (it) preview.cancel() } }
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_STOP) preview.cancel() }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs); preview.cancel() }
    }
    // Refresh otomatis Home (MediaFeedViewModel.onHomeVisible) ditunda selama ada interaksi: gulir aktif, pratinjau berjalan, dialog detail terbuka, atau layar penuh.
    if (home) androidx.compose.runtime.DisposableEffect(vm, state, preview) {
        vm.uiBusy = { state.isScrollInProgress || preview.activeId != null || detail != null || VideoUi.fullscreen.value }
        onDispose { vm.uiBusy = null }
    }
    // Refresh otomatis HANYA untuk tab yang sedang diakses (FeedList Beranda hanya terkomposisi saat tab Beranda tampil): saat tab dibuka, keluar dari layar penuh, atau app kembali dari background.
    if (home) {
        val fs by VideoUi.fullscreen.collectAsStateWithLifecycle()
        LaunchedEffect(fs) { if (!fs) vm.onHomeVisible() }
        androidx.compose.runtime.DisposableEffect(lifecycleOwner, vm) {
            val obs = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_START) vm.onHomeVisible() }
            lifecycleOwner.lifecycle.addObserver(obs)
            onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
        }
    }
    val needsPhotos by vm.needsPhotoPermission.collectAsStateWithLifecycle()
    val permLauncher = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { vm.onPhotoPermissionChanged() }
    if (entries.isEmpty() && !loading) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Text(
                "Belum ada media untuk direkomendasikan. Tambahkan folder video atau musik di Pengaturan.",
                Modifier.padding(24.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }
    val refreshing by vm.refreshing.collectAsStateWithLifecycle()
    val density = androidx.compose.ui.platform.LocalDensity.current
    val screenWidthDp = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.toFloat()
    val topInsetPx = androidx.compose.foundation.layout.WindowInsets.Companion.statusBars.getTop(density).toFloat()
    val rootView = androidx.compose.ui.platform.LocalView.current
    val miniLayout by VideoUi.feedLayout.collectAsStateWithLifecycle()
    val pull = remember { FeedPullState(scope, with(density) { 72.dp.toPx() }) }
    val fullscreenNow by VideoUi.fullscreen.collectAsStateWithLifecycle()
    val pullEnabled = userScroll && !fullscreenNow // hanya saat feed terbuka penuh dan bukan sedang di layar penuh (Shorts)
    androidx.compose.runtime.SideEffect {
        pull.enabled = pullEnabled
        pull.onRefresh = { preview.cancel(); vm.refresh() != null }
        pull.awaitDone = { vm.refreshing.first { !it } }
    }
    val pulling by remember { androidx.compose.runtime.derivedStateOf { pull.offset > 0f } }
    val autoFrac by androidx.compose.animation.core.animateFloatAsState(if (refreshing && !pulling) 1f else 0f, androidx.compose.animation.core.tween(if (refreshing) 140 else 280, easing = androidx.compose.animation.core.FastOutSlowInEasing), label = "autoRefresh")
    // Transisi konten baru: Animatable baru per refresh (nilai awal 0 di komposisi yang sama dengan daftar baru, jadi tanpa frame "akhir" sesaat); fade dan geser naik halus.
    val epoch by vm.refreshEpoch.collectAsStateWithLifecycle()
    val swap = remember(epoch) { androidx.compose.animation.core.Animatable(if (epoch == 0) 1f else 0f) }
    LaunchedEffect(swap) { if (swap.value < 1f) swap.animateTo(1f, androidx.compose.animation.core.tween(380, easing = androidx.compose.animation.core.FastOutSlowInEasing)) }
    val swapShiftPx = with(density) { 28.dp.toPx() }
    val indicatorPx = with(density) { 40.dp.toPx() }
    val gapPx = with(density) { 4.dp.toPx() }
    val autoTopPx = with(density) { 12.dp.toPx() }
    val topPadPx = with(density) { topPadding.toPx() } // bilah tab Home melapisi bagian atas: indikator tarik muncul di bawahnya
    Box(modifier.fillMaxSize().clip(androidx.compose.ui.graphics.RectangleShape).nestedScroll(pull.connection)) {
    LazyColumn(state = state, modifier = Modifier.fillMaxSize().graphicsLayer { translationY = pull.offset + (1f - swap.value) * swapShiftPx; alpha = 0.25f + 0.75f * swap.value }, userScrollEnabled = userScroll && !fullscreenNow, contentPadding = PaddingValues(top = topPadding, bottom = 88.dp)) { // ruang bawah: item terakhir dapat digulir ke atas tombol refresh melayang
        if (needsPhotos && entries.isNotEmpty()) item(key = "photo_permission", contentType = "perm") { PhotoPermissionCard { permLauncher.launch(if (android.os.Build.VERSION.SDK_INT >= 33) android.Manifest.permission.READ_MEDIA_IMAGES else android.Manifest.permission.READ_EXTERNAL_STORAGE) } }
        items(entries, key = { it.key }, contentType = { it::class }) { e ->
            Box(Modifier.animateItem(fadeInSpec = androidx.compose.animation.core.tween(260), placementSpec = null, fadeOutSpec = androidx.compose.animation.core.tween(120))) {
            when (e) {
                is FeedUi.Landscape -> { val b = remember(e.key) { BoundsHolder() }; LandscapeCard(
                    e.video, libVm, preview, previewOn, feedSettings.showFileInfo, b, fullBleed = home,
                    onHold = { preview.start(e.video, previewSeconds, previewFps) },
                    onPlay = {
                        preview.cancel()
                        // Lapisan terbang hanya Image dari cache (VideoThumbnail memuat Surface yang menyerap sentuhan); tanpa gambar di cache = tanpa animasi kartu.
                        if (!home) com.localify.app.core.design.ThumbnailMemoryCache.get("${e.video.id}:${e.video.lastModified}")?.let { img ->
                            FeedFly.start(b.rect, feedMiniRectPx(density, screenWidthDp, miniLayout, topInsetPx), 6.dp, 12.dp, false) {
                                androidx.compose.foundation.Image(img, null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                            }
                        }
                        if (home) {
                            // Home: langsung di jendela mini video (tanpa Sedang Diputar dan tanpa refresh); daftar dan posisi Feed Home tetap.
                            videoVm.play(vm.queueForLandscape(e.video.id), e.video.id, openNowPlaying = false)
                        } else {
                            vm.noteFeedPlay(VideoMediaIds.mediaIdOf(e.video.id))
                            videoVm.play(vm.queueForLandscape(e.video.id), e.video.id); vm.refreshAfterLandscapeSelect()
                        }
                    },
                    onDetail = { detail = e.video }
                ) }
                is FeedUi.Shorts -> ShortsShelf(e, home, shelfState, libVm) { index, b ->
                    // Home (Beranda): Shorts berikutnya ACAK dari seluruh video portrait, bukan isi rak; Media Player: tetap isi rak.
                    openShortsFromFeed(videoVm, if (home) vm.randomShortsQueue(e.items[index].id) else e.items.map { it.id }, e.items[index], b, rootView, home)
                }
                is FeedUi.Music -> { val b = remember(e.key) { BoundsHolder() }; MusicCard(e.track, b, home) {
                    if (!home) FeedFly.start(b.rect, feedMusicCoverRectPx(density, topInsetPx), THUMB_RADIUS, 8.dp, false) { ArtworkImage(e.track.artworkPath, Modifier.fillMaxSize(), shape = RoundedCornerShape(8.dp)) }
                    vm.noteFeedPlay(e.track.id)
                    actions.play(vm.musicQueue(), vm.musicQueue().indexOfFirst { it.id == e.track.id }.coerceAtLeast(0))
                } }
                is FeedUi.MusicShelf -> MusicShelf(e, home, shelfState) { index, b ->
                    if (!home) FeedFly.start(b.rect, feedMusicCoverRectPx(density, topInsetPx), 12.dp, 8.dp, false) { ArtworkImage(e.tracks[index].artworkPath, Modifier.fillMaxSize(), shape = RoundedCornerShape(8.dp)) }
                    vm.noteFeedPlay(e.tracks[index].id)
                    actions.play(e.tracks, index)
                }
                is FeedUi.Community -> CommunityPost(e, shelfState) { index -> PhotoViewerHost.open(e.uris, index) }
                is FeedUi.TabVideo, is FeedUi.TabPhoto -> Unit // hanya dipakai halaman tab Shorts (HomeFeedTabs), bukan daftar Beranda/Media Player
            }
            }
        }
    }
    if (pulling || autoFrac > 0f) {
        // Satu indikator untuk tarik-untuk-segarkan dan refresh otomatis (landscape dipilih): mengikuti tarikan, lalu berputar selama proses nyata.
        LocalifyRefreshIndicator(
            progress = { if (pulling) pull.progress else 1f }, spinning = { refreshing },
            modifier = Modifier.align(Alignment.TopCenter).graphicsLayer {
                translationY = topPadPx + maxOf(pull.offset - indicatorPx - gapPx, -indicatorPx + (autoTopPx + indicatorPx) * autoFrac)
                alpha = maxOf(pull.progress.coerceIn(0f, 1f), autoFrac)
            }
        )
    }
    // Tombol refresh melayang: tetap di pojok kanan bawah viewport (bukan bagian daftar), mesin refresh yang SAMA dengan tarik-untuk-segarkan (refresh() menolak permintaan saat masih berjalan).
    FloatingRefreshButton(refreshing = refreshing, home = home, modifier = Modifier.matchParentSize()) { preview.cancel(); vm.refresh() }
    }
    VideoDetailHost(detail, { detail = null }, libVm)
}

/**
 * Membuka Shorts layar penuh dari kartu feed (rak Shorts Beranda/Media Player dan tab Shorts Home): titik awal transisi dari kartu yang diketuk,
 * sesi Shorts terpisah ([VideoPlayerViewModel.playShorts]), dan HUD tersembunyi di awal untuk semua entry point Feed ([VideoUi.shortsQuietHud]).
 */
internal fun openShortsFromFeed(videoVm: VideoPlayerViewModel, queueIds: List<String>, video: VideoItem, bounds: BoundsHolder, rootView: android.view.View, home: Boolean) {
    // Titik awal transisi: kartu yang diketuk (bila batasnya valid); tanpa itu Host memakai fade sederhana. Gagal apa pun tidak boleh menggagalkan pembukaan Shorts.
    VideoUi.shortsOrigin.value = runCatching {
        // Thumbnail kartu sudah ada di cache memori (kartu menampilkannya); bila tidak ada, tanpa kartu terbang (fade).
        val img = com.localify.app.core.design.ThumbnailMemoryCache.get("${video.id}:${video.lastModified}")
        if (img != null && com.localify.app.feature.video.validShortsOrigin(bounds.rect, rootView.width, rootView.height))
            com.localify.app.feature.video.ShortsOrigin(bounds.rect!!, VideoMediaIds.mediaIdOf(video.id), img)
        else null
    }.getOrNull()
    videoVm.playShorts(queueIds, video.id, openNowPlaying = !home)
    VideoUi.shortsQuietHud = true // Home dan Media Player sama: Shorts dari Feed dibuka tanpa HUD otomatis (ketuk layar untuk menampilkan)
    VideoUi.shortsMode.value = true
    VideoUi.fullscreen.value = true
}

@Composable
private fun LandscapeCard(video: VideoItem, libVm: VideoLibraryViewModel, preview: FramePreviewHolder, previewOn: Boolean, showInfo: Boolean, bounds: BoundsHolder, fullBleed: Boolean = false, onHold: () -> Unit, onPlay: () -> Unit, onDetail: () -> Unit) {
    val context = LocalContext.current
    Column(Modifier.fillMaxWidth().padding(bottom = CARD_GAP).clickable(onClick = onPlay)) {
        // Home: thumbnail selebar layar (edge-to-edge, tanpa sudut membulat) seperti referensi YouTube; Media Player tetap kartu bermargin.
        Box((if (fullBleed) Modifier else Modifier.padding(horizontal = MARGIN)).fillMaxWidth().aspectRatio(16f / 9f).flyOrigin(bounds).clip(if (fullBleed) androidx.compose.ui.graphics.RectangleShape else RoundedCornerShape(THUMB_RADIUS)).holdToPreview(previewOn, onHold)) {
            VideoThumbnail(video, libVm, Modifier.fillMaxSize())
            if (preview.activeId == video.id) PreviewOverlay(preview)
            DurationBadge(video.durationMs, Modifier.align(Alignment.BottomEnd).padding(6.dp))
        }
        Row(Modifier.padding(start = MARGIN, end = 4.dp, top = 6.dp), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f).padding(top = 2.dp)) {
                Text(video.title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp, lineHeight = 16.sp, color = MaterialTheme.colorScheme.onSurface))
                if (showInfo) Text(
                    videoMeta(context, video), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            OverflowMenu(rememberVideoMenu(video, libVm, onPlay = onPlay, onDetail = onDetail))
        }
    }
}

/** Rak Shorts menurut entry point: Home = grid 2 kolom, Media Player = carousel horizontal seperti sebelumnya (mesin feed yang sama). */
@Composable
private fun ShortsShelf(shelf: FeedUi.Shorts, home: Boolean, shelfState: (String) -> androidx.compose.foundation.lazy.LazyListState, libVm: VideoLibraryViewModel, onOpen: (Int, BoundsHolder) -> Unit) {
    if (home) ShortsGrid(shelf, libVm, onOpen) else ShortsCarousel(shelf, shelfState, libVm, onOpen)
}

/** Rak Shorts Media Feed MEDIA PLAYER: carousel horizontal, ukuran kartu dan perilaku sama seperti sebelum grid Home. */
@Composable
private fun ShortsCarousel(shelf: FeedUi.Shorts, shelfState: (String) -> androidx.compose.foundation.lazy.LazyListState, libVm: VideoLibraryViewModel, onOpen: (Int, BoundsHolder) -> Unit) {
    Column(Modifier.padding(top = 6.dp, bottom = 16.dp)) {
        ShelfHeader("Shorts", Icons.Default.FlashOn)
        LazyRow(state = shelfState(shelf.key), contentPadding = PaddingValues(horizontal = MARGIN), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(shelf.items, key = { _, v -> v.id }) { index, v ->
                val b = remember(v.id) { BoundsHolder() }
                Column(Modifier.width(118.dp).clickable { onOpen(index, b) }) {
                    Box(Modifier.size(118.dp, 210.dp).flyOrigin(b).clip(RoundedCornerShape(12.dp))) {
                        VideoThumbnail(v, libVm, Modifier.fillMaxSize())
                        ShortsTitleOverlay(v.title, Modifier.align(Alignment.BottomStart))
                        DurationBadge(v.durationMs, Modifier.align(Alignment.TopStart).padding(6.dp))
                    }
                }
            }
        }
    }
}

/**
 * Rak Shorts Media Feed HOME: grid 2 kolom thumbnail portrait (9:16), 2-4 baris (jumlah dari [com.localify.app.domain.feed.FeedSource], tetap selama sesi).
 * Bukan grid lazy (tidak boleh bersarang di LazyColumn searah): paling banyak 8 kartu per rak, cukup sebagai Row biasa.
 */
@Composable
private fun ShortsGrid(shelf: FeedUi.Shorts, libVm: VideoLibraryViewModel, onOpen: (Int, BoundsHolder) -> Unit) {
    Column(Modifier.padding(top = 6.dp, bottom = 16.dp + HOME_GROUP_GAP)) {
        ShelfHeader("Shorts", Icons.Default.FlashOn)
        Column(Modifier.padding(horizontal = MARGIN), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            shelf.items.chunked(com.localify.app.domain.feed.FeedSource.SHORTS_COLUMNS).forEachIndexed { row, pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pair.forEachIndexed { col, v ->
                        val index = row * com.localify.app.domain.feed.FeedSource.SHORTS_COLUMNS + col
                        androidx.compose.runtime.key(v.id) {
                            val b = remember(v.id) { BoundsHolder() }
                            Column(Modifier.weight(1f).clickable { onOpen(index, b) }) {
                                Box(Modifier.fillMaxWidth().aspectRatio(9f / 16f).flyOrigin(b).clip(RoundedCornerShape(12.dp))) {
                                    VideoThumbnail(v, libVm, Modifier.fillMaxSize())
                                    ShortsTitleOverlay(v.title, Modifier.align(Alignment.BottomStart))
                                    DurationBadge(v.durationMs, Modifier.align(Alignment.TopStart).padding(6.dp))
                                }
                            }
                        }
                    }
                    if (pair.size < com.localify.app.domain.feed.FeedSource.SHORTS_COLUMNS) androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

/** Judul Shorts DI DALAM thumbnail (gradasi gelap di bawah, teks putih maks. 2 baris), seperti kartu Shorts di History; dipakai semua tampilan Shorts Media Feed. */
@Composable
internal fun ShortsTitleOverlay(title: String, modifier: Modifier = Modifier, subtitle: String? = null) {
    Column(modifier.fillMaxWidth().background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f)))).padding(start = 8.dp, end = 8.dp, top = 28.dp, bottom = 8.dp)) {
        Text(title, maxLines = 2, overflow = TextOverflow.Ellipsis, color = Color.White, fontSize = 12.sp, lineHeight = 15.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium)
        if (!subtitle.isNullOrBlank()) Text(subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis, color = Color.White.copy(alpha = 0.85f), fontSize = 10.sp, modifier = Modifier.padding(top = 1.dp))
    }
}

@Composable
private fun MusicCard(track: Track, bounds: BoundsHolder, home: Boolean, onPlay: () -> Unit) {
    // Home: sedikit jarak ekstra di bawah agar kartu musik/Shorts terpisah dari video biasa di bawahnya; Media Player tidak berubah.
    Column(Modifier.fillMaxWidth().padding(bottom = if (home) CARD_GAP + HOME_GROUP_GAP else CARD_GAP).clickable(onClick = onPlay)) {
        Box(
            Modifier.padding(horizontal = MARGIN).fillMaxWidth().aspectRatio(16f / 9f).flyOrigin(bounds).clip(RoundedCornerShape(THUMB_RADIUS)).background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            ArtworkImage(track.artworkPath, Modifier.fillMaxSize(0.8f).aspectRatio(1f), shape = RoundedCornerShape(8.dp))
            Row(
                Modifier.align(Alignment.TopStart).padding(6.dp).clip(RoundedCornerShape(4.dp)).background(Color.Black.copy(alpha = 0.65f)).padding(horizontal = 6.dp, vertical = 1.dp),
                verticalAlignment = Alignment.CenterVertically
            ) { Icon(Icons.Default.MusicNote, null, Modifier.size(12.dp), tint = Color.White); Text("Musik", color = Color.White, fontSize = 11.sp) }
            ShortsTitleOverlay(track.title, Modifier.align(Alignment.BottomStart), subtitle = listOfNotNull(track.artist, track.album).joinToString(" · "))
            DurationBadge(track.durationMs, Modifier.align(Alignment.TopEnd).padding(6.dp))
        }
    }
}

@Composable
private fun MusicShelf(shelf: FeedUi.MusicShelf, home: Boolean, shelfState: (String) -> androidx.compose.foundation.lazy.LazyListState, onOpen: (Int, BoundsHolder) -> Unit) {
    Column(Modifier.padding(top = 6.dp, bottom = if (home) 16.dp + HOME_GROUP_GAP else 16.dp)) {
        ShelfHeader("Musik untuk kamu", Icons.Default.MusicNote)
        LazyRow(state = shelfState(shelf.key), contentPadding = PaddingValues(horizontal = MARGIN), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(shelf.tracks, key = { _, t -> t.id }) { index, t ->
                val b = remember(t.id) { BoundsHolder() }
                Column(Modifier.width(118.dp).clickable { onOpen(index, b) }) {
                    Box(Modifier.size(118.dp).flyOrigin(b).clip(RoundedCornerShape(12.dp))) {
                        ArtworkImage(t.artworkPath, Modifier.fillMaxSize(), shape = RoundedCornerShape(0.dp))
                        ShortsTitleOverlay(t.title, Modifier.align(Alignment.BottomStart), subtitle = t.artist)
                    }
                }
            }
        }
    }
}

@Composable
private fun ShelfHeader(title: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Row(Modifier.padding(horizontal = MARGIN).padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
        Text(title, Modifier.padding(start = 6.dp), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
internal fun DurationBadge(durationMs: Long, modifier: Modifier) {
    Text(
        formatDuration(durationMs), modifier.clip(RoundedCornerShape(4.dp)).background(Color.Black.copy(alpha = 0.8f)).padding(horizontal = 5.dp, vertical = 1.dp),
        color = Color.White, fontSize = 11.sp
    )
}

private fun formatDuration(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0); val h = s / 3600; val m = (s % 3600) / 60; val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}

private fun videoMeta(context: android.content.Context, v: VideoItem): String {
    val res = when { v.height >= 2160 || v.width >= 2160 -> "4K"; else -> "${minOf(v.width, v.height)}p" }
    val folder = v.relativePath?.trimEnd('/')?.substringAfterLast('/')?.takeIf { it.isNotEmpty() }
    return listOfNotNull(res, Formatter.formatShortFileSize(context, v.sizeBytes), folder).joinToString(" · ")
}

/** Kartu ajakan izin foto: Community Post butuh izin baca foto; foto dibaca lokal dan tidak diunggah. */
@Composable
internal fun PhotoPermissionCard(onAllow: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = MARGIN, vertical = 8.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(16.dp)
    ) {
        Text("Foto dari galeri", style = MaterialTheme.typography.titleMedium)
        Text(
            "Izinkan akses foto agar Community Post dapat menampilkan foto acak dari folder yang kamu izinkan. Foto hanya dibaca di perangkat dan tidak pernah diunggah.",
            Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        androidx.compose.material3.TextButton(onClick = onAllow, modifier = Modifier.padding(top = 4.dp)) { Text("Izinkan akses foto") }
    }
}

@Composable
private fun CommunityPost(post: FeedUi.Community, shelfState: (String) -> androidx.compose.foundation.lazy.LazyListState, onOpen: (Int) -> Unit) {
    val ctx = LocalContext.current
    Column(Modifier.padding(top = 6.dp, bottom = 32.dp)) {
        Row(Modifier.padding(horizontal = MARGIN).padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(32.dp).clip(androidx.compose.foundation.shape.CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.Photo, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            Column(Modifier.padding(start = 10.dp)) {
                Text("Foto dari galeri", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                Text("${post.uris.size} foto · folder yang diizinkan", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        val state = shelfState(post.key)
        LazyRow(
            state = state, contentPadding = PaddingValues(horizontal = MARGIN), horizontalArrangement = Arrangement.spacedBy(8.dp),
            flingBehavior = androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior(state)
        ) {
            itemsIndexed(post.uris, key = { i, u -> "$u#$i" }) { index, uri ->
                Box(Modifier.size(292.dp, 219.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant).clickable { onOpen(index) }) {
                    // Ukuran decode dibatasi sesuai tampilan (cache memori Coil terbatas); bukan ukuran asli foto.
                    coil.compose.AsyncImage(
                        model = coil.request.ImageRequest.Builder(ctx).data(uri).size(600, 450).crossfade(false).build(),
                        contentDescription = null, contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = Modifier.fillMaxSize()
                    )
                    Text(
                        "${index + 1}/${post.uris.size}",
                        Modifier.align(Alignment.TopEnd).padding(8.dp).clip(RoundedCornerShape(10.dp)).background(Color.Black.copy(alpha = 0.78f)).padding(horizontal = 7.dp, vertical = 2.dp),
                        color = Color.White, fontSize = 11.sp
                    )
                }
            }
        }
    }
}

/** Tahan [com.localify.app.domain.feed.FramePreview.HOLD_MS] tanpa bergerak -> [onHold]; dilepas lebih cepat atau bergeser (scroll) bukan preview. Lepas setelah preview mulai tidak dianggap ketukan. */
private fun Modifier.holdToPreview(enabled: Boolean, onHold: () -> Unit): Modifier = if (!enabled) this else pointerInput(Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val slop = viewConfiguration.touchSlop
        val timedOut = withTimeoutOrNull(com.localify.app.domain.feed.FramePreview.HOLD_MS) {
            while (true) {
                val ev = awaitPointerEvent()
                val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                if (c.isConsumed || !c.pressed || (c.position - down.position).getDistance() > slop) break
            }
        } == null
        if (timedOut) {
            onHold()
            waitForUpOrCancellation()?.consume()
        }
    }
}

@Composable
private fun PreviewOverlay(preview: FramePreviewHolder) {
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        preview.frame?.let { androidx.compose.foundation.Image(it, null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop) }
        Text(
            "Preview", Modifier.align(Alignment.TopStart).padding(6.dp).clip(RoundedCornerShape(4.dp)).background(Color.Black.copy(alpha = 0.65f)).padding(horizontal = 6.dp, vertical = 1.dp),
            color = Color.White, fontSize = 11.sp
        )
        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp).background(Color.White.copy(alpha = 0.25f))) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(preview.progress).background(MaterialTheme.colorScheme.primary))
        }
    }
}

/**
 * Tombol refresh melayang Media Feed (masing-masing feed punya tombol dan mesin refresh-nya sendiri). Selama refresh berjalan tombol menampilkan
 * indikator dan tidak menerima ketukan (refresh() juga menolak permintaan saat masih berjalan). Posisi: pojok kanan bawah; selama jendela mini video
 * (PiP internal, [VideoUi.miniWindowBounds]) tampil -- yang selalu menempati sisi kanan -- tombol bergeser halus ke pojok kiri bawah dan kembali saat
 * jendela mini ditutup (animasi posisi, bukan muncul-hilang). Di Media Player diberi jarak bilah navigasi sistem karena panel feed mencapai dasar layar.
 */
@Composable
internal fun FloatingRefreshButton(refreshing: Boolean, home: Boolean, modifier: Modifier, onRefresh: () -> Unit) {
    val mini by VideoUi.miniWindowBounds.collectAsStateWithLifecycle()
    val bias by androidx.compose.animation.core.animateFloatAsState(
        if (mini != null) -1f else 1f, androidx.compose.animation.core.tween(380, easing = androidx.compose.animation.core.FastOutSlowInEasing), label = "refreshSide"
    )
    Box(modifier.then(if (home) Modifier else Modifier.windowInsetsPadding(androidx.compose.foundation.layout.WindowInsets.navigationBars)).padding(16.dp)) {
        Box(
            Modifier.align(androidx.compose.ui.BiasAlignment(bias, 1f))
                .size(48.dp)
                .shadow(6.dp, androidx.compose.foundation.shape.CircleShape)
                .clip(androidx.compose.foundation.shape.CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .clickable(enabled = !refreshing, onClickLabel = "Segarkan Media Feed", onClick = onRefresh),
            contentAlignment = Alignment.Center
        ) {
            if (refreshing) androidx.compose.material3.CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp, color = MaterialTheme.colorScheme.primary)
            else Icon(androidx.compose.material.icons.Icons.Default.Refresh, contentDescription = "Segarkan Media Feed", tint = MaterialTheme.colorScheme.primary)
        }
    }
}
