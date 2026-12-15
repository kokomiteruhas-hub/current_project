package com.localify.app.feature.feed

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemGestures
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.layout
import kotlin.math.roundToInt
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localify.app.domain.feed.FeedTransform
import com.localify.app.feature.video.VideoUi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Posisi halaman Home <-> Media Feed Home: 0 = Home, 1 = Feed (di KIRI Home). Dibaca hanya di fase layout/gambar. */
object HomeFeedUi {
    val progress = mutableFloatStateOf(0f)
}


/** Pengendali geser halaman Home <-> Feed: jari menggeser progres langsung; dilepas -> pegas ke 0 atau 1 (aturan yang sama dengan panel Media Feed). */
@Stable
class HomeFeedController(private val scope: CoroutineScope) {
    var widthPx = 1f
    var enabled = true
    private var job: Job? = null
    val progress: Float get() = HomeFeedUi.progress.floatValue

    fun dragStart() { job?.cancel(); job = null }
    fun dragBy(dxPx: Float) { if (enabled) HomeFeedUi.progress.floatValue = (progress + dxPx / widthPx).coerceIn(0f, 1f) }
    fun release(velocityPxPerSec: Float) {
        val vp = velocityPxPerSec / widthPx
        settle(if (enabled) FeedTransform.settleTarget(progress, vp) else 0f, vp)
    }
    fun close() = settle(0f, 0f)
    fun snapClosed() { job?.cancel(); job = null; HomeFeedUi.progress.floatValue = 0f }

    private fun settle(target: Float, v0: Float) {
        job?.cancel()
        job = scope.launch {
            animate(progress, target, v0, spring(dampingRatio = 1f, stiffness = FeedTransform.STIFFNESS)) { v, _ -> HomeFeedUi.progress.floatValue = v.coerceIn(0f, 1f) }
            HomeFeedUi.progress.floatValue = target
        }
    }
}

/**
 * Handoff gesture dari carousel (LazyRow) ke navigasi halaman. LazyRow memakai geserannya sendiri dulu; HANYA sisa yang tidak bisa dipakainya
 * (carousel sudah di batas) sampai ke [onPostScroll]. [opening] = Home (sisa ke kanan membuka Feed); false = Feed (sisa ke kiri kembali ke Home).
 * Sisa PERTAMA langsung memulai geser halaman (terbukti di HP: sisa yang dibiarkan ke efek stretch membuat efek itu menelan seluruh geseran berikutnya
 * sebelum sampai ke parent). Swipe kecil tetap tidak membuka Feed karena pelepasan memakai aturan pegas yang sama. [onPreScroll] lalu menyerap seluruh geseran sampai jari
 * dilepas, sehingga carousel dan halaman tidak pernah bergerak bersamaan.
 */
private class PageHandoffConnection(private val controller: HomeFeedController, private val opening: Boolean) : NestedScrollConnection {
    private var active = false

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (!active || source != NestedScrollSource.UserInput) return Offset.Zero
        controller.dragBy(available.x)
        return available
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (active || !controller.enabled || source != NestedScrollSource.UserInput) return Offset.Zero
        val x = available.x
        if (if (opening) x <= 0f else x >= 0f) return Offset.Zero
        active = true
        controller.dragStart()
        controller.dragBy(x)
        return Offset(x, 0f)
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        if (!active) return Velocity.Zero
        active = false
        controller.release(available.x)
        return available
    }
}

/**
 * Drag horizontal pada area tanpa carousel. Carousel/pager yang lebih dulu mengonsumsi geseran membatalkan drag ini dengan sendirinya;
 * sentuhan yang mulai di tepi kiri (inset gestur sistem = Back Android) diabaikan.
 */
private fun Modifier.pageDrag(controller: HomeFeedController, state: androidx.compose.foundation.gestures.DraggableState, leftEdgePx: Float, ignore: BooleanArray): Modifier = draggable(
    state = state, // state DIINGAT pemanggil: state baru per recomposition me-reset penanganan pointer dan memutus drag yang sedang berjalan
    orientation = Orientation.Horizontal,
    enabled = controller.enabled,
    onDragStarted = { start -> ignore[0] = start.x < leftEdgePx; if (!ignore[0]) controller.dragStart() },
    onDragStopped = { v -> if (!ignore[0]) controller.release(v); ignore[0] = false }
)

/**
 * Home dengan Media Feed di sisi kirinya (bukan tujuan navigasi baru). Swipe kanan dari Home (area kosong, atau carousel yang sudah di posisi awal)
 * membuka Feed; swipe kiri di Feed / Back kembali ke Home. [enabled] = saklar global Media Feed: nonaktif berarti tidak ada Feed dan tidak ada gesture.
 */
