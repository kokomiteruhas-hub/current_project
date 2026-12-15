package com.localify.app.feature.feed

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localify.app.feature.common.TrackActionsViewModel
import com.localify.app.feature.video.VideoLibraryViewModel
import com.localify.app.feature.video.VideoPlayerViewModel
import com.localify.app.feature.video.VideoThumbnail
import com.localify.app.feature.video.VideoUi
import kotlinx.coroutines.flow.first
import androidx.compose.foundation.layout.navigationBarsPadding
import kotlinx.coroutines.launch
import kotlin.math.abs

/** Tinggi bilah tab Home Media Feed. Tetap (bukan diukur) agar isi daftar tidak melompat saat pertama tampil. */
internal val HOME_TAB_BAR_HEIGHT = 44.dp

/**
 * Status auto-hide bilah tab: [offsetPx] 0 (tampil penuh) sampai -[heightPx] (tersembunyi). Mengikuti arah dan besar gulir JARI (tanpa mengonsumsi
 * gulir, jadi daftar tidak terpengaruh): gulir ke bawah (jari naik) menyembunyikan, gulir ke atas menampilkan, di posisi mana pun. Berhenti menggulir
 * = kondisi terakhir dipertahankan (tanpa snap atau pewaktu). Sisa momentum (fling) tidak menggerakkan bilah.
 */
@Stable
internal class TabBarState(val heightPx: Float) {
    var offsetPx by mutableFloatStateOf(0f)

    val connection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (source == NestedScrollSource.UserInput && available.y != 0f) offsetPx = (offsetPx + available.y).coerceIn(-heightPx, 0f)
            return Offset.Zero
        }
    }

    /** Di puncak daftar bilah selalu tampil (kalau tidak, ada celah kosong di atas isi). */
    suspend fun show() {
        if (offsetPx < 0f) animate(offsetPx, 0f, animationSpec = tween(180)) { v, _ -> offsetPx = v }
    }
}

