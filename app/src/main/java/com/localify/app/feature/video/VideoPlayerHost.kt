package com.localify.app.feature.video

import android.content.Context
import android.content.ContextWrapper
import android.view.TextureView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateRectAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.flow.first
import androidx.compose.foundation.layout.statusBars
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.layout.layout
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localify.app.MainActivity
import com.localify.app.feature.feed.FeedMiniOverlay
import com.localify.app.domain.model.PlaybackState
import com.localify.app.domain.video.VideoAspectPreset
import com.localify.app.domain.video.VideoScale
import com.localify.app.domain.video.VideoScaleMode
import kotlin.math.roundToInt

internal tailrec fun Context.findMainActivity(): MainActivity? = when (this) {
    is MainActivity -> this
    is ContextWrapper -> baseContext.findMainActivity()
    else -> null
}

/**
 * Pemutar video terpadu (Phase 9.3). Satu TextureView milik host ini, ditempatkan di salah satu dari tiga rect:
 * kotak sampul di layar Sedang Diputar (inline), layar penuh ala MX Player, atau jendela mini mengambang; atau seluruh
 * layar saat PiP. Rect dianimasikan sehingga video tidak dibuat ulang saat berpindah. Gambar disesuaikan ke resolusi
 * video lewat [VideoScale] (Pas ke Layar, Rentangkan, Potong, 100%, Kostum), tidak lagi diregangkan.
 */
