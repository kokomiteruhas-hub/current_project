package com.localify.app.feature.feed

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localify.app.core.design.components.ArtworkImage
import com.localify.app.domain.feed.FeedTransform
import com.localify.app.domain.feed.MiniLayout
import com.localify.app.domain.feed.MiniSpec
import com.localify.app.domain.model.PlaybackState
import com.localify.app.feature.player.PlayerViewModel
import com.localify.app.feature.video.VideoPlayerViewModel
import com.localify.app.feature.video.VideoUi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Pengendali transformasi Media Feed. Progres `p` hidup di [VideoUi.feedProgress] (state Compose yang dibaca hanya di fase layout/gambar),
 * jadi menyeret handle tidak memicu recomposition luas. Jari menggeser `p` langsung; saat dilepas pegas kritis menyelesaikan ke 0 atau 1
 * sesuai posisi dan kecepatan ([FeedTransform.settleTarget]) dan dapat diambil alih jari kapan pun.
 */
@Stable
class MediaFeedController(private val scope: CoroutineScope) {
    var travelPx: Float = 1f
    var distancePx: Float = 1f
    private var job: Job? = null
    private fun p() = VideoUi.feedProgress.floatValue
    val progress: Float get() = p()

    fun dragStart() { job?.cancel(); job = null }
    fun dragBy(deltaPx: Float) { VideoUi.feedProgress.floatValue = FeedTransform.progressAfterDrag(p(), deltaPx, distancePx) }
    fun release(velocityPxPerSec: Float) {
        val vp = if (distancePx > 0f) -velocityPxPerSec / distancePx else 0f
        settle(FeedTransform.settleTarget(p(), vp), vp)
    }
    fun open() = settle(1f, 0f)
    fun close() = settle(0f, 0f)
    fun reset() { job?.cancel(); job = null; VideoUi.feedProgress.floatValue = 0f }

    private fun settle(target: Float, v0: Float) {
        job?.cancel()
        job = scope.launch {
            animate(p(), target, v0, spring(dampingRatio = 1f, stiffness = FeedTransform.STIFFNESS)) { v, _ -> VideoUi.feedProgress.floatValue = v.coerceIn(0f, 1f) }
            VideoUi.feedProgress.floatValue = target
        }
    }
}

@Composable
fun rememberMediaFeedController(): MediaFeedController {
    val scope = rememberCoroutineScope()
    return remember { MediaFeedController(scope) }
}

/** Kotak video mini di header feed (koordinat akar, px): sumber tunggal untuk lapisan feed dan tujuan transisi kartu. */
internal fun feedMiniRectPx(density: androidx.compose.ui.unit.Density, screenWidthDp: Float, layout: com.localify.app.domain.feed.MiniPlayerLayout, topInsetPx: Float): Rect = with(density) {
    val spec = MiniLayout.compute(screenWidthDp, layout)
    val left = spec.videoLeftDp.dp.toPx(); val top = topInsetPx + MiniLayout.HANDLE_ROW_DP.dp.toPx()
    Rect(left, top, left + spec.videoWidthDp.dp.toPx(), top + spec.videoHeightDp.dp.toPx())
}

/** Sampul musik di header feed (musik): tujuan transisi kartu musik. */
internal fun feedMusicCoverRectPx(density: androidx.compose.ui.unit.Density, topInsetPx: Float): Rect = FeedTargets.album(density, topInsetPx)

/** True selama feed tidak tertutup penuh; dibaca tanpa recomposition per frame. */
@Composable
fun rememberFeedOpenish(): androidx.compose.runtime.State<Boolean> = remember { derivedStateOf { VideoUi.feedProgress.floatValue > 0.02f } }

/**
 * Lapisan Media Feed di atas layar Sedang Diputar (hanya potret). Panel bergeser dari bawah (peek berisi handle) menurut `p`;
 * kotak video digerakkan VideoPlayerHost antara kotak sampul dan slot mini ini (satu TextureView, tanpa player baru).
 * Tahap B: fondasi gesture, mini player, dan kontinuitas; isi rekomendasi menyusul di Tahap C.
 */