/**
 * Halaman Media Feed Home dengan tiga tab: Beranda (feed campuran yang sudah ada, tidak berubah), Shorts (HANYA video portrait) dan Gallery (HANYA foto);
 * Shorts dan Gallery berupa masonry 2 kolom yang dimuat bertahap sampai habis. Tab SELALU mulai di Beranda tiap Feed dibuka (halaman ini hanya dikomposisikan
 * selama Feed terlihat). Tab hanya berpindah lewat ketukan pada bilah tab (pager dengan animasi geser horizontal, tanpa geser jari); swipe kiri di tab mana pun
 * tetap menutup halaman Feed kembali ke Home. Posisi scroll, data, refresh, dan load-more tiap tab dipegang
 * instance [MediaFeedViewModel] masing-masing (kunci terpisah), jadi tidak hilang saat pager mengganti halaman dan tidak saling memengaruhi.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun HomeFeedTabs(feedVm: MediaFeedViewModel, videoVm: VideoPlayerViewModel, libVm: VideoLibraryViewModel, actions: TrackActionsViewModel, owner: ViewModelStoreOwner) {
    val density = LocalDensity.current
    val bar = remember { TabBarState(with(density) { HOME_TAB_BAR_HEIGHT.toPx() }) }
    val pager = rememberPagerState(initialPage = 0) { TAB_LABELS.size }
    val scope = rememberCoroutineScope()
    // Beranda di puncak daftar: bilah tampil penuh.
    LaunchedEffect(feedVm) {
        snapshotFlow { feedVm.listState.firstVisibleItemIndex == 0 && feedVm.listState.firstVisibleItemScrollOffset == 0 }.collect { if (it) bar.show() }
    }
    Box(Modifier.fillMaxSize().clipToBounds().nestedScroll(bar.connection)) {
        // Pindah tab HANYA lewat bilah tab (ketukan), dengan transisi geser horizontal; geseran jari tidak memindahkan tab (userScrollEnabled = false),
        // sehingga gestur horizontal tetap milik penutup halaman Feed (swipe kiri kembali ke Home) dan tidak bentrok dengan geser antar-tab.
        HorizontalPager(pager, Modifier.fillMaxSize(), userScrollEnabled = false, beyondViewportPageCount = 0, key = { it }) { page ->
            when (page) {
                0 -> FeedList(feedVm, videoVm, libVm, actions, userScroll = true, home = true, topPadding = HOME_TAB_BAR_HEIGHT)
                1 -> MediaTabPage(TabKind.SHORTS, owner, videoVm, libVm, bar)
                else -> MediaTabPage(TabKind.GALLERY, owner, videoVm, libVm, bar)
            }
        }
        HomeFeedTabBar(pager, bar, onSelect = { scope.launch { pager.animateScrollToPage(it) } })
    }
}

private val TAB_LABELS = listOf("Beranda", "Shorts", "Gallery")

/** Bilah tab: indikator aktif mengikuti posisi pager secara halus (sinkron dengan geser dan ketuk); dianimasikan keluar/masuk lewat [TabBarState]. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HomeFeedTabBar(pager: PagerState, bar: TabBarState, onSelect: (Int) -> Unit) {
    val active = MaterialTheme.colorScheme.onSurface
    val inactive = MaterialTheme.colorScheme.onSurfaceVariant
    BoxWithConstraints(
        Modifier.fillMaxWidth().height(HOME_TAB_BAR_HEIGHT)
            .graphicsLayer { translationY = bar.offsetPx }
            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.94f))
    ) {
        val tabW = maxWidth / TAB_LABELS.size
        Row(Modifier.fillMaxSize()) {
            TAB_LABELS.forEachIndexed { i, label ->
                val selected = pager.currentPage == i
                Box(
                    Modifier.weight(1f).fillMaxSize().semantics { role = Role.Tab; this.selected = selected }.clickable { onSelect(i) },
                    contentAlignment = Alignment.Center
                ) {
                    val closeness by remember { derivedStateOf { (1f - abs(pager.currentPage + pager.currentPageOffsetFraction - i)).coerceIn(0f, 1f) } }
                    Text(label, color = lerp(inactive, active, closeness), fontSize = 14.sp, style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.sp))
                }
            }
        }
        val indicatorW = 28.dp
        Box(
            Modifier.align(Alignment.BottomStart).size(indicatorW, 3.dp)
                .graphicsLayer { translationX = (pager.currentPage + pager.currentPageOffsetFraction) * tabW.toPx() + (tabW - indicatorW).toPx() / 2f }
                .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp)).background(MaterialTheme.colorScheme.primary)
        )
    }
}

private val GRID_MARGIN = 8.dp

/**
 * Tab Shorts (video portrait saja) dan Gallery (foto saja): masonry 2 kolom (staggered; tinggi kartu mengikuti rasio asli, tanpa memotong), dimuat bertahap
 * sampai SELURUH media yang memenuhi syarat habis (bukan batas 4/6/8 rak Beranda; tanpa putaran ulang). Masing-masing memakai instance ViewModel tersendiri
 * ([MediaFeedViewModel.SHORTS_TAB_KEY] / [MediaFeedViewModel.GALLERY_TAB_KEY]): daftar, refresh, muat lanjut, dan posisi scroll tidak bercampur dengan Beranda
 * maupun tab lain. Dibuat malas, hanya saat tab ini pertama kali dibuka.
 */