@Composable
fun VideoPlayerHost(bottomInset: Dp, viewModel: VideoPlayerViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // Layar tetap menyala selama VIDEO memutar (dilepas saat jeda, selesai, ditutup, atau Host dilepas); satu mekanisme: keepScreenOn pada view Compose = FLAG_KEEP_SCREEN_ON jendela. Musik tidak terpengaruh.
    val keepScreenOn = state.isVideo && state.isPlaying
    val hostView = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.DisposableEffect(keepScreenOn, hostView) { hostView.keepScreenOn = keepScreenOn; onDispose { hostView.keepScreenOn = false } }
    val fullscreen by VideoUi.fullscreen.collectAsStateWithLifecycle()
    val inline by VideoUi.inlineBounds.collectAsStateWithLifecycle()
    val inPip by VideoPip.inPip.collectAsStateWithLifecycle()
    val userScaleMode by viewModel.scaleMode.collectAsStateWithLifecycle()
    // Sesi Shorts: skala video DIKUNCI "Pas ke Layar" (tanpa zoom/geser/ganti mode); pengaturan skala pengguna tidak diubah dan berlaku lagi di luar Shorts.
    val shortsLocked by VideoUi.shortsMode.collectAsStateWithLifecycle()
    val scaleMode = if (shortsLocked) com.localify.app.domain.video.VideoScaleMode.FIT else userScaleMode
    val aspect by viewModel.aspect.collectAsStateWithLifecycle()
    val activity = LocalContext.current.findMainActivity()

    // PiP otomatis hanya saat video MEMUTAR dan sedang tampil (layar penuh atau di Sedang Diputar); musik tidak memicunya.
    val backgroundPlay by VideoUi.backgroundPlay.collectAsStateWithLifecycle()
    // Putar di latar aktif: tidak ada PiP otomatis (pemutaran lanjut sebagai audio lewat layanan saat aplikasi diminimalkan).
    val armPip = state.isVideo && state.isPlaying && (fullscreen || inline != null) && !backgroundPlay
    // Rasio asli video dan kotaknya (hanya saat bukan layar penuh) diteruskan ke PiP; kunci berupa nilai sederhana agar efek tidak berjalan tiap frame.
    val (pipW, pipH) = VideoScale.displaySize(state.videoWidth, state.videoHeight, state.videoPixelRatio, state.videoRotation)
    val pipHintRect = if (!fullscreen) inline else null
    LaunchedEffect(armPip, pipW, pipH, pipHintRect) {
        val aspectNow = if (pipW > 0f && pipH > 0f) android.util.Rational((pipW * 1000).toInt().coerceAtLeast(1), (pipH * 1000).toInt().coerceAtLeast(1)).let { r ->
            val v = pipW / pipH // batas sistem: 1:2,39 .. 2,39:1
            if (v > 2.39f) android.util.Rational(239, 100) else if (v < 1f / 2.39f) android.util.Rational(100, 239) else r
        } else null
        val hintNow = pipHintRect?.let { android.graphics.Rect(it.left.toInt(), it.top.toInt(), it.right.toInt(), it.bottom.toInt()) }
        activity?.armVideoPip(armPip, aspectNow, hintNow, updateHint = true)
    }
    DisposableEffect(Unit) { onDispose { activity?.armVideoPip(false) } }
    // "Putar di latar" MATI: saat aplikasi benar-benar ke latar (ON_STOP; bukan rotasi, dan tidak saat PiP karena aktivitas tidak berhenti di PiP) video yang
    // sedang memutar dijeda. HIDUP: video lanjut diputar (audio lewat layanan). Hanya video; musik tidak terpengaruh.
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val latestState by androidx.compose.runtime.rememberUpdatedState(state)
    val latestBackgroundPlay by androidx.compose.runtime.rememberUpdatedState(backgroundPlay)
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_STOP) {
                val s = latestState
                if (!latestBackgroundPlay && s.isVideo && s.isPlaying && activity?.isChangingConfigurations != true) viewModel.togglePlayPause()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    // ORIENTASI: host ini satu-satunya yang menerapkan requestedOrientation (aturan murni di OrientationPolicy). State-nya milik VideoUi,
    // jadi tidak hilang saat PiP atau Activity dibuat ulang. Pewarisan lanskap bertahan lintas Music/Video sampai Kembali atau Sedang Diputar ditutup.
    val inherit by VideoUi.inheritLandscape.collectAsStateWithLifecycle()
    val orientMode by VideoUi.orientationMode.collectAsStateWithLifecycle()
    var wasFull by remember { mutableStateOf(fullscreen) }
    // Masuk layar penuh: pilihan mulai dari Potret (atau lanskap bila mewarisi); warisan dikonsumsi. Dideklarasikan sebelum efek penerap agar urutannya terjamin.
    LaunchedEffect(fullscreen) {
        if (fullscreen && !wasFull) {
            VideoUi.orientationMode.value = com.localify.app.domain.playback.OrientationPolicy.entryMode(VideoUi.inheritLandscape.value)
            VideoUi.inheritLandscape.value = false
        }
        wasFull = fullscreen
    }
    // Nilai dibaca ulang di dalam efek (bukan dari kunci) supaya selalu yang terbaru setelah efek di atas berjalan.
    LaunchedEffect(inPip, fullscreen, orientMode, inherit) {
        com.localify.app.domain.playback.OrientationPolicy.target(
            VideoPip.inPip.value, VideoUi.fullscreen.value, VideoUi.orientationMode.value, VideoUi.inheritLandscape.value
        )?.let { activity?.setVideoOrientation(it) }
    }
    // Pergantian jenis media: fullscreen hanya bertahan untuk Video -> Video (aturan di PlayerViewTransition); dibuka otomatis dari Music hanya saat Music mewarisi lanskap.
    var prevKind by remember { mutableStateOf(if (state.isVideo) com.localify.app.domain.playback.MediaKind.VIDEO else com.localify.app.domain.playback.MediaKind.MUSIC) }
    LaunchedEffect(state.isVideo) {
        val next = if (state.isVideo) com.localify.app.domain.playback.MediaKind.VIDEO else com.localify.app.domain.playback.MediaKind.MUSIC
        // Warisan diputuskan di sini, selagi layar penuh masih terbuka: menutup video (layar penuh sudah ditutup lebih dulu) tidak mewariskan apa pun.
        val systemLandscape = activity?.resources?.configuration?.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
        if (com.localify.app.domain.playback.OrientationPolicy.inheritsLandscape(
                nowIsVideo = state.isVideo, wasFullscreen = prevKind == com.localify.app.domain.playback.MediaKind.VIDEO && VideoUi.fullscreen.value,
                landscape = com.localify.app.domain.playback.OrientationPolicy.isLandscape(VideoUi.orientationMode.value, systemLandscape)
            )
        ) VideoUi.inheritLandscape.value = true
        // Sesi Shorts membuka layar penuh sendiri (rak Shorts); pergantian Musik -> Video akibat Shorts TIDAK boleh menutupnya (sebelumnya fullscreenAfter = false menutup Shorts seketika dan memicu pemulihan playback utama).
        VideoUi.fullscreen.value = if (VideoUi.shortsMode.value && state.isVideo) true
        else com.localify.app.domain.playback.PlayerViewTransition.fullscreenAfter(prevKind, VideoUi.fullscreen.value, next, VideoUi.inheritLandscape.value)
        if (!state.isVideo) VideoUi.inlineBounds.value = null
        prevKind = next
    }
    LaunchedEffect(state.isVideo, state.isPlaying) { VideoUi.videoPlaying.value = state.isVideo && state.isPlaying }
    LaunchedEffect(state.isVideo) { if (!state.isVideo) VideoUi.surfaceHold.value = false } // tanpa video tidak ada permukaan yang perlu ditahan
    if (!state.isVideo) return

    // Music yang mewarisi lanskap lalu pindah ke video: layar penuh hitam dipasang di frame yang sama dengan pergantian media (tanpa tampilan Music berjudul video sesaat); isi memudar saat video siap.
    val pendingFull = inherit && state.isVideo && !fullscreen
    // Shorts ditutup: layar penuh dipertahankan selama animasi keluar (fade) supaya kotak video tidak menyusut ke jendela mini lalu hilang mendadak.
    val shortsClosing by VideoUi.shortsClosing.collectAsStateWithLifecycle()
    val shortsNow by VideoUi.shortsMode.collectAsStateWithLifecycle()
    LaunchedEffect(shortsNow) { if (!shortsNow) VideoUi.shortsCoverId.value = null } // penutup frame pertama tidak boleh tersisa setelah Shorts ditutup
    val hasShortsOrigin = VideoUi.shortsOrigin.collectAsStateWithLifecycle().value != null
    val isFull = fullscreen || inPip || pendingFull || shortsClosing
    // Transisi Music -> Video: tahan tampilan sampai wadah tujuan (layar penuh atau kotak sampul) diketahui, supaya video tidak muncul di jendela mini lalu terbang ke tujuan.
    var settled by remember { mutableStateOf(false) }
    val videoReady by androidx.compose.runtime.rememberUpdatedState(state.videoWidth > 0 && !state.isBuffering || state.audioOnly)
    val contentAlpha by androidx.compose.animation.core.animateFloatAsState(if (settled) 1f else 0f, androidx.compose.animation.core.tween(220), label = "videoContent")
    LaunchedEffect(Unit) {
        // Tanpa Sedang Diputar dan bukan layar penuh (jendela mini dari Library): tidak ada transisi yang perlu dilindungi, tampil tanpa penundaan.
        if (!VideoUi.nowPlayingOpen.value && !VideoUi.fullscreen.value) { settled = true; return@LaunchedEffect }
        withFrameNanos { }; withFrameNanos { }
        kotlinx.coroutines.withTimeoutOrNull(700) { snapshotFlow { (VideoUi.fullscreen.value || VideoUi.inlineBounds.value != null) && videoReady }.first { it } }
        settled = true
    }
    // Masuk/keluar layar penuh: rect dan sudut dianimasikan lebih lambat dengan easing alami (juga saat kembali ke slot mini feed, yang sebelumnya melompat).
    var fullAnim by remember { mutableStateOf(false) }
    // Perubahan mode PiP (masuk/keluar): animasi internal ditahan sebentar sampai ukuran jendela sistem stabil.
    // Waktu perubahan terakhir ditandai langsung saat komposisi (bukan lewat efek) supaya frame pertama setelah perubahan sudah snap; pipTick memaksa komposisi ulang saat jendela penahan berakhir.
    val pipTrack = remember { longArrayOf(-10_000L, if (inPip) 1L else 0L) }
    if ((pipTrack[1] == 1L) != inPip) { pipTrack[1] = if (inPip) 1L else 0L; pipTrack[0] = android.os.SystemClock.uptimeMillis() }
    var pipTick by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    LaunchedEffect(inPip) { kotlinx.coroutines.delay(600); pipTick++ }
    val pipSettling = pipTick >= 0 && android.os.SystemClock.uptimeMillis() - pipTrack[0] < 550
    LaunchedEffect(isFull) { fullAnim = true; kotlinx.coroutines.delay(FULL_ANIM_MS + 60L); fullAnim = false }
    // Permukaan video (satu TextureView) dikosongkan selama pemutar berganti antara playback utama dan Shorts, sampai item tujuan benar-benar tampil: tidak ada frame lama dari sesi lain.
    val stateNow by androidx.compose.runtime.rememberUpdatedState(state)
    val holdSurface by VideoUi.surfaceHold
    // Disembunyikan seketika saat sesi berganti (tanpa frame lama), lalu muncul bertahap begitu item tujuan siap (tanpa kemunculan mendadak).
    val surfaceAlpha by androidx.compose.animation.core.animateFloatAsState(if (holdSurface) 0f else 1f, if (holdSurface) androidx.compose.animation.core.snap() else androidx.compose.animation.core.tween(240, easing = androidx.compose.animation.core.FastOutSlowInEasing), label = "surfaceHold")
    LaunchedEffect(holdSurface) {
        if (!holdSurface) return@LaunchedEffect
        val idAtHold = state.current?.id
        kotlinx.coroutines.withTimeoutOrNull(HOLD_TIMEOUT_MS) { snapshotFlow { stateNow.current?.id to (stateNow.videoWidth > 0 && !stateNow.isBuffering) }.first { (id, ready) -> id != idAtHold && ready } }
        VideoUi.shortsClosing.first { !it } // selama animasi keluar Shorts permukaan tetap ditahan: video utama tidak boleh muncul di dalam layar Shorts yang sedang memudar
        kotlinx.coroutines.delay(90) // satu-dua frame agar frame pertama item baru tergambar sebelum permukaan ditampakkan
        VideoUi.surfaceHold.value = false
    }
    BackHandler(enabled = fullscreen && !inPip) { VideoUi.fullscreen.value = false }
    // Selama transisi layar penuh (hitam sebelum video siap): sentuhan dan Kembali tidak diteruskan ke Music di belakangnya.
    val blocking = pendingFull || (isFull && !settled && !inPip)
    BackHandler(enabled = blocking) { }

    var zoom by remember(state.current?.id) { mutableFloatStateOf(1f) }
    var panX by remember(state.current?.id) { mutableFloatStateOf(0f) }
    var panY by remember(state.current?.id) { mutableFloatStateOf(0f) }
    // Mengganti mode/rasio mengembalikan zoom dan geser.
    LaunchedEffect(scaleMode, aspect) { zoom = 1f; panX = 0f; panY = 0f }

    val feedback = rememberGestureFeedback()
    // Kecerahan yang diatur lewat gestur dikembalikan ke sistem begitu video berhenti.
    LaunchedEffect(state.isVideo) { if (!state.isVideo) activity?.setWindowBrightness(-1f) }
    // Media Feed: progres transformasi dibaca di sini (recomposition per frame selama gesture setara animasi pegas yang sudah ada); kotak video bergerak langsung antara kotak sampul dan slot mini feed.
    val feedP = VideoUi.feedProgress.floatValue
    val feedMini by VideoUi.feedMiniBounds.collectAsStateWithLifecycle()
    val feedLayout by VideoUi.feedLayout.collectAsStateWithLifecycle()
    val feedSpec = com.localify.app.domain.feed.MiniLayout.compute(androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.toFloat(), feedLayout)
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val cw = constraints.maxWidth.toFloat()
        val ch = constraints.maxHeight.toFloat()
        val margin = with(density) { 12.dp.toPx() }
        val miniW = with(density) { 160.dp.toPx() }
        val miniH = with(density) { 90.dp.toPx() }
        val inset = with(density) { bottomInset.toPx() }
        val defaultMini = Rect(cw - miniW - margin, ch - inset - margin - miniH, cw - margin, ch - inset - margin)
        // Penempatan adaptif jendela mini: mengikuti kemunculan section Playlist Video di Home (tepi atas section yang terlihat); lihat MiniPlacement.
        val clearAreas by VideoUi.keepClear.collectAsStateWithLifecycle()
        val topSafe = androidx.compose.foundation.layout.WindowInsets.Companion.statusBars.getTop(density).toFloat()
        // Area di luar layar secara MENDATAR (mis. section Home yang sedang digeser keluar oleh Media Feed Home) tidak menghalangi.
        val sectionTop = clearAreas.values.filter { it.bottom > topSafe && it.top < ch - inset && it.right > 0f && it.left < cw }.minOfOrNull { it.top }
        val placed = remember(sectionTop, cw, ch, inset, topSafe) {
            com.localify.app.domain.video.MiniPlacement.follow(com.localify.app.domain.video.PRect(0f, topSafe, cw, ch - inset), miniW, miniH, margin, sectionTop)
        }
        val miniHidden = placed == null
        val mini = placed?.let { Rect(it.left, it.top, it.right, it.bottom) } ?: defaultMini
        // Jendela mini bebas dilaporkan agar tombol Kembali immersive tidak tertutup (hanya saat benar-benar tampil sebagai jendela mini).
        val miniShown = !isFull && !(feedP > 0.001f && inline != null && feedMini != null) && inline == null
        LaunchedEffect(miniShown, mini, miniHidden) { VideoUi.miniWindowBounds.value = if (miniShown && !miniHidden) mini else null }
        val miniAlpha by androidx.compose.animation.core.animateFloatAsState(if (miniHidden && miniShown) 0f else 1f, androidx.compose.animation.core.tween(180), label = "miniAlpha")
        androidx.compose.runtime.DisposableEffect(Unit) { onDispose { VideoUi.miniWindowBounds.value = null } }
        // Selama transformasi Media Feed (p > 0) rect mengikuti jari secara langsung (tanpa pegas tambahan); p kembali 0 = rect = kotak sampul.
        val feedDriven = feedP > 0.001f && inline != null && feedMini != null && !isFull
        // Minimize/buka Sedang Diputar: kotak video mengecil dan berpindah ke jendela mini (PiP) mengikuti progres yang sama dengan lapisan NP (rect mengikuti jari tanpa pegas tambahan); aspek video dijaga oleh VideoSurface (letterbox) di setiap ukuran.
        val minQ = VideoUi.minimizeProgress.floatValue
        val minDriven = minQ > 0.001f && inline != null && !isFull && !feedDriven
        val target = when {
            isFull -> Rect(0f, 0f, cw, ch)
            feedDriven -> androidx.compose.ui.geometry.lerp(inline!!, feedMini!!, feedP)
            minDriven -> androidx.compose.ui.geometry.lerp(inline!!, mini, minQ)
            inline != null -> inline!!
            else -> mini
        }
        // Masuk/keluar PiP: jendela diubah ukurannya oleh sistem; rect video langsung ditempatkan (tanpa tween/pegas internal) agar tidak ada dua animasi yang berebut tampilan video.
        val pipSnap = inPip || pipSettling
        val rect by animateRectAsState(target, animationSpec = if (pipSnap) androidx.compose.animation.core.snap() else if (settled && fullAnim) androidx.compose.animation.core.tween(FULL_ANIM_MS, easing = androidx.compose.animation.core.FastOutSlowInEasing) else if (settled && !feedDriven && !minDriven) androidx.compose.animation.core.spring() else androidx.compose.animation.core.snap(), label = "videoRect")
        val corner by androidx.compose.animation.core.animateDpAsState(if (isFull) 0.dp else 12.dp, if (pipSnap) androidx.compose.animation.core.snap() else androidx.compose.animation.core.tween(FULL_ANIM_MS, easing = androidx.compose.animation.core.FastOutSlowInEasing), label = "videoCorner")
        val shape = RoundedCornerShape(corner)
        Box(
            Modifier
                .offset { IntOffset(rect.left.roundToInt(), rect.top.roundToInt()) }
                .graphicsLayer {
                    alpha = (if (inPip || isFull) 1f else contentAlpha) * (if (miniShown) miniAlpha else 1f)
                    // Sesi Shorts: satu progres (VideoUi.shortsReveal) memudarkan dan menskalakan halus layar penuh masuk/keluar, terlepas dari rect dan pemasangan Host.
                    if (shortsNow && !inPip) {
                        val r = VideoUi.shortsReveal.floatValue
                        if (hasShortsOrigin) { alpha *= ((r - 0.8f) / 0.2f).coerceIn(0f, 1f) } // feed tetap terlihat di sekitar kartu yang membesar; layar penuh baru menyala saat kartu hampir memenuhi layar (tanpa kilatan hitam di belakang kartu)
                        else { alpha *= r; val sc = 0.96f + 0.04f * r; scaleX = sc; scaleY = sc } // fallback tanpa kartu: fade + skala halus
                    }
                }
                .size(with(density) { rect.width.toDp() }, with(density) { rect.height.toDp() })
                .clip(shape)
                .drawBehind { drawRect(Color.Black, alpha = if (isFull) VideoUi.feedFlyBg.floatValue else 1f) }
                .then(if (blocking || (shortsNow && isFull && !inPip)) Modifier.pointerInput(Unit) { awaitPointerEventScope { while (true) { awaitPointerEvent().changes.forEach { it.consume() } } } } else Modifier)
        ) {
            // Seluruh kotak video muncul perlahan (fade) setelah tujuan dan frame video siap; sebelumnya tampilan Music tetap terlihat sehingga tidak ada kilatan hitam.
            // Shorts: thumbnail item tetangga ikut terlihat dan bergerak bersama video aktif selama geser (seperti YouTube Shorts).
            if (shortsNow && isFull && !inPip) ShortsPeek(state, rect.width, rect.height, scaleMode, aspect.value, viewModel)
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = if (isFull && !inPip) contentAlpha else 1f; if (isFull) translationY = VideoUi.shortsSlide.floatValue }) {
            VideoSurface(
                state = state, mode = scaleMode, aspect = aspect, zoom = zoom, panX = panX, panY = panY,
                viewModel = viewModel, modifier = Modifier.fillMaxSize().graphicsLayer { alpha = surfaceAlpha }
            )
            // Shorts: setelah geser, frame pertama item baru (dari cache halaman tetangga) menutupi video sampai frame sungguhan tergambar; ikut bergeser bila langsung digeser lagi.
            if (shortsNow && isFull && !inPip) ShortsCover(state, rect.width, rect.height, scaleMode, aspect.value)
            // Visualizer video: di atas gambar, di bawah subtitle dan kontrol; menyisakan zona aman agar tidak menutupi keduanya.
            val hudNow by VideoUi.hudVisible.collectAsStateWithLifecycle()
            var dockLift by androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
            // Persegi gambar video di dalam kotak ini (piksel): dipakai Visualizer dan menempatkan subtitle di dalam bingkai gambar.
            val (picW, picH) = VideoScale.displaySize(state.videoWidth, state.videoHeight, state.videoPixelRatio, state.videoRotation)
            val picRect = if (picW > 0f && picH > 0f && !state.audioOnly) VideoScale.layout(rect.width, rect.height, picW, picH, scaleMode, aspect.value, zoom, panX, panY).let { androidx.compose.ui.geometry.Rect(it.offsetX, it.offsetY, it.offsetX + it.width, it.offsetY + it.height) } else null
            if (!inPip && state.isVideo && (isFull || inline != null)) { // juga saat feed terbuka: Visualizer video tetap tampil di jendela mini feed
                // Persegi gambar video di dalam kotak ini (piksel), untuk posisi "di luar gambar video".
                val (pvw, pvh) = VideoScale.displaySize(state.videoWidth, state.videoHeight, state.videoPixelRatio, state.videoRotation)
                val pic = if (pvw > 0f && pvh > 0f && !state.audioOnly) VideoScale.layout(rect.width, rect.height, pvw, pvh, scaleMode, aspect.value, zoom, panX, panY).let { androidx.compose.ui.geometry.Rect(it.offsetX, it.offsetY, it.offsetX + it.width, it.offsetY + it.height) } else null
                com.localify.app.feature.player.VisualizerOverlay(
                    player = com.localify.app.domain.playback.VisualizerPlayer.VIDEO, slot = com.localify.app.domain.playback.VisualizerSlot.VIDEO, picture = pic,
                    playing = state.isPlaying,
                    fallbackColor = androidx.compose.material3.MaterialTheme.colorScheme.primary.copy(alpha = 0.9f), artworkPath = null,
                    insetTop = if (fullscreen) 56.dp else 0.dp, insetBottom = if (fullscreen) 150.dp else (44f - 41f * feedP.coerceIn(0f, 1f)).dp, // jendela mini feed: mentok ke bawah (di atas garis progres 3 dp)
                    controlsBottom = if (fullscreen) 0.dp else (44f * (1f - feedP.coerceIn(0f, 1f))).dp, hudVisible = fullscreen && hudNow, windowInsets = fullscreen,
                    onSubtitleLift = { dockLift = it }
                )
            }
            // Subtitle digambar sendiri di atas gambar dan di bawah kontrol; tidak di jendela mini.
            if (isFull || inline != null) {
                val hud by VideoUi.hudVisible.collectAsStateWithLifecycle()
                SubtitleLayer(scale = if (inPip) 0.5f else if (isFull) 1f else if (feedP > 0.5f) 0.5f else 0.6f, liftDp = if (fullscreen && hud && !inPip) 112 else if (!inPip) dockLift.toInt() else 0, picture = picRect)
            }
            if (state.isBuffering) {
                CircularProgressIndicator(Modifier.align(Alignment.Center).size(if (isFull) 40.dp else 24.dp), color = Color.White)
            }
            when {
                inPip || pendingFull -> Unit
                fullscreen -> FullscreenControls(
                    viewModel = viewModel, state = state, mode = scaleMode, aspect = aspect,
                    zoom = zoom, panX = panX, panY = panY, feedback = feedback,
                    onTransform = { z, px, py -> if (!shortsLocked) { zoom = z; panX = px; panY = py } }
                )
                inline != null && feedP > 0.01f -> FeedMiniOverlay(viewModel, state, feedSpec)
                inline != null -> InlineLayer(
                    viewModel, state, scaleMode, aspect, feedback, zoom, panX, panY,
                    onTransform = { z, px, py -> if (!shortsLocked) { zoom = z; panX = px; panY = py } }
                )
                else -> MiniControls(viewModel, enabled = !(miniHidden && miniShown))
            }
            // Indikator gestur di tepi/tengah, di atas semua mode (tidak menimpa baris kontrol).
            GestureIndicators(feedback)
            }
        }
    }
}