@Composable
fun MediaFeedLayer(
    controller: MediaFeedController,
    peekHeight: Dp,
    modifier: Modifier = Modifier,
    playerVm: PlayerViewModel = hiltViewModel(),
    videoVm: VideoPlayerViewModel = hiltViewModel()
) {
    val state by playerVm.state.collectAsStateWithLifecycle()
    val layout by VideoUi.feedLayout.collectAsStateWithLifecycle()
    val fullscreen by VideoUi.fullscreen.collectAsStateWithLifecycle()
    val openish by rememberFeedOpenish()
    val vizVm: com.localify.app.feature.player.VisualizerViewModel = hiltViewModel()
    val vizSettings by vizVm.settings(com.localify.app.domain.playback.VisualizerPlayer.MUSIC).collectAsStateWithLifecycle()
    val vizOn = vizSettings.style != com.localify.app.domain.playback.VisualizerStyle.OFF
    BackHandler(enabled = openish && !fullscreen) { controller.close() }
    val feedVm: MediaFeedViewModel = hiltViewModel()
    val libVm: com.localify.app.feature.video.VideoLibraryViewModel = hiltViewModel()
    val trackActions: com.localify.app.feature.common.TrackActionsViewModel = hiltViewModel()
    LaunchedEffect(openish) { if (openish) feedVm.onOpened() }
    val openFull by remember { derivedStateOf { VideoUi.feedProgress.floatValue >= 0.98f } }
    // Scroll feed hanya saat terbuka penuh; selebihnya gesture menggeser panel. Tarik turun di puncak daftar menutup feed (dan sebaliknya selama setengah terbuka).
    val nested = remember(controller) {
        object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
            override fun onPreScroll(available: androidx.compose.ui.geometry.Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): androidx.compose.ui.geometry.Offset {
                val p = controller.progress
                if (source == androidx.compose.ui.input.nestedscroll.NestedScrollSource.Drag && p > 0f && p < 1f && available.y < 0f) { controller.dragStart(); controller.dragBy(available.y); return androidx.compose.ui.geometry.Offset(0f, available.y) }
                return androidx.compose.ui.geometry.Offset.Zero
            }
            override fun onPostScroll(consumed: androidx.compose.ui.geometry.Offset, available: androidx.compose.ui.geometry.Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): androidx.compose.ui.geometry.Offset {
                if (source == androidx.compose.ui.input.nestedscroll.NestedScrollSource.Drag && available.y > 0f) { controller.dragStart(); controller.dragBy(available.y); return androidx.compose.ui.geometry.Offset(0f, available.y) }
                return androidx.compose.ui.geometry.Offset.Zero
            }
            override suspend fun onPostFling(consumed: androidx.compose.ui.unit.Velocity, available: androidx.compose.ui.unit.Velocity): androidx.compose.ui.unit.Velocity {
                val p = controller.progress
                if (p > 0f && p < 1f) { controller.release(available.y); return available }
                return androidx.compose.ui.unit.Velocity.Zero
            }
        }
    }
    val closeReq by VideoUi.feedCloseRequest.collectAsStateWithLifecycle()
    LaunchedEffect(closeReq) { if (closeReq > 0) controller.close() }
    DisposableEffect(controller) {
        VideoUi.feedDrag = object : VideoUi.FeedDrag {
            override fun start() = controller.dragStart()
            override fun by(deltaPx: Float) = controller.dragBy(deltaPx)
            override fun release(velocityPxPerSec: Float) = controller.release(velocityPxPerSec)
        }
        onDispose { VideoUi.feedMiniBounds.value = null; VideoUi.feedDrag = null }
    }
    val density = LocalDensity.current
    BoxWithConstraints(modifier.fillMaxSize()) {
        val hPx = constraints.maxHeight.toFloat()
        val peekPx = with(density) { peekHeight.toPx() }
        val topInsetPx = WindowInsets.statusBars.getTop(density).toFloat()
        val topInset = with(density) { topInsetPx.toDp() }
        val spec = remember(maxWidth, layout) { MiniLayout.compute(maxWidth.value, layout) }
        SideEffect {
            controller.travelPx = hPx - peekPx
            controller.distancePx = minOf(controller.travelPx, with(density) { FeedTransform.DRAG_DISTANCE_DP.dp.toPx() })
        }
        val isVideo = state.isVideo
        LaunchedEffect(isVideo, spec, topInsetPx) {
            VideoUi.feedMiniBounds.value = if (isVideo) feedMiniRectPx(density, maxWidth.value, layout, topInsetPx) else null
        }
        val headerTop = topInset + MiniLayout.HANDLE_ROW_DP.dp
        Box(
            Modifier.fillMaxSize()
                .graphicsLayer { translationY = FeedTransform.lerp(hPx - peekPx, 0f, VideoUi.feedProgress.floatValue) }
                .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                .background(MaterialTheme.colorScheme.surface)
                .draggable(
                    state = rememberDraggableState { controller.dragBy(it) }, orientation = Orientation.Vertical,
                    onDragStarted = { controller.dragStart() }, onDragStopped = { controller.release(it) }
                )
        ) {
            // Latar Media Feed (10.1e): wallpaper khusus Feed, atau global; tanpa wallpaper tetap permukaan polos seperti sebelumnya. Backdrop yang sama (scrim otomatis), tanpa bitmap kedua.
            val feedWallpaper = com.localify.app.feature.theme.rememberResolvedWallpapers().forPage(com.localify.app.domain.theme.PageKey.FEED)
            if (feedWallpaper != null) com.localify.app.feature.theme.WallpaperBackdrop(feedWallpaper, Modifier.matchParentSize())
            Box(
                Modifier.align(Alignment.TopCenter).padding(top = 8.dp)
                    .graphicsLayer { translationY = topInsetPx * VideoUi.feedProgress.floatValue }
                    .size(44.dp, 4.dp).clip(CircleShape).background(MaterialTheme.colorScheme.outlineVariant)
            )
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 14.dp).padding(top = 16.dp).height(30.dp)
                    .clickable { controller.open() }
                    .graphicsLayer { alpha =  0f },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Media Feed", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
                Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Buka Media Feed")
            }
            if (state.current != null && openish) { // header (teks, kontrol, bilah waktu) hanya dikomposisikan saat feed tidak tertutup penuh: tidak recompose tiap 500 ms saat tertutup
                Box(Modifier.fillMaxSize().graphicsLayer { alpha = FeedTransform.alphaIn(VideoUi.feedProgress.floatValue) }) {
                    if (isVideo) VideoHeader(state, spec, headerTop)
                    else MusicHeader(state, headerTop)
                    // Musik meniru video: album compact setinggi kotak video mini; daftar feed mulai tepat di bawahnya.
                    val bodyTop = headerTop + (if (isVideo) spec.videoHeightDp.dp else MUSIC_MINI_DP.dp) + 12.dp
                    // Feed tertutup penuh tidak dikomposisikan: thumbnail dan bitmap dilepas; state tetap di MediaFeedViewModel sehingga dibuka kembali di posisi yang sama.
                    if (openish) Box(Modifier.fillMaxSize().padding(top = bodyTop).nestedScroll(nested)) {
                        FeedList(feedVm, videoVm, libVm, trackActions, userScroll = openFull)
                    }
                }
            }
        }
        // Sampul musik melayang: berpindah dan menyusut dari sampul layar Sedang Diputar ke slot sampul header feed (elemen bersama seperti prototipe).
        if (!state.isVideo && openish) MusicMiniBox(state, playerVm, FeedTargets.album(density, topInsetPx))
        if (!state.isVideo && vizOn) FloatingFeedVisualizer(state, FeedTargets.viz(density, with(density) { maxWidth.toPx() }, topInsetPx), openish)
    }
}