@Composable
fun HomeFeedContainer(enabled: Boolean, home: @Composable () -> Unit) {
    val scope = rememberCoroutineScope()
    val controller = remember { HomeFeedController(scope) }
    val density = LocalDensity.current
    val leftEdgePx = WindowInsets.systemGestures.getLeft(density, LocalLayoutDirection.current).toFloat()
    SideEffect { controller.enabled = enabled }
    LaunchedEffect(enabled) { if (!enabled) controller.snapClosed() }
    val openish by remember { derivedStateOf { HomeFeedUi.progress.floatValue > 0.001f } }
    val fullscreen by VideoUi.fullscreen.collectAsStateWithLifecycle()
    BackHandler(enabled = enabled && openish && !fullscreen) { controller.close() }
    val homeConn = remember(controller) { PageHandoffConnection(controller, opening = true) }
    val feedConn = remember(controller) { PageHandoffConnection(controller, opening = false) }
    val homeIgnore = remember { BooleanArray(1) }
    val feedIgnore = remember { BooleanArray(1) }
    val homeDrag = remember(controller) { androidx.compose.foundation.gestures.DraggableState { if (!homeIgnore[0]) controller.dragBy(it) } }
    val feedDrag = remember(controller) { androidx.compose.foundation.gestures.DraggableState { if (!feedIgnore[0]) controller.dragBy(it) } }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        SideEffect { controller.widthPx = w }
        Box(
            Modifier.fillMaxSize()
                .graphicsLayer { translationX = HomeFeedUi.progress.floatValue * w }
                .nestedScroll(homeConn)
                .pageDrag(controller, homeDrag, leftEdgePx, homeIgnore)
        ) { home() }
        // Feed hanya dikomposisikan selama terlihat; daftar, posisi scroll, dan rak disimpan di MediaFeedViewModel (scope Activity).
        if (enabled && openish) Box(
            Modifier.fillMaxSize()
                .graphicsLayer { translationX = (HomeFeedUi.progress.floatValue - 1f) * w }
                .background(MaterialTheme.colorScheme.background)
                .nestedScroll(feedConn)
                .pageDrag(controller, feedDrag, leftEdgePx, feedIgnore)
        ) { HomeFeedPage() }
    }
}

/** Isi halaman Media Feed Home: mesin feed, sumber media, dan playback yang SAMA dengan Media Player; data dan state feed sendiri. */
@Composable
private fun HomeFeedPage() {
    val owner = LocalContext.current.let { c -> generateSequence(c) { (it as? android.content.ContextWrapper)?.baseContext }.filterIsInstance<androidx.activity.ComponentActivity>().first() } as ViewModelStoreOwner
    // Instance Home TERPISAH (kunci sendiri di ViewModelStore Activity): daftar, refresh, muat lanjut, dan posisi tidak bercampur dengan Media Feed Media Player.
    val feedVm: MediaFeedViewModel = hiltViewModel(owner, key = MediaFeedViewModel.HOME_KEY)
    val videoVm: com.localify.app.feature.video.VideoPlayerViewModel = hiltViewModel(owner)
    val libVm: com.localify.app.feature.video.VideoLibraryViewModel = hiltViewModel(owner)
    val actions: com.localify.app.feature.common.TrackActionsViewModel = hiltViewModel(owner)
    LaunchedEffect(Unit) { feedVm.useHomeMode(); feedVm.onOpened() }
    Box(Modifier.fillMaxSize()) {
        val wallpaper = com.localify.app.feature.theme.rememberResolvedWallpapers().forPage(com.localify.app.domain.theme.PageKey.FEED)
        if (wallpaper != null) com.localify.app.feature.theme.WallpaperBackdrop(wallpaper, Modifier.matchParentSize())
        HomeFeedTabs(feedVm, videoVm, libVm, actions, owner)
    }
}

/**
 * Wadah menu bawah (NavigationBar) di Home: tingginya menyusut dari tinggi penuh ke inset bilah navigasi sistem dan isinya turun serta memudar
 * MENGIKUTI progres geser halaman Home <-> Feed. Progres dibaca hanya di fase layout/gambar (tanpa recomposition per frame). Ruang inset sistem tetap
 * dijaga sehingga mini player tidak tertutup bilah navigasi sistem. [active] = false (bukan Home / Media Feed nonaktif): ukuran asli, tanpa efek.
 */
@Composable
fun HomeFeedNavBarSlot(active: Boolean, content: @Composable () -> Unit) {
    val inset = WindowInsets.navigationBars.getBottom(LocalDensity.current)
    Box(
        Modifier.clipToBounds().layout { m, c ->
            val p = if (active) HomeFeedUi.progress.floatValue.coerceIn(0f, 1f) else 0f
            val pl = m.measure(c.copy(minHeight = 0))
            val h = pl.height
            val boxH = if (!active) h else (inset + (h - inset) * (1f - p)).roundToInt().coerceAtLeast(0)
            layout(pl.width, boxH) { pl.placeWithLayer(0, (p * boxH).roundToInt()) { alpha = 1f - p } }
        }
    ) { content() }
}