@Composable
private fun MediaTabPage(kind: TabKind, owner: ViewModelStoreOwner, videoVm: VideoPlayerViewModel, libVm: VideoLibraryViewModel, bar: TabBarState) {
    val vm: MediaFeedViewModel = hiltViewModel(owner, key = if (kind == TabKind.SHORTS) MediaFeedViewModel.SHORTS_TAB_KEY else MediaFeedViewModel.GALLERY_TAB_KEY)
    androidx.compose.runtime.LaunchedEffect(vm) { if (kind == TabKind.SHORTS) vm.useShortsTabMode() else vm.useGalleryTabMode(); vm.onOpened() }
    val entries by vm.entries.collectAsStateWithLifecycle()
    val loading by vm.loading.collectAsStateWithLifecycle()
    val exhausted by vm.tabExhausted.collectAsStateWithLifecycle()
    val refreshing by vm.refreshing.collectAsStateWithLifecycle()
    val epoch by vm.refreshEpoch.collectAsStateWithLifecycle()
    val needsPhotos by vm.needsPhotoPermission.collectAsStateWithLifecycle()
    val state = vm.gridState
    // Refresh otomatis saat tab ini diakses (halaman tab hanya terkomposisi saat tampil), keluar dari layar penuh, atau app kembali dari background; ditunda saat gulir/layar penuh.
    val fsAuto by VideoUi.fullscreen.collectAsStateWithLifecycle()
    androidx.compose.runtime.DisposableEffect(vm, state) {
        vm.uiBusy = { state.isScrollInProgress || VideoUi.fullscreen.value }
        onDispose { vm.uiBusy = null }
    }
    LaunchedEffect(vm, fsAuto) { if (!fsAuto) vm.onHomeVisible() }
    val lifecycleOwnerAuto = androidx.lifecycle.compose.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(lifecycleOwnerAuto, vm) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_START) vm.onHomeVisible() }
        lifecycleOwnerAuto.lifecycle.addObserver(obs)
        onDispose { lifecycleOwnerAuto.lifecycle.removeObserver(obs) }
    }
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val rootView = LocalView.current
    val ctx = LocalContext.current
    val snackbar = remember { androidx.compose.material3.SnackbarHostState() }
    val navigator = com.localify.app.navigation.LocalAppNavigator.current
    val permLauncher = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { vm.onPhotoPermissionChanged() }

    val nearEnd by remember(state) {
        derivedStateOf {
            val info = state.layoutInfo
            info.totalItemsCount > 0 && (info.visibleItemsInfo.maxOfOrNull { it.index } ?: 0) >= info.totalItemsCount - 8
        }
    }
    LaunchedEffect(nearEnd, entries.size, exhausted) { if (nearEnd && !exhausted) vm.loadMore() }
    // Di puncak daftar: bilah tampil penuh.
    LaunchedEffect(state) {
        snapshotFlow { state.firstVisibleItemIndex == 0 && state.firstVisibleItemScrollOffset == 0 }.collect { if (it) bar.show() }
    }
    // Transisi konten baru setelah refresh (fade + geser halus), seperti Beranda.
    val swap = remember(epoch) { androidx.compose.animation.core.Animatable(if (epoch == 0) 1f else 0f) }
    LaunchedEffect(swap) { if (swap.value < 1f) swap.animateTo(1f, tween(380, easing = androidx.compose.animation.core.FastOutSlowInEasing)) }
    val swapShiftPx = with(density) { 28.dp.toPx() }
    // Tarik-untuk-segarkan: mesin yang sama dengan Beranda (FeedPullState), tetapi memanggil refresh tab ini saja.
    val pull = remember { FeedPullState(scope, with(density) { 72.dp.toPx() }) }
    val fullscreenNow by VideoUi.fullscreen.collectAsStateWithLifecycle()
    androidx.compose.runtime.SideEffect {
        pull.enabled = !fullscreenNow
        pull.onRefresh = { vm.refresh() != null }
        pull.awaitDone = { vm.refreshing.first { !it } }
    }
    val pulling by remember { derivedStateOf { pull.offset > 0f } }
    val indicatorPx = with(density) { 40.dp.toPx() }
    val gapPx = with(density) { 4.dp.toPx() }
    val barPx = with(density) { HOME_TAB_BAR_HEIGHT.toPx() }

    Box(Modifier.fillMaxSize().clip(androidx.compose.ui.graphics.RectangleShape).nestedScroll(pull.connection)) {
        if (entries.isEmpty() && !loading && exhausted) {
            Box(Modifier.fillMaxSize().padding(top = HOME_TAB_BAR_HEIGHT), contentAlignment = Alignment.TopCenter) {
                Text(
                    if (kind == TabKind.SHORTS) "Belum ada video portrait. Tambahkan folder video di Pengaturan." else "Belum ada foto. Izinkan akses foto atau pilih folder foto di Pengaturan.",
                    Modifier.padding(24.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        LazyVerticalStaggeredGrid(
            columns = StaggeredGridCells.Fixed(2), state = state,
            userScrollEnabled = !fullscreenNow, // layar penuh (Shorts) di atas: daftar di belakang tidak boleh ikut bergulir
            modifier = Modifier.fillMaxSize().graphicsLayer { translationY = pull.offset + (1f - swap.value) * swapShiftPx; alpha = 0.25f + 0.75f * swap.value },
            contentPadding = PaddingValues(start = GRID_MARGIN, end = GRID_MARGIN, top = HOME_TAB_BAR_HEIGHT + 4.dp, bottom = 88.dp),
            verticalItemSpacing = 10.dp, horizontalArrangement = Arrangement.spacedBy(GRID_MARGIN)
        ) {
            if (needsPhotos && kind == TabKind.GALLERY) item(key = "photo_permission", span = StaggeredGridItemSpan.FullLine, contentType = "perm") {
                PhotoPermissionCard { permLauncher.launch(if (android.os.Build.VERSION.SDK_INT >= 33) android.Manifest.permission.READ_MEDIA_IMAGES else android.Manifest.permission.READ_EXTERNAL_STORAGE) }
            }
            items(entries, key = { it.key }, contentType = { it::class }) { e ->
                when (e) {
                    is FeedUi.TabVideo -> {
                        val b = remember(e.key) { BoundsHolder() }
                        TabVideoCard(e, libVm, b) {
                            openShortsFromFeed(videoVm, vm.tabShortsQueue(e.video.id), e.video, b, rootView, home = true)
                        }
                    }
                    is FeedUi.TabPhoto -> TabPhotoCard(e, onWallpaper = {
                        vm.useAsThemeWallpaper(e.uri) { msg, ok ->
                            // Notifikasi singkat di bawah; saat berhasil ada aksi untuk langsung membuka Theme Studio.
                            scope.launch {
                                snackbar.currentSnackbarData?.dismiss()
                                val r = snackbar.showSnackbar(msg, actionLabel = if (ok) "Buka Theme Studio" else null, duration = androidx.compose.material3.SnackbarDuration.Short)
                                if (r == androidx.compose.material3.SnackbarResult.ActionPerformed) navigator.openThemeStudio()
                            }
                        }
                    }) {
                        val uris = vm.tabPhotoUris()
                        val i = uris.indexOf(e.uri)
                        if (i >= 0) PhotoViewerHost.open(uris, i) else PhotoViewerHost.open(listOf(e.uri), 0)
                    }
                    else -> Unit
                }
            }
            if (loading && !exhausted && entries.isNotEmpty()) item(key = "loading", span = StaggeredGridItemSpan.FullLine, contentType = "loading") {
                Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp) }
            }
        }
        if (pulling) {
            LocalifyRefreshIndicator(
                progress = { pull.progress }, spinning = { refreshing },
                modifier = Modifier.align(Alignment.TopCenter).graphicsLayer {
                    translationY = barPx + maxOf(pull.offset - indicatorPx - gapPx, -indicatorPx)
                    alpha = pull.progress.coerceIn(0f, 1f)
                }
            )
        }
        FloatingRefreshButton(refreshing = refreshing, home = true, modifier = Modifier.matchParentSize()) { vm.refresh() }
        androidx.compose.material3.SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).then(Modifier.navigationBarsPadding()).padding(bottom = 16.dp))
    }
}