@Composable
private fun BoxScope.VideoHeader(state: PlaybackState, spec: MiniSpec, headerTop: Dp) {
    if (spec.iconsOverVideo) return // lebar penuh: ikon digambar di atas video oleh overlay host
    val colX = (spec.videoLeftDp + spec.videoWidthDp + MiniLayout.GAP_DP).dp
    Column(
        Modifier.offset(x = colX, y = headerTop).width(spec.columnWidthDp.dp).height(spec.videoHeightDp.dp).padding(end = 12.dp)
    ) {
        if (spec.showText) {
            Text(
                state.current?.title.orEmpty(), maxLines = spec.titleMaxLines, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 16.sp, color = MaterialTheme.colorScheme.onSurface)
            )
            state.current?.artist?.let {
                Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.weight(1f))
        MiniIconButton(Icons.Default.Fullscreen, "Layar penuh") { VideoUi.fullscreen.value = true }
        Spacer(Modifier.height(4.dp))
        MiniIconButton(Icons.Default.Close, "Tutup Media Feed") { VideoUi.feedCloseRequest.value = VideoUi.feedCloseRequest.value + 1 }
    }
}

@Composable
private fun MiniIconButton(icon: androidx.compose.ui.graphics.vector.ImageVector, description: String, onClick: () -> Unit) {
    Box(
        Modifier.size(34.dp, 32.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceVariant).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Icon(icon, contentDescription = description, Modifier.size(18.dp)) }
}


@Composable
private fun TransportButton(icon: androidx.compose.ui.graphics.vector.ImageVector, description: String, size: Dp, enabled: Boolean, container: Color, onClick: () -> Unit) {
    Box(
        Modifier.size(size).clip(CircleShape).background(container).clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            icon, contentDescription = description, Modifier.size(size * 0.55f),
            tint = if (container == Color.Transparent) MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.38f) else MaterialTheme.colorScheme.onPrimary
        )
    }
}




/**
 * SATU Visualizer musik (engine, analisis, dan pengaturan yang sama) di lapisan feed: dari strip di bawah sampul di Sedang Diputar (batasnya
 * [VideoUi.vizRestBounds]) berpindah dan menyusut ke strip compact di header feed seiring progres; ukuran gambar tetap mengikuti slider (skala di dalam wadah).
 * Bila Visualizer tidak berada di strip bawah sampul, ia muncul bertahap di header (tanpa instance ganda: instance lain di NP memudar dan berhenti).
 * Di luar feed terbuka dan strip tidak ada, tidak terkomposisi.
 */