@Composable
private fun VideoSurface(
    state: PlaybackState, mode: VideoScaleMode, aspect: VideoAspectPreset,
    zoom: Float, panX: Float, panY: Float, viewModel: VideoPlayerViewModel, modifier: Modifier
) {
    val density = LocalDensity.current
    BoxWithConstraints(modifier.clip(RectangleShape)) {
        val cw = constraints.maxWidth.toFloat()
        val ch = constraints.maxHeight.toFloat()
        // Selama sumber dimuat ulang (mis. audio eksternal ditambah atau dihapus) ukuran video sesaat 0; pakai ukuran terakhir yang valid supaya gambar tidak melebar memenuhi layar.
        val shown = VideoScale.displaySize(state.videoWidth, state.videoHeight, state.videoPixelRatio, state.videoRotation)
        val lastSize = remember { floatArrayOf(0f, 0f) }
        if (shown.first > 0f && shown.second > 0f) { lastSize[0] = shown.first; lastSize[1] = shown.second }
        val (vw, vh) = if (shown.first > 0f && shown.second > 0f) shown else (lastSize[0] to lastSize[1])
        val r = VideoScale.layout(cw, ch, vw, vh, mode, aspect.value, zoom, panX, panY)
        if (state.audioOnly) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.Headphones, contentDescription = "Mode audio saja", tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(48.dp))
            }
        } else {
            // Ukuran video bisa LEBIH BESAR dari wadah (Potong, 100%, zoom). Modifier.size akan memotongnya ke batas wadah
            // sementara offset tetap diterapkan, sehingga gambar menyempit dan bergeser keluar layar. Karena itu ukuran dan
            // posisi dipasang manual: dipaksa ke ukuran sebenarnya dan ditaruh persis di (offsetX, offsetY); wadah memotongnya.
            AndroidView(
                factory = { ctx -> TextureView(ctx).also { viewModel.attachTexture(it) } },
                onRelease = { viewModel.detachTexture(it) },
                modifier = Modifier.layout { measurable, constraints ->
                    val placeable = measurable.measure(
                        androidx.compose.ui.unit.Constraints.fixed(r.width.roundToInt().coerceAtLeast(1), r.height.roundToInt().coerceAtLeast(1))
                    )
                    layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(r.offsetX.roundToInt(), r.offsetY.roundToInt()) }
                }
            )
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.InlineLayer(
    viewModel: VideoPlayerViewModel, state: PlaybackState, mode: VideoScaleMode, aspect: VideoAspectPreset, feedback: GestureFeedback,
    zoom: Float, panX: Float, panY: Float, onTransform: (Float, Float, Float) -> Unit
) {
    var showViz by remember { mutableStateOf(false) }
    var showScale by remember { mutableStateOf(false) }
    var showEnhance by remember { mutableStateOf(false) }
    var showAiSubtitle by remember { mutableStateOf(false) }
    val activity = LocalContext.current.findMainActivity()
    val skip by viewModel.seek.collectAsStateWithLifecycle()
    var lastSkipTarget by remember { mutableStateOf<Long?>(null) }
    var lastSkipAt by remember { mutableStateOf(0L) }
    // Auto-hide 4 tombol di sudut kotak (subtitle AI, Visualizer, skala, layar penuh): pola sama dengan Previous/Play/Next di Media Feed (FeedMiniOverlay) - tampil saat ada sentuhan di kotak
    // (pengamat pass Initial, tidak mengonsumsi, jadi gestur lain utuh), hilang 5 dtk tanpa interaksi. Sentuhan pertama pada tombol tersembunyi hanya memunculkannya (armed).
    var chipsShown by remember { mutableStateOf(true) }
    var touching by remember { mutableStateOf(false) }
    var tick by remember { mutableStateOf(0) }
    val armed = remember { booleanArrayOf(true) }
    val sheetOpen = showViz || showScale || showAiSubtitle || showEnhance
    LaunchedEffect(tick, touching, sheetOpen, state.current?.id) {
        if (touching || sheetOpen) { chipsShown = true; return@LaunchedEffect }
        kotlinx.coroutines.delay(5_000L)
        chipsShown = false
    }
    val chipAlpha by androidx.compose.animation.core.animateFloatAsState(if (chipsShown) 1f else 0f, androidx.compose.animation.core.tween(if (chipsShown) 180 else 320), label = "inlineChips")
    Box(Modifier.fillMaxSize().pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial)
            armed[0] = chipsShown; touching = true; chipsShown = true
            do { val ev = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial) } while (ev.changes.any { it.pressed })
            touching = false; tick++
        }
    }) {
    // Di kotak Sedang Diputar: geser tegak kiri = kecerahan, kanan = volume; geser mendatar = seek; ketuk dua kali kiri/kanan = lompat mundur/maju
    // (interval dari Pengaturan), tengah = layar penuh. Seek presisi berlaku global di pemutar.
    Box(
        Modifier.fillMaxSize().videoGestures(
            activity = activity, state = state, zoom = zoom, panX = panX, panY = panY, feedback = feedback,
            allowSeek = true, allowZoom = true, onTransform = onTransform, settings = viewModel.gestures.collectAsStateWithLifecycle().value,
            subtitle = rememberSubtitleGestures(),
            zone = { p, w, h -> outsideVideo(p, w, h, state, mode, aspect, zoom, panX, panY) },
            zoneSwipeUp = true,
            onZoneSwipe = { VideoUi.fullscreen.value = true },
            onSeek = { viewModel.seekTo(it) },
            onSeekLive = { viewModel.seekTo(it) },
            onDoubleTap = { o, w ->
                val now = android.os.SystemClock.elapsedRealtime()
                when {
                    o.x < w / 3f || o.x > w * 2f / 3f -> {
                        val delta = if (o.x < w / 3f) -skip.skipMs else skip.skipMs
                        // Posisi langsung pemutar; ketukan beruntun menumpuk dari tujuan sebelumnya.
                        val t = com.localify.app.domain.video.SkipMath.target(viewModel.currentPositionMs(), lastSkipTarget, lastSkipAt, now, delta, state.durationMs)
                        lastSkipTarget = t; lastSkipAt = now
                        viewModel.seekTo(t); feedback.show(GestureKind.INFO, 0f, (if (delta < 0) "-" else "+") + "${skip.skipSeconds} dtk")
                    }
                    else -> VideoUi.fullscreen.value = true
                }
            }
        )
    )
    val chip = Modifier.graphicsLayer { alpha = chipAlpha }.padding(6.dp).background(Color.Black.copy(alpha = 0.5f), RoundedCornerShape(50)).size(36.dp)
    ScaleButton(
        chip.align(Alignment.BottomStart), Color.White,
        onCycle = { if (armed[0]) { val m = mode.next(); viewModel.setScale(m, aspect); feedback.show(GestureKind.INFO, 0f, m.label) } },
        onLongPress = { if (armed[0]) showScale = true }
    )
    // Pojok kanan bawah: Peningkat Video (ketuk = ON/OFF, tahan = pengaturan; sama seperti Visualizer). Layar penuh tetap lewat ketuk dua kali tengah, geser ke atas dari area di luar video, dan HUD.
    EnhanceHudButton(
        onOpenSettings = { showEnhance = true }, iconMod = chip.align(Alignment.BottomEnd), ic = Modifier.size(22.dp),
        activeTint = androidx.compose.material3.MaterialTheme.colorScheme.primary, idleTint = Color.White, enabled = { armed[0] }
    )
    // Ikon Visualizer video: ketuk = ON/OFF langsung, tahan = pengaturan gaya (sistem Visualizer yang sama). Warna aktif mengikuti status sebenarnya.
    val vizVm: com.localify.app.feature.player.VisualizerViewModel = androidx.hilt.navigation.compose.hiltViewModel()
    val vizOn = vizVm.settings(com.localify.app.domain.playback.VisualizerPlayer.VIDEO).collectAsStateWithLifecycle().value.style != com.localify.app.domain.playback.VisualizerStyle.OFF
    com.localify.app.feature.player.VideoVisualizerChip(vizOn, onToggle = { if (armed[0]) vizVm.toggleVideo() }, onLongPress = { if (armed[0]) showViz = true }, modifier = Modifier.graphicsLayer { alpha = chipAlpha }.align(Alignment.TopEnd))
    // Chip "Buat subtitle AI": hanya di mode kotak (bukan layar penuh), untuk video yang punya gambar.
    if (!state.audioOnly) IconButton(onClick = { if (armed[0]) showAiSubtitle = true }, chip.align(Alignment.TopStart)) {
        Icon(Icons.Default.Subtitles, contentDescription = "Buat subtitle AI", tint = Color.White)
    }
    }
    if (showAiSubtitle) AiSubtitleSheet(onDismiss = { showAiSubtitle = false })
    if (showViz) com.localify.app.feature.player.VisualizerSheet(com.localify.app.domain.playback.VisualizerPlayer.VIDEO, onDismiss = { showViz = false })
    if (showEnhance) EnhanceWindow(onDismiss = { showEnhance = false }, sampleThumbnail = { state.current?.id?.let { viewModel.thumbnailPath(com.localify.app.domain.video.VideoMediaIds.videoIdOf(it)) } })
    if (showScale) VideoScaleDialog(mode, aspect, { m, a -> viewModel.setScale(m, a) }) { showScale = false }
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.MiniControls(viewModel: VideoPlayerViewModel, enabled: Boolean = true) {
    // Jendela mini: ketuk membuka layar Sedang Diputar; X menutup video.
    Box(Modifier.fillMaxSize().clickable(enabled = enabled) { VideoUi.openNowPlaying.value = true })
    IconButton(onClick = viewModel::close, Modifier.align(Alignment.TopEnd).size(32.dp), enabled = enabled) {
        Icon(Icons.Default.Close, contentDescription = "Tutup video", tint = Color.White)
    }
}


/** Durasi animasi masuk/keluar layar penuh (rect + sudut) dan batas waktu penahan permukaan saat sesi Shorts berganti. */
private const val FULL_ANIM_MS = 420
private const val HOLD_TIMEOUT_MS = 1000L