@Composable
private fun TabVideoCard(card: FeedUi.TabVideo, libVm: VideoLibraryViewModel, bounds: BoundsHolder, onOpen: () -> Unit) {
    val v = card.video
    // Rasio asli (sudah dikoreksi rotasi); portrait selalu <= 0,91 (tinggi:lebar >= 1,1). Batas bawah hanya menjaga kartu ekstra tinggi tetap wajar.
    val aspect = (v.width.toFloat() / v.height.coerceAtLeast(1)).coerceIn(0.3f, 0.91f)
    androidx.compose.foundation.layout.Column(Modifier.fillMaxWidth().clickable(onClick = onOpen)) {
        Box(Modifier.fillMaxWidth().aspectRatio(aspect).flyOrigin(bounds).clip(RoundedCornerShape(12.dp))) {
            VideoThumbnail(v, libVm, Modifier.fillMaxSize())
            ShortsTitleOverlay(v.title, Modifier.align(Alignment.BottomStart))
            DurationBadge(v.durationMs, Modifier.align(Alignment.TopStart).padding(6.dp))
        }
    }
}

@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun TabPhotoCard(card: FeedUi.TabPhoto, onWallpaper: () -> Unit, onOpen: () -> Unit) {
    val ctx = LocalContext.current
    var menu by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    Box(Modifier.fillMaxWidth().aspectRatio(card.aspect).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant).combinedClickable(onLongClick = { menu = true }, onClick = onOpen)) {
        androidx.compose.material3.DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            com.localify.app.core.window.ImmersivePopupEffect() // popup tidak memutus mode immersive (status/navigation bar tetap tersembunyi)
            androidx.compose.material3.DropdownMenuItem(text = { Text("Use as Theme Wallpaper") }, onClick = { menu = false; onWallpaper() })
        }
        // Ukuran decode dibatasi sesuai kolom (bukan ukuran asli foto); rasio kartu = rasio foto, jadi komposisi tidak terpotong.
        val w = 540
        coil.compose.AsyncImage(
            model = coil.request.ImageRequest.Builder(ctx).data(card.uri).size(w, (w / card.aspect).toInt().coerceIn(270, 1080)).crossfade(false).build(),
            contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()
        )
    }
}