@Composable
private fun FloatingFeedVisualizer(state: PlaybackState, target: Rect, openish: Boolean) {
    val rest by VideoUi.vizRestBounds.collectAsStateWithLifecycle()
    val src = rest
    if (src == null && !openish) return
    val artwork = state.current?.artworkPath
    val primary = MaterialTheme.colorScheme.primary
    Box(
        Modifier
            .layout { m, _ ->
                val p = VideoUi.feedProgress.floatValue.coerceIn(0f, 1f)
                val from = src ?: target
                val w = FeedTransform.lerp(from.width, target.width, p).roundToInt().coerceAtLeast(1)
                val h = FeedTransform.lerp(from.height, target.height, p).roundToInt().coerceAtLeast(1)
                val pl = m.measure(androidx.compose.ui.unit.Constraints.fixed(w, h))
                layout(w, h) { pl.place(FeedTransform.lerp(from.left, target.left, p).roundToInt(), FeedTransform.lerp(from.top, target.top, p).roundToInt()) }
            }
            .graphicsLayer { alpha = if (src != null) 1f else FeedTransform.alphaIn(VideoUi.feedProgress.floatValue) }
    ) {
        com.localify.app.feature.player.VisualizerOverlay(
            player = com.localify.app.domain.playback.VisualizerPlayer.MUSIC, slot = com.localify.app.domain.playback.VisualizerSlot.BELOW_COVER,
            playing = state.isPlaying, fallbackColor = primary.copy(alpha = 0.9f), artworkPath = artwork, forceShow = src == null
        )
    }
}


/** Tinggi/lebar album compact di mode feed (dp): setinggi kotak video mini (16:9 lebar 240), sehingga transformasi musik meniru video. */
internal const val MUSIC_MINI_DP = 135f

/** Kolom kanan album compact: judul dan artis (Visualizer penuh digambar di bawahnya oleh [FloatingFeedVisualizer]). */
@Composable
private fun BoxScope.MusicHeader(state: PlaybackState, headerTop: Dp) {
    val track = state.current ?: return
    val colLeft = (MiniLayout.MARGIN_DP + MUSIC_MINI_DP + MiniLayout.GAP_DP).dp
    Column(Modifier.offset(y = headerTop).fillMaxWidth().padding(start = colLeft, end = 12.dp)) {
        Text(track.title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 16.sp, color = MaterialTheme.colorScheme.onSurface))
        Text(track.artist.orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * Album compact seperti kotak video mini: sampul Sedang Diputar (batas [VideoUi.musicCoverBounds]) berpindah dan membesar/menyusut ke slot album di kiri header
 * (satu elemen bersama), lalu HUD prev/play/next dan bilah waktu melayang di dalam album ([MusicMiniHud]) dan hilang otomatis 5 detik tanpa interaksi.
 * Digambar di atas panel feed; HUD baru dikomposisikan saat feed hampir terbuka sehingga tidak menyerap sentuhan di atas sampul NP.
 */
@Composable
private fun MusicMiniBox(state: PlaybackState, playerVm: PlayerViewModel, target: Rect) {
    val from by VideoUi.musicCoverBounds.collectAsStateWithLifecycle()
    val src = from ?: return
    val showHud by remember { derivedStateOf { VideoUi.feedProgress.floatValue >= 0.5f } }
    Box(
        Modifier
            .layout { m, _ ->
                val p = VideoUi.feedProgress.floatValue.coerceIn(0f, 1f)
                val w = FeedTransform.lerp(src.width, target.width, p).roundToInt().coerceAtLeast(1)
                val h = FeedTransform.lerp(src.height, target.height, p).roundToInt().coerceAtLeast(1)
                val pl = m.measure(androidx.compose.ui.unit.Constraints.fixed(w, h))
                layout(w, h) { pl.place(FeedTransform.lerp(src.left, target.left, p).roundToInt(), FeedTransform.lerp(src.top, target.top, p).roundToInt()) }
            }
            .graphicsLayer {
                val p = VideoUi.feedProgress.floatValue
                alpha = if (p > 0.02f) 1f else 0f // p <= 0,02: sampul asli di Sedang Diputar yang tampil
                shape = RoundedCornerShape(FeedTransform.lerp(16f, 12f, p).dp); clip = true
            }
    ) {
        ArtworkImage(state.current?.artworkPath, Modifier.fillMaxSize(), shape = androidx.compose.ui.graphics.RectangleShape)
        if (showHud) MusicMiniHud(playerVm, state)
    }
}
