@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.localify.app.feature.video

import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.draw.clip
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.windowInsetsPadding
import com.localify.app.domain.video.HudItem
import com.localify.app.domain.video.HudPlace
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.localify.app.core.design.Spacing
import com.localify.app.domain.model.PlaybackState
import com.localify.app.domain.model.RepeatMode
import com.localify.app.domain.video.VideoAspectPreset
import com.localify.app.domain.video.VideoPlayability
import com.localify.app.domain.video.VideoScale
import com.localify.app.domain.video.VideoScaleMode
import com.localify.app.navigation.LocalAppNavigator
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.systemGestures
import kotlin.math.roundToInt
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.layout.navigationBarsPadding

private val WHITE = Color.White

/**
 * Layar penuh ala MX Player: header (judul, baterai, jam, HW/SW), baris alat (kecepatan, audio saja, trek audio,
 * rotasi, ulang, equalizer), seek, dan kontrol bawah (kunci, sebelumnya, putar, berikutnya, skala, PiP).
 * Gestur memakai [videoGestures]: geser tegak kiri = kecerahan, kanan = volume (bilah di tepi, HUD tidak terganggu),
 * geser mendatar = seek, ketuk dua kali kiri/kanan = loncat (bisa diatur, bawaan 10 dtk) dan tengah = putar/jeda, cubit = zoom.
 * Tombol skala: ketuk = mode berikutnya, tahan = dialog. Terkunci: gestur mati.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun BoxScope.FullscreenControls(
    viewModel: VideoPlayerViewModel,
    state: PlaybackState,
    mode: VideoScaleMode,
    aspect: VideoAspectPreset,
    zoom: Float,
    panX: Float,
    panY: Float,
    feedback: GestureFeedback,
    onTransform: (zoom: Float, panX: Float, panY: Float) -> Unit
) {
    val ctx = LocalContext.current
    val view = androidx.compose.ui.platform.LocalView.current
    val activity = remember(ctx) { ctx.findMainActivity() }
    val navigator = LocalAppNavigator.current

    // Shorts dari Media Feed Home: mulai tanpa HUD (mekanisme ketuk + sembunyi otomatis yang sama). Selain itu HUD tampil saat masuk seperti sebelumnya.
    var controlsVisible by remember { mutableStateOf(!(VideoUi.shortsMode.value && VideoUi.shortsQuietHud)) }
    var locked by remember { mutableStateOf(false) }
    // Preferensi tampilan HUD: durasi tampil, lipatan baris alat, item yang disembunyikan; tinggi blok HUD bawah dipakai panel kecepatan agar tidak menutupinya.
    val ui = com.localify.app.core.window.UiPrefs
    val hudSeconds by ui.hudSeconds.collectAsStateWithLifecycle()
    val toolsCollapsed by ui.toolsCollapsed.collectAsStateWithLifecycle()
    val placements by ui.placements.collectAsStateWithLifecycle()
    val sides by ui.sides.collectAsStateWithLifecycle()
    // Slider menampilkan nilai yang berlaku: pilihan pengguna bila ada, selain itu bawaan dialog per mode tema (terang 96%, gelap 94%).
    val customWindowAlpha by ui.windowAlphaCustom.collectAsStateWithLifecycle()
    val windowAlpha = customWindowAlpha ?: com.localify.app.domain.ui.WindowAlpha.defaultAlpha(com.localify.app.domain.ui.WindowRole.DIALOG, com.localify.app.core.window.isThemeDark())
    val remainingShow by ui.remainingShow.collectAsStateWithLifecycle()
    val remainingPos by ui.remainingPos.collectAsStateWithLifecycle()
    val remainingSp by ui.remainingSp.collectAsStateWithLifecycle()
    var hudBottomPx by remember { mutableIntStateOf(0) }
    var speedPanelPx by remember { mutableIntStateOf(0) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val screenWidthDp = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp
    val hudScale = com.localify.app.domain.video.HudBottomLayout.scaleFor(screenWidthDp - 32f)
    val backgroundPlay by VideoUi.backgroundPlay.collectAsStateWithLifecycle()
    val orientation by VideoUi.orientationMode.collectAsStateWithLifecycle() // 0 otomatis, 1 lanskap, 2 potret; milik VideoUi supaya bertahan saat PiP dan Activity dibuat ulang
    var showScale by remember { mutableStateOf(false) }
    var speedMenu by remember { mutableStateOf(false) }
    var trackMenu by remember { mutableStateOf(false) }
    var moreMenu by remember { mutableStateOf(false) }
    var showInfo by remember { mutableStateOf(false) }
    var showEq by remember { mutableStateOf(false) }
    var showSubtitle by remember { mutableStateOf(false) }
    var showBookmark by remember { mutableStateOf(false) }
    var showViz by remember { mutableStateOf(false) }
    // Status Visualizer video untuk warna dan ketuk ON/OFF ikon HUD (sistem dan pengaturan Visualizer yang sama).
    val vizVm: com.localify.app.feature.player.VisualizerViewModel = androidx.hilt.navigation.compose.hiltViewModel()
    val vizOn = vizVm.settings(com.localify.app.domain.playback.VisualizerPlayer.VIDEO).collectAsStateWithLifecycle().value.style != com.localify.app.domain.playback.VisualizerStyle.OFF
    var showEnhance by remember { mutableStateOf(false) }
    val skip by viewModel.seek.collectAsStateWithLifecycle()
    // Mode Shorts (dari rak Shorts di Media Feed): geser tegak = Shorts berikutnya/sebelumnya; kecerahan dan volume lewat geser tegak dimatikan agar tidak bentrok.
    val shorts by VideoUi.shortsMode.collectAsStateWithLifecycle()
    val slideScope = androidx.compose.runtime.rememberCoroutineScope()
    val slide = remember { ShortsSlide(slideScope) }
    val latestState by androidx.compose.runtime.rememberUpdatedState(state)
    val currentIdNow = { latestState.current?.id }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { VideoUi.shortsSlide.floatValue = 0f } }
    // Auto-Next Shorts: mulai geser keluar ke atas (animasi yang sama dengan geser manual) tepat sebelum video habis; item berikutnya sudah di antrean pemutar (disiapkan ExoPlayer), jadi masuk dari bawah tanpa frame kosong.
    val rootHeightPx = androidx.compose.ui.platform.LocalView.current.height.toFloat()
    androidx.compose.runtime.LaunchedEffect(shorts) {
        if (!shorts) return@LaunchedEffect
        var firedFor: String? = null
        while (true) {
            val st = latestState
            val id = st.current?.id
            if (id != firedFor) firedFor = null // item berganti (otomatis atau manual): pemicu untuk item baru siap lagi
            val remaining = st.durationMs - viewModel.currentPositionMs()
            if (ShortsSlide.autoAdvanceDue(remaining, st.durationMs, st.hasNext, st.isPlaying, st.repeatMode == com.localify.app.domain.model.RepeatMode.ONE, firedFor != null && firedFor == id) && !slide.busy) {
                firedFor = id
                // next() hanya bila pemutar belum pindah sendiri di akhir video (mencegah lompat dua item).
                slide.release(-1f, 0f, rootHeightPx, true, { if (currentIdNow() == id) { viewModel.next(); viewModel.resume() } }, currentIdNow, { viewModel.currentPositionMs() }, force = true)
            }
            // Jeda adaptif: jauh dari akhir tidur sampai ~1 dtk (bukan polling 40 ms); mendekati batas pemicu tidur persis sebesar sisanya.
            kotlinx.coroutines.delay(ShortsSlide.autoPollDelayMs(remaining, st.isPlaying))
        }
    }
    val baseGestureSettings by viewModel.gestures.collectAsStateWithLifecycle()
    val gestureSettings = if (shorts) baseGestureSettings.copy(brightness = false, volume = false, zoom = false) else baseGestureSettings
    val subtitleGestures = rememberSubtitleGestures()
    // Overlay rekomendasi: progres 0..1 mengikuti jari (state Compose dibaca hanya di fase gambar). Dibuka dengan swipe-up dari pita bawah saat HUD tersembunyi.
    var overlayProgress by remember { mutableFloatStateOf(0f) }
    var overlayJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val overlayConfig = androidx.compose.ui.platform.LocalConfiguration.current
    val overlayLandscape = overlayConfig.screenWidthDp > overlayConfig.screenHeightDp
    val overlayPanelDp = (overlayConfig.screenHeightDp * (if (overlayLandscape) 0.85f else 0.45f)).dp
    val overlayPanelPx = with(androidx.compose.ui.platform.LocalDensity.current) { overlayPanelDp.toPx() }
    val overlayOpen by remember { androidx.compose.runtime.derivedStateOf { overlayProgress > 0.001f } } // berubah hanya di batas buka/tutup (bukan tiap frame seret)
    val gestureBottomInsetPx = androidx.compose.foundation.layout.WindowInsets.Companion.systemGestures.getBottom(density) // inset gestur sistem di dasar layar (zona awal swipe-up berada di atasnya)
    val settleOverlay = { open: Boolean ->
        overlayJob?.cancel()
        overlayJob = slideScope.launch {
            androidx.compose.animation.core.animate(overlayProgress, if (open) 1f else 0f, animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.9f, stiffness = 380f)) { v, _ -> overlayProgress = v.coerceIn(0f, 1f) }
        }
    }
    // Terkunci atau sesi Shorts: overlay tidak boleh terbuka (dan ditutup bila sedang terbuka).
    LaunchedEffect(locked, shorts) { if (locked || shorts) { overlayJob?.cancel(); overlayProgress = 0f } }
    // Audio eksternal: pemilih dokumen sistem (tanpa permission baru); izin baca dijadikan persisten supaya video ini bisa memutarnya lagi nanti.
    val externalAudio by viewModel.externalAudio.collectAsStateWithLifecycle()
    // Pemilih berkas bawaan Localify (FilePickerDialog), bukan pemilih sistem.
    var showAudioPicker by remember { mutableStateOf(false) }
    val mediaFolder = remember(state.current?.uri) { com.localify.app.feature.files.MediaFolders.of(ctx, state.current?.uri) }
    var dragging by remember { mutableStateOf<Float?>(null) }
    DisposableEffect(Unit) { onDispose { viewModel.scrubCancel() } }
    // Keadaan sebelum ketuk dua kali terakhir (posisi; 0 = zona tengah putar/jeda, 1 = zona lompat) supaya ketuk ke-3 bisa membatalkannya.
    var dtPos by remember { mutableStateOf(0L) }
    var dtZone by remember { mutableStateOf(0) }
    // Ketukan dua kali beruntun menumpuk dari tujuan sebelumnya; acuan awal selalu posisi langsung pemutar (state hanya berganti tiap 500 ms).
    var lastSkipTarget by remember { mutableStateOf<Long?>(null) }
    var lastSkipAt by remember { mutableStateOf(0L) }
    val isLandscapeNow = {
        val sysLandscape = activity?.resources?.configuration?.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
        com.localify.app.domain.playback.OrientationPolicy.isLandscape(VideoUi.orientationMode.value, sysLandscape)
    }
    // Ulang A-B: berlaku hanya di layar penuh (dibersihkan saat keluar atau video berganti). Pemantau memeriksa posisi tiap 40 ms hanya saat A-B aktif dan memutar.
    val abRepeat by VideoUi.abRepeat.collectAsStateWithLifecycle()
    var showAb by remember { mutableStateOf(false) }
    LaunchedEffect(state.current?.id) { VideoUi.abRepeat.value = com.localify.app.domain.video.AbRepeat() }
    DisposableEffect(Unit) { onDispose { VideoUi.abRepeat.value = com.localify.app.domain.video.AbRepeat() } }
    LaunchedEffect(abRepeat, state.isPlaying, state.canSeek) {
        // Video tanpa indeks waktu tidak bisa di-seek: jangan mencoba melompat (sebelumnya seek ditolak berulang tiap 300 ms).
        if (!abRepeat.active || !state.isPlaying || !state.canSeek) return@LaunchedEffect
        while (true) {
            val target = abRepeat.loopTarget(viewModel.currentPositionMs())
            if (target != null) { viewModel.seekToLoopStart(target); delay(300) } else delay(40) // jeda singkat setelah lompat supaya posisi lama tidak memicu lompat ganda
        }
    }
    val menuOpen = speedMenu || trackMenu || moreMenu || showScale || showEq || showSubtitle || showBookmark || showViz || showInfo || showAudioPicker

    DisposableEffect(Unit) {
        // Immersive lewat pengelola tunggal: permintaan layar penuh video didaftarkan saat tampil dan dilepas saat keluar (perilaku sama seperti sebelumnya).
        val barsId = activity?.systemBars?.request(com.localify.app.domain.ui.ImmersivePage.VIDEO_FULLSCREEN)
        // Edge-to-edge: render sampai tepi layar termasuk area notch (setDecorFitsSystemWindows(false); tanpa itu DecorView menambahkan padding sebesar inset cutout) dan mode cutout SHORT_EDGES;
        // dikembalikan saat keluar. Perubahan jendela di-POST (bukan sinkron di dalam komposisi): mengubah insets/atribut jendela saat efek dijalankan memicu tata letak ulang di tengah fase
        // komposisi/lookahead (SharedTransitionLayout) dan menyebabkan crash "Placement happened before lookahead" ketika Kembali ditekan.
        FullscreenWindow.enter(activity?.window, view)
        onDispose {
            FullscreenWindow.exit(activity?.window, view)
            activity?.systemBars?.setHudPeek(false)
            activity?.systemBars?.setStatusPeek(false)
            if (barsId != null) activity?.systemBars?.release(barsId)
        }
    }
    // Subtitle ikut naik selagi bilah kontrol tampil.
    LaunchedEffect(shorts, controlsVisible) { if (shorts && controlsVisible) controlsVisible = false } // HUD lama tidak pernah tampil di sesi Shorts (diganti ShortsHud)
    LaunchedEffect(controlsVisible, locked) { VideoUi.hudVisible.value = controlsVisible && !locked }
    // Bar sistem mengikuti HUD (bukan Shorts): HUD tampil -> status bar + navigation bar tampil; HUD hilang/terkunci -> kembali immersive. Satu sumber: controlsVisible yang sama dengan auto-hide.
    LaunchedEffect(controlsVisible, locked, shorts) { activity?.systemBars?.setHudPeek(controlsVisible && !locked && !shorts) }
    LaunchedEffect(shorts, locked) { activity?.systemBars?.setStatusPeek(shorts && !locked) } // Shorts: status bar tampil (bar navigasi tetap tersembunyi)
    // Pemutar pratinjau bilah waktu tetap siap selama layar penuh terbuka (bilah waktu ikut dibuat ulang tiap HUD muncul).
    // Tidak di Shorts: tiap geser ke video berikutnya akan menyiapkan dekoder baru tanpa perlu.
    if (!shorts) SeekPreviewKeeper(state.current?.uri.orEmpty())
    DisposableEffect(Unit) { onDispose { VideoUi.hudVisible.value = false } }
    // HUD tidak menghilang selagi gestur berlangsung; gestur sendiri tidak memunculkan atau menyembunyikan HUD.
    // Selama jari menyentuh layar saat HUD tampil (tombol, geser baris alat, slider, dll.) HUD tidak boleh hilang walau lewat dari durasi tampil; hitungan durasi dimulai
    // lagi dari awal begitu jari terlepas (kunci efek berubah saat [hudTouching] kembali false).
    var hudTouching by remember { mutableStateOf(false) }
    LaunchedEffect(controlsVisible) { if (!controlsVisible) hudTouching = false }
    LaunchedEffect(controlsVisible, state.isPlaying, menuOpen, locked, feedback.active, dragging != null, hudSeconds, hudTouching) {
        if (controlsVisible && state.isPlaying && !menuOpen && !feedback.active && dragging == null && !hudTouching) { delay((hudSeconds * 1000f).toLong()); controlsVisible = false }
    }
    // Aksi yang dipakai tombol HUD dan menu ⋮ (satu sumber supaya keduanya selalu sama).
    val toggleBackground = {
        VideoUi.backgroundPlay.value = !backgroundPlay
        feedback.show(GestureKind.INFO, 0f, if (!backgroundPlay) "Putar di latar: hidup (lanjut saat diminimalkan)" else "Putar di latar: mati (jeda saat diminimalkan)")
    }
    val rotateScreen = {
        val o = if (orientation == 1) 2 else 1
        VideoUi.orientationMode.value = o
        feedback.show(GestureKind.INFO, 0f, if (o == 1) "Lanskap" else "Potret")
    }
    val lockScreen = { locked = true; controlsVisible = false; feedback.show(GestureKind.INFO, 0f, "Terkunci") }
    val cycleScale = { val m = mode.next(); viewModel.setScale(m, aspect); feedback.show(GestureKind.INFO, 0f, m.label) }

    // Lapisan gestur (di bawah kontrol). Induknya (Host) bergeser lewat graphicsLayer.translationY saat Shorts digeser, sehingga posisi sentuh LOKAL ikut berubah tiap kali
    // layer bergeser (umpan balik = getar). Geseran Shorts karena itu dihitung dalam koordinat LAYAR: posisi lokal + posisi node di root (sudah memuat translasi layer).
    val gestureCoords = remember { arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(1) }
    // Ikon putar/jeda sesaat: state di sini (bukan di ShortsHud) agar tidak muncul lagi saat HUD dikomposisi ulang ketika pindah item.
    var shortsFlashSeq by remember { mutableIntStateOf(0) }
    var shortsFlash by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(shortsFlashSeq) { if (shortsFlashSeq > 0) { delay(650); shortsFlash = null } }
    Box(
        Modifier.fillMaxSize()
            .onGloballyPositioned { gestureCoords[0] = it }
            .then(
                if (!shorts) Modifier else Modifier.pointerInput(state.hasNext, state.hasPrevious) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                        if (slide.busy) { do { val ev = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial) } while (ev.changes.any { it.pressed }); return@awaitEachGesture }
                        val tracker = androidx.compose.ui.input.pointer.util.VelocityTracker()
                        fun screenY(local: Float): Float = local + (gestureCoords[0]?.takeIf { it.isAttached }?.positionInRoot()?.y ?: 0f)
                        val downY = screenY(down.position.y)
                        tracker.addPosition(down.uptimeMillis, androidx.compose.ui.geometry.Offset(down.position.x, downY))
                        var dx = 0f; var dy = 0f; var vertical = false
                        do {
                            val ev = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                            val c = ev.changes.firstOrNull() ?: break
                            val cy = screenY(c.position.y)
                            tracker.addPosition(c.uptimeMillis, androidx.compose.ui.geometry.Offset(c.position.x, cy))
                            dx = c.position.x - down.position.x; dy = cy - downY
                            if (!vertical && abs(dy) > viewConfiguration.touchSlop && abs(dy) > 2f * abs(dx)) vertical = true
                            if (vertical) { slide.noteSwipe(); c.consume(); slide.drag(dy, if (dy < 0f) state.hasNext else state.hasPrevious) } // dikonsumsi + ditandai: ujung geseran tidak boleh terbaca sebagai ketukan
                        } while (ev.changes.any { it.pressed })
                        if (vertical) {
                            val goesUp = dy < 0f
                            val has = if (goesUp) state.hasNext else state.hasPrevious
                            slide.release(dy, tracker.calculateVelocity().y, size.height.toFloat(), has, { if (goesUp) viewModel.next() else viewModel.previousItem(); viewModel.resume() }, { currentIdNow() }, { viewModel.currentPositionMs() })
                            if (!has) feedback.show(GestureKind.INFO, 0f, if (goesUp) "Ujung antrean Shorts" else "Awal antrean Shorts")
                        }
                    }
                }
            )
            // Swipe-up overlay rekomendasi: hanya bila HUD tersembunyi, tidak terkunci, bukan Shorts/PiP, dan sentuhan awal di pita bawah tepat di atas inset gestur sistem
            // (bukan di tepi navigasi sistem) dan bukan di teks subtitle. Dipasang di luar videoGestures (pass Initial): setelah gerak ke atas yang jelas, perubahan dikonsumsi
            // sehingga tidak ada gestur video lain yang ikut bereaksi; gerak lain (mendatar, diagonal, ke bawah) dilepas ke gestur video seperti biasa.
            .pointerInput(locked, shorts, gestureBottomInsetPx) {
                if (locked || shorts) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                    val inset = gestureBottomInsetPx.toFloat()
                    val band = 96.dp.toPx()
                    if (!com.localify.app.domain.video.RecommendationOverlayGesture.canStart(controlsVisible, locked, shorts, VideoPip.inPip.value, overlayProgress <= 0f)) return@awaitEachGesture
                    if (!com.localify.app.domain.video.RecommendationOverlayGesture.inStartZone(down.position.y, size.height.toFloat(), inset, band)) return@awaitEachGesture
                    if (subtitleGestures.bounds()?.contains(down.position) == true) return@awaitEachGesture
                    val slop = viewConfiguration.touchSlop
                    var tracking = false
                    do {
                        val ev = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                        val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                        if (ev.changes.count { it.pressed } >= 2) break // dua jari = cubit zoom, bukan overlay
                        val dx = c.position.x - down.position.x
                        val dy = c.position.y - down.position.y
                        if (!tracking && (abs(dx) > slop || abs(dy) > slop)) {
                            if (com.localify.app.domain.video.RecommendationOverlayGesture.isUpwardDrag(dx, dy)) { tracking = true; overlayJob?.cancel() } else break
                        }
                        if (tracking) {
                            overlayProgress = com.localify.app.domain.video.RecommendationOverlayGesture.progress(0f, dy + slop, overlayPanelPx)
                            ev.changes.forEach { it.consume() }
                        }
                    } while (ev.changes.any { it.pressed })
                    if (tracking) settleOverlay(com.localify.app.domain.video.RecommendationOverlayGesture.settlesOpen(overlayProgress))
                }
            }
            .videoGestures(
            activity = activity, state = state, zoom = zoom, panX = panX, panY = panY, feedback = feedback,
            gesturesEnabled = !locked, allowSeek = true, allowZoom = !shorts, // Shorts: skala terkunci Pas ke Layar, tanpa cubit zoom
            onTransform = onTransform, settings = gestureSettings, subtitle = subtitleGestures,
            // Ketuk 3x saat layar penuh lanskap (kunci Lanskap, atau Otomatis dengan HP lanskap): kembali Potret, tetap layar penuh.
            // Ketuk ke-2 sudah menjalankan ketuk dua kali (lompat/putar-jeda) tanpa jeda; ketuk ke-3 membatalkan efeknya lalu keluar dari lanskap.
            tripleActive = { gestureSettings.exitTap && isLandscapeNow() },
            onTripleTap = {
                if (isLandscapeNow()) {
                    if (dtZone == 0) viewModel.togglePlayPause() else viewModel.seekTo(dtPos)
                    VideoUi.orientationMode.value = com.localify.app.domain.playback.OrientationPolicy.PORTRAIT
                    feedback.show(GestureKind.INFO, 0f, "Potret")
                }
            },
            onSeek = { viewModel.seekTo(it) },
            onSeekLive = { viewModel.seekTo(it) },
            zone = { p, w, h -> outsideVideo(p, w, h, state, mode, aspect, zoom, panX, panY) },
            zoneSwipeUp = false,
            centerSwitch = !shorts, // sesi Shorts: zona tengah (pergantian mode) dinonaktifkan
            onZoneSwipe = { VideoUi.fullscreen.value = false },
            onTap = { if (shorts) { if (!slide.recentSwipe()) { shortsFlash = !state.isPlaying; shortsFlashSeq++; viewModel.togglePlayPause() } } else controlsVisible = !controlsVisible }, // Shorts: ketuk layar = putar/jeda (seperti YouTube Shorts); HUD Shorts selalu tampil
            onDoubleTap = { o, w ->
                val now = android.os.SystemClock.elapsedRealtime()
                val side = o.x < w / 3f || o.x > w * 2f / 3f
                // Acuan = posisi langsung pemutar; ketukan beruntun menumpuk dari tujuan sebelumnya. Posisi sebelum rangkaian disimpan untuk pembatalan ketuk ke-3.
                if (!com.localify.app.domain.video.SkipMath.isChained(lastSkipTarget, lastSkipAt, now)) dtPos = viewModel.currentPositionMs()
                dtZone = if (side) 1 else 0
                when {
                    !state.canSeek && side -> feedback.show(GestureKind.INFO, 0f, com.localify.app.domain.video.SeekAvailability.UNSUPPORTED_MESSAGE)
                    side -> {
                        val delta = if (o.x < w / 3f) -skip.skipMs else skip.skipMs
                        val t = com.localify.app.domain.video.SkipMath.target(viewModel.currentPositionMs(), lastSkipTarget, lastSkipAt, now, delta, state.durationMs)
                        lastSkipTarget = t; lastSkipAt = now
                        viewModel.seekTo(t); feedback.show(GestureKind.INFO, 0f, (if (delta < 0) "-" else "+") + "${skip.skipSeconds} dtk")
                    }
                    else -> viewModel.togglePlayPause()
                }
            }
        )
    )

    // Overlay rekomendasi di atas video dan gestur (tanpa mengubah ukuran video); di bawah HUD, yang tidak tampil selama overlay dipakai.
    if (!locked) {
        RecommendationOverlay(
            progress = { overlayProgress }, panelHeight = overlayPanelDp, panelHeightPx = overlayPanelPx, videoViewModel = viewModel,
            onDragBy = { dy -> overlayJob?.cancel(); overlayProgress = com.localify.app.domain.video.RecommendationOverlayGesture.progress(overlayProgress, dy, overlayPanelPx) },
            onSettle = { settleOverlay(com.localify.app.domain.video.RecommendationOverlayGesture.settlesOpen(overlayProgress)) },
            onClose = { settleOverlay(false) }
        )
    }

    // Kontrol (HUD, tombol, panel) diberi jarak notch; lapisan gestur di atas TIDAK, sehingga sentuhan di area sekitar notch tetap diterima.
    Box(Modifier.fillMaxSize().windowInsetsPadding(androidx.compose.foundation.layout.WindowInsets.displayCutout)) {
    if (locked) {
        if (controlsVisible) {
            IconButton(
                onClick = { locked = false; controlsVisible = true },
                Modifier.align(Alignment.BottomStart).padding(16.dp).background(Color.Black.copy(alpha = 0.5f), RoundedCornerShape(50))
            ) { Icon(Icons.Default.Lock, contentDescription = "Buka kunci", tint = WHITE) }
        }
        return
    }
    val videoId = state.current?.id?.let { com.localify.app.domain.video.VideoMediaIds.videoIdOf(it) }
    val playlistUiHud = com.localify.app.feature.playlist.LocalVideoPlaylistUi.current
    var heat by remember(videoId) { mutableStateOf(IntArray(com.localify.app.domain.video.ReplayHeat.BUCKETS)) }
    LaunchedEffect(videoId) { if (videoId != null) heat = viewModel.replayHeat(videoId) }
    val battery = rememberBatteryPercent()
    val clock = rememberClock()
    val swForced by viewModel.videoDecoderSw.collectAsStateWithLifecycle()
    // SW dipilih pengguna: tampilkan SW pasti (bukan perkiraan); selain itu perkiraan dari daftar dekoder perangkat.
    val decoder = remember(state.videoMime, swForced) { if (swForced && state.videoMime != null) "SW" else decoderLabel(state.videoMime) }
    // Satu tombol HUD untuk baris atas dan bawah (compact = ukuran 40 dp di baris bawah). Aksinya sama dengan di menu ⋮.
    val audioDisabled = state.audioTracks.isNotEmpty() && state.audioTracks.none { it.selected }
    val hudButton: @Composable (HudItem, Boolean) -> Unit = { item, compact ->
        val s = if (compact) hudScale else 1f
        val sz = (40f * s).dp
        val ic = Modifier.size((24f * s).dp)
        val iconMod = if (compact) Modifier.size(sz) else Modifier
        val textMod = if (compact) Modifier.size(sz) else Modifier
        val pad = androidx.compose.foundation.layout.PaddingValues(horizontal = if (compact) 0.dp else 10.dp)
        val textStyle = if (compact) MaterialTheme.typography.labelMedium else androidx.compose.material3.LocalTextStyle.current
        val primary = MaterialTheme.colorScheme.primary
        when (item) {
            HudItem.SPEED -> TextButton(onClick = { speedMenu = true }, textMod, contentPadding = pad) {
                Text(com.localify.app.domain.video.PlaybackSpeeds.label(state.speed).uppercase(), color = WHITE, maxLines = 1, softWrap = false, style = textStyle) // mis. 3.6X, 1.25X
            }
            // Ulang A-B (ala MX Player): ketuk membuka/menutup kartu kecil; hijau saat A atau B sudah diatur.
            HudItem.AB -> TextButton(onClick = { showAb = !showAb }, textMod, contentPadding = pad) {
                Text("A-B", color = if (abRepeat.a != null) primary else WHITE, maxLines = 1, softWrap = false, style = textStyle)
            }
            // Putar di latar: video tetap diputar saat aplikasi diminimalkan, tanpa PiP.
            HudItem.BACKGROUND -> IconButton(onClick = toggleBackground, iconMod) {
                Icon(Icons.Default.Headphones, contentDescription = "Putar di latar", modifier = ic, tint = if (backgroundPlay) primary else WHITE)
            }
            HudItem.AUDIO -> IconButton(onClick = { trackMenu = true }, iconMod) {
                Icon(Icons.Default.Audiotrack, contentDescription = "Audio", modifier = ic, tint = if (audioDisabled) primary else WHITE)
            }
            HudItem.ROTATE -> IconButton(onClick = rotateScreen, iconMod) {
                Icon(Icons.Default.ScreenRotation, contentDescription = "Putar layar", modifier = ic, tint = if (orientation != 2) primary else WHITE)
            }
            HudItem.SUBTITLE -> IconButton(onClick = { showSubtitle = true }, iconMod) { Icon(Icons.Default.Subtitles, contentDescription = "Subtitle", modifier = ic, tint = WHITE) }
            HudItem.EQUALIZER -> IconButton(onClick = { showEq = true }, iconMod) { Icon(Icons.Default.Equalizer, contentDescription = "Equalizer", modifier = ic, tint = WHITE) }
            // Visualizer: ketuk = ON/OFF langsung, tahan = pengaturan gaya (combinedClickable: tahan tidak memicu ketuk), hijau saat aktif. Pola ScaleButton.
            HudItem.VISUALIZER -> Box(
                iconMod.clip(androidx.compose.foundation.shape.CircleShape).combinedClickable(onClickLabel = "Visualizer hidup/mati", onLongClickLabel = "Pengaturan Visualizer", onClick = vizVm::toggleVideo, onLongClick = { showViz = true }),
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Default.GraphicEq, contentDescription = if (vizOn) "Visualizer hidup" else "Visualizer mati", modifier = ic, tint = if (vizOn) primary else WHITE) }
            HudItem.ENHANCE -> EnhanceHudButton({ showEnhance = true }, iconMod, ic, primary, WHITE)
            HudItem.LOCK -> IconButton(onClick = lockScreen, iconMod) { Icon(Icons.Default.LockOpen, contentDescription = "Kunci layar", modifier = ic, tint = WHITE) }
            HudItem.SCALE -> ScaleButton(Modifier.size(sz), WHITE, onCycle = cycleScale, onLongPress = { showScale = true }, iconSize = (24f * s).dp)
            HudItem.REPEAT -> IconButton(onClick = viewModel::cycleRepeat, iconMod) {
                Icon(
                    if (state.repeatMode == RepeatMode.ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                    contentDescription = "Ulangi", modifier = ic, tint = if (state.repeatMode != RepeatMode.OFF) primary else WHITE
                )
            }
            HudItem.PIP -> IconButton(onClick = { activity?.enterVideoPip() }, iconMod) { Icon(Icons.Default.PictureInPictureAlt, contentDescription = "Gambar dalam gambar", modifier = ic, tint = WHITE) }
            HudItem.PLAYLIST -> IconButton(onClick = { videoId?.let { playlistUiHud?.addToPlaylist(listOf(it)) } }, iconMod) {
                // Aksen bila video sudah ada di playlist (sama dengan ikon playlist di Sedang Diputar); putih bila belum.
                val inPl = videoId != null && playlistUiHud != null && videoId in playlistUiHud.inPlaylists
                Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = if (inPl) "Simpan ke playlist (sudah ada di playlist)" else "Simpan ke playlist", modifier = ic, tint = if (inPl) primary else WHITE)
            }
        }
    }

    // Remaining Time (gaya MX Player, "-12:35"): pojok kiri atas LAYAR (potret maupun landscape), overlay tanpa memengaruhi tata letak. Tampil selagi HUD tersembunyi; saat HUD tampil
    // disembunyikan (pojok itu dipakai judul HUD dan waktu sudah ada di bilah seek). Hanya dari state pemutar yang ada (tanpa timer/polling); tidak tampil bila durasi tidak diketahui.
    if (remainingShow && !shorts && !(controlsVisible && !locked) && !overlayOpen) { // Shorts: sisa waktu diganti garis progres di ShortsHud
        val text = com.localify.app.domain.video.RemainingTime.formatBoth(state.positionMs, state.durationMs)
        val cutoutLeft = androidx.compose.foundation.layout.WindowInsets.displayCutout.getLeft(density, androidx.compose.ui.unit.LayoutDirection.Ltr)
        val cutoutRight = androidx.compose.foundation.layout.WindowInsets.displayCutout.getRight(density, androidx.compose.ui.unit.LayoutDirection.Ltr)
        if (text != null) {
            Text(
                text, color = WHITE, fontSize = remainingSp.sp, maxLines = 1, softWrap = false,
                style = androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(Color.Black, blurRadius = 6f)), // tanpa latar: seperti MX Player, tetap terbaca di atas video
                // Ditarik ke tepi layar sebenarnya (ke dalam area notch): kontrol lain diberi jarak notch, tetapi sisa waktu memang berada di pojok paling kiri seperti MX Player.
                modifier = Modifier
                    .align(when (remainingPos) { com.localify.app.domain.video.RemainingPosition.TOP_LEFT -> Alignment.TopStart; com.localify.app.domain.video.RemainingPosition.TOP_RIGHT -> Alignment.TopEnd; com.localify.app.domain.video.RemainingPosition.BOTTOM_LEFT -> Alignment.BottomStart; else -> Alignment.BottomEnd })
                    .offset { IntOffset(if (remainingPos.isRight) cutoutRight else -cutoutLeft, 0) }
                    .then(if (remainingPos.isBottom) Modifier.navigationBarsPadding().padding(start = 8.dp, end = 8.dp, bottom = 8.dp) else Modifier.statusBarsPadding().padding(start = 8.dp, end = 8.dp, top = 2.dp))
            )
        }
    }
    if (shorts && !locked) {
        ShortsHud(
            title = state.current?.title.orEmpty(), flash = shortsFlash, positionMs = state.positionMs, durationMs = state.durationMs,
            muted = audioDisabled, favorite = videoId != null && playlistUiHud != null && videoId in playlistUiHud.shortsFavorites, // Favorit di Shorts = playlist Favorit Shorts (terpisah)
            inPlaylist = videoId != null && playlistUiHud != null && videoId in playlistUiHud.inPlaylists,
            vizOn = vizOn, onViz = vizVm::toggleVideo, onVizLong = { showViz = true }, onEqualizer = { showEq = true },
            enhanceButton = { EnhanceHudButton({ showEnhance = true }, Modifier.size(48.dp), Modifier.size(24.dp), MaterialTheme.colorScheme.primary, WHITE) }, // ketuk = ON/OFF, tahan = pengaturan
            onBack = { VideoUi.fullscreen.value = false }, onMute = { viewModel.setAudioDisabled(!audioDisabled) }, onMore = { moreMenu = true },
            onFavorite = { if (videoId != null && playlistUiHud != null) playlistUiHud.setShortsFavorite(videoId, videoId !in playlistUiHud.shortsFavorites) },
            onPlaylist = { videoId?.let { playlistUiHud?.addToPlaylist(listOf(it)) } },
            onInfo = { showInfo = true }
        )
    }
    // HUD muncul dan hilang dengan pudar halus (220 ms); komposisinya dilepas setelah animasi keluar selesai.
    androidx.compose.animation.AnimatedVisibility(
        visible = controlsVisible && !shorts, // Shorts memakai ShortsHud; HUD lama tidak boleh tampil (mis. di belakang dialog)
        enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(220)),
        exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(220))
    ) {
    Column(Modifier.fillMaxSize().then(HudTouchElement { hudTouching = it }).background(Color.Black.copy(alpha = 0.4f)).statusBarsPadding().navigationBarsPadding()) { // inset ikut bar sistem yang sedang tampil (0 saat tersembunyi)
        // Header
        Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
            Text(state.current?.title.orEmpty(), Modifier.weight(1f).padding(start = Spacing.sm), color = WHITE, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
            if (battery >= 0) Text("$battery%", color = WHITE, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 4.dp))
            Text(clock, color = WHITE, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 4.dp))
            if (decoder.isNotEmpty()) Text(decoder, color = WHITE, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 4.dp))
            IconButton(onClick = { moreMenu = true }) { Icon(Icons.Default.MoreVert, contentDescription = "Menu", tint = WHITE) }
        }
        // Baris alat: tombol panah di kiri melipat/membuka deretan ikon (geser keluar-masuk); item yang disembunyikan pengguna tidak tampil.
        // Tombol di baris ini dirapatkan (44 dp) agar tambahan tombol A-B tetap muat di layar Potret sempit.
        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalMinimumInteractiveComponentSize provides 44.dp) {
        Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.sm), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(0.dp)) {
            IconButton(onClick = { ui.setToolsCollapsed(!toolsCollapsed) }) {
                Icon(
                    if (toolsCollapsed) Icons.AutoMirrored.Filled.ArrowForward else Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = if (toolsCollapsed) "Buka baris alat" else "Sembunyikan baris alat", tint = WHITE
                )
            }
            // Lebar sisa dipakai deretan ikon; bila tidak muat, ikon paling kiri tergulung keluar (bisa digeser), ikon kanan tetap tampil.
            val toolsScroll = androidx.compose.foundation.rememberScrollState()
            LaunchedEffect(toolsScroll.maxValue) { toolsScroll.scrollTo(toolsScroll.maxValue) }
            androidx.compose.animation.AnimatedVisibility(
                modifier = Modifier.weight(1f, fill = false),
                visible = !toolsCollapsed,
                enter = androidx.compose.animation.expandHorizontally(androidx.compose.animation.core.tween(220)) + androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(220)),
                exit = androidx.compose.animation.shrinkHorizontally(androidx.compose.animation.core.tween(220)) + androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(220))
            ) {
            Row(Modifier.horizontalScroll(toolsScroll), verticalAlignment = Alignment.CenterVertically) {
            HudItem.entries.forEach { item -> HudSlot(placements[item] == HudPlace.TOP) { hudButton(item, false) } }
            if (kotlin.math.abs(zoom - 1f) > 0.01f) Text("${VideoScale.zoomPercent(zoom)}%", color = WHITE, style = MaterialTheme.typography.labelMedium)
            }
            }
        }
        }
        Spacer(Modifier.weight(1f))
        state.error?.let { Text(it, Modifier.fillMaxWidth().padding(horizontal = Spacing.md), color = MaterialTheme.colorScheme.error) }
        // Blok HUD bawah (bilah waktu + kontrol bawah); tingginya diukur supaya panel kecepatan duduk tepat di atasnya.
        Column(Modifier.onSizeChanged { hudBottomPx = it.height }.offset(y = if (androidx.compose.foundation.layout.WindowInsets.navigationBars.getBottom(density) > 0) 0.dp else 10.dp)) { // diturunkan 10 dp: bilah waktu dan kontrol lebih dekat ke tepi bawah
        // Bilah waktu: grafik "sering diulang", pratinjau adegan saat digeser
        VideoSeekBar(state, heat, dragging, onDragging = { if (dragging == null && it != null) viewModel.scrubStart(); dragging = it }, onSeek = { viewModel.scrubEnd(it) }, livePosition = { viewModel.currentPositionMs() },
            onSeekBlocked = { feedback.show(GestureKind.INFO, 0f, com.localify.app.domain.video.SeekAvailability.UNSUPPORTED_MESSAGE) })
        // Kontrol bawah: kunci (bila ditaruh di bawah) dan kembali tetap di ujung; prev/putar/next tepat di tengah (ukuran tetap). Item lain yang
        // ditaruh di bawah menempati ruang kosong kanan tengah, lalu kiri tengah; jumlahnya dibatasi kapasitas (HudBottomLayout), sisanya tidak tampil.
        BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = Spacing.md, vertical = 2.dp)) {
            val lockBottom = true // kunci layar saklek di pojok kiri bawah
            val (rightCap, leftCap) = com.localify.app.domain.video.HudBottomLayout.capacity(maxWidth.value, lockBottom)
            val half = maxWidth / 2
            val k = com.localify.app.domain.video.HudBottomLayout.scaleFor(maxWidth.value) // mode rotasi (lanskap): semua ikon baris bawah diperbesar
            val itemW = (com.localify.app.domain.video.HudBottomLayout.ITEM_DP * k).dp
            val bottomItems = HudItem.entries.filter { it != HudItem.LOCK && placements[it] == HudPlace.BOTTOM }
            val rightAll = bottomItems.filter { (sides[it] ?: it.defaultSide) == com.localify.app.domain.video.HudSide.RIGHT }
            val leftAll = bottomItems.filter { (sides[it] ?: it.defaultSide) == com.localify.app.domain.video.HudSide.LEFT }
            val right = rightAll.takeLast(minOf(rightAll.size, rightCap))
            val left = leftAll.takeLast(minOf(leftAll.size, leftCap))
            androidx.compose.animation.AnimatedVisibility(lockBottom, Modifier.align(Alignment.CenterStart), enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(220)), exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(220))) { hudButton(HudItem.LOCK, true) }
            // Ikon kiri mentok ke tepi kiri tepat setelah tombol kunci; ikon kanan mentok ke tepi kanan (sebelum tombol kembali).
            Row(Modifier.align(Alignment.CenterStart).padding(start = itemW), verticalAlignment = Alignment.CenterVertically) {
                HudItem.entries.forEach { item -> HudSlot(item in left) { hudButton(item, true) } }
            }
            Row(Modifier.align(Alignment.Center), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = viewModel::previous, enabled = state.hasPrevious, modifier = Modifier.size((48f * k).dp)) { Icon(Icons.Default.SkipPrevious, contentDescription = "Sebelumnya", tint = WHITE, modifier = Modifier.size((34f * k).dp)) }
                IconButton(onClick = viewModel::togglePlayPause, Modifier.size((60f * k).dp)) {
                    Icon(if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = if (state.isPlaying) "Jeda" else "Putar", tint = WHITE, modifier = Modifier.size((46f * k).dp))
                }
                IconButton(onClick = viewModel::next, enabled = state.hasNext, modifier = Modifier.size((48f * k).dp)) { Icon(Icons.Default.SkipNext, contentDescription = "Berikutnya", tint = WHITE, modifier = Modifier.size((34f * k).dp)) }
            }
            Row(Modifier.align(Alignment.CenterEnd), verticalAlignment = Alignment.CenterVertically) {
                HudItem.entries.forEach { item -> HudSlot(item in right) { hudButton(item, true) } }
                // Tombol kembali di pojok kanan bawah (dekat ibu jari); keluar dari layar penuh.
                IconButton(onClick = { VideoUi.fullscreen.value = false }, Modifier.size(itemW)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Keluar layar penuh", tint = WHITE, modifier = Modifier.size((24f * k).dp))
                }
            }
        }
        }
    }
    }
    // Menu di dalam komposisi (bukan Popup): tidak ada jendela baru yang mengambil fokus dan memunculkan navigation bar.
    // Panel kecepatan ala MX Player (bawah layar): -/+, kotak nilai bisa diketik, slider bertitik, atur ulang.
    SpeedPanel(speedMenu, state.speed, { viewModel.setSpeed(it) }, bottomInset = with(density) { hudBottomPx.toDp() }, onHeight = { speedPanelPx = it }) { speedMenu = false }
    AbRepeatPanel(
        showAb, abRepeat,
        onSetA = {
            if (!state.canSeek) feedback.show(GestureKind.INFO, 0f, com.localify.app.domain.video.SeekAvailability.AB_UNSUPPORTED_MESSAGE)
            else VideoUi.abRepeat.value = abRepeat.withA(viewModel.currentPositionMs())
        },
        onSetB = {
            if (!state.canSeek) { feedback.show(GestureKind.INFO, 0f, com.localify.app.domain.video.SeekAvailability.AB_UNSUPPORTED_MESSAGE); return@AbRepeatPanel }
            val next = abRepeat.withB(viewModel.currentPositionMs())
            if (next == abRepeat) feedback.show(GestureKind.INFO, 0f, if (abRepeat.a == null) "Atur A dulu" else "B harus setelah A")
            VideoUi.abRepeat.value = next
        },
        onClear = { VideoUi.abRepeat.value = com.localify.app.domain.video.AbRepeat() },
        onClose = { showAb = false },
        // Kartu A-B naik di atas panel kecepatan bila keduanya terbuka (tidak saling menimpa), dan selalu di atas HUD bawah.
        bottomInset = with(density) { hudBottomPx.toDp() } + 8.dp + (if (speedMenu) with(density) { speedPanelPx.toDp() } + 8.dp else 0.dp)
    )
    // Menu Trek Audio sebagai jendela: trek (radio), Nonaktifkan, dekoder SW, berkas eksternal, mode stereo, dan sinkronisasi; dua kolom di layar lebar.
    if (trackMenu) {
        val audioDisabledNow = state.audioTracks.isNotEmpty() && state.audioTracks.none { it.selected }
        val audioSw by viewModel.audioSw.collectAsStateWithLifecycle()
        val stereo by viewModel.stereoMode.collectAsStateWithLifecycle()
        val sync by viewModel.audioSync.collectAsStateWithLifecycle()
        VideoMenuWindow(onDismiss = { trackMenu = false }, title = "Audio", right = {
            MenuGroup("Mode stereo") {
                com.localify.app.domain.audio.StereoMode.entries.forEach { m -> MenuRadioRow(m.label, m == stereo) { viewModel.setStereoMode(m) } }
            }
            MenuGroup("Sinkronisasi: ${com.localify.app.domain.audio.AudioSync.format(sync)}") {
                androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                    val fine = com.localify.app.domain.audio.AudioSync.STEP_FINE_MS
                    val coarse = com.localify.app.domain.audio.AudioSync.STEP_COARSE_MS
                    TextButton(onClick = { viewModel.setAudioSync(sync - coarse) }) { Text("-$coarse", maxLines = 1) }
                    TextButton(onClick = { viewModel.setAudioSync(sync - fine) }) { Text("-$fine", maxLines = 1) }
                    TextButton(onClick = { viewModel.setAudioSync(0) }) { Text("0", maxLines = 1) }
                    TextButton(onClick = { viewModel.setAudioSync(sync + fine) }) { Text("+$fine", maxLines = 1) }
                    TextButton(onClick = { viewModel.setAudioSync(sync + coarse) }) { Text("+$coarse", maxLines = 1) }
                }
            }
        }) {
            MenuGroup("Trek audio") {
                state.audioTracks.forEach { t -> MenuRadioRow(t.label, t.selected && !audioDisabledNow) { viewModel.selectAudioTrack(t.index) } }
                MenuRadioRow("Nonaktifkan", audioDisabledNow) { viewModel.setAudioDisabled(true) }
                MenuCheckRow("Gunakan dekoder audio SW", audioSw) { viewModel.setAudioSw(it) }
            }
            MenuGroup("Berkas audio") {
                MenuRow("Buka") { trackMenu = false; showAudioPicker = true }
                externalAudio?.let { MenuRow("Hapus audio eksternal") { trackMenu = false; viewModel.setExternalAudio(null) } }
            }
        }
    }
    var menuNote by remember { mutableStateOf<String?>(null) }
    if (moreMenu) VideoMenuWindow(onDismiss = { moreMenu = false }, right = {
        // Tombol HUD: tiap tombol punya tiga ikon tunggal (atas/bawah, kiri/kanan, tampil/sembunyi). Ketuk ikon tombol = jalankan fiturnya.
        var hudOpen by remember { mutableStateOf(false) }
        MenuGroup("Tombol HUD", hudOpen, { hudOpen = !hudOpen }) {
            val widthDp = screenWidthDp - 32f
            val (rc, lc) = com.localify.app.domain.video.HudBottomLayout.capacity(widthDp, true)
            val (ru, lu) = com.localify.app.domain.video.HudBottomLayout.counts(placements, sides)
            Text(
                "Ikon: atas/bawah · kiri/kanan (baris bawah) · tampil/sembunyi. Tempat baris bawah di layar ini: kiri $lu dari $lc, kanan $ru dari $rc. Kunci layar selalu di kiri bawah.",
                Modifier.padding(horizontal = 14.dp, vertical = 2.dp), style = MaterialTheme.typography.bodySmall
            )
            menuNote?.let { Text(it, Modifier.padding(horizontal = 14.dp, vertical = 2.dp), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall) }
            HudItem.entries.filter { it != HudItem.LOCK }.forEach { item ->
                val place = placements[item] ?: item.defaultPlace
                val side = sides[item] ?: item.defaultSide
                MenuHudRow(
                    item.label,
                    leading = {
                        val t = androidx.compose.material3.LocalContentColor.current
                        when (item) {
                            HudItem.SPEED -> Icon(Icons.Default.Speed, null, tint = t)
                            HudItem.AB -> Text("A-B", style = MaterialTheme.typography.labelMedium)
                            HudItem.BACKGROUND -> Icon(Icons.Default.Headphones, null, tint = t)
                            HudItem.AUDIO -> Icon(Icons.Default.Audiotrack, null, tint = t)
                            HudItem.ROTATE -> Icon(Icons.Default.ScreenRotation, null, tint = t)
                            HudItem.SUBTITLE -> Icon(Icons.Default.Subtitles, null, tint = t)
                            HudItem.EQUALIZER -> Icon(Icons.Default.Equalizer, null, tint = t)
                            HudItem.VISUALIZER -> Icon(Icons.Default.GraphicEq, null, tint = t)
                            HudItem.ENHANCE -> Icon(Icons.Default.AutoAwesome, null, tint = t)
                            HudItem.LOCK -> Icon(Icons.Default.LockOpen, null, tint = t)
                            HudItem.SCALE -> Icon(Icons.Default.AspectRatio, null, tint = t)
                            HudItem.REPEAT -> Icon(Icons.Default.Repeat, null, tint = t)
                            HudItem.PIP -> Icon(Icons.Default.PictureInPictureAlt, null, tint = t)
                            HudItem.PLAYLIST -> Icon(Icons.AutoMirrored.Filled.PlaylistAdd, null, tint = t)
                        }
                    },
                    place = place, side = side,
                    onAction = {
                        when (item) {
                            HudItem.SPEED -> { moreMenu = false; speedMenu = true }
                            HudItem.AB -> { moreMenu = false; showAb = true }
                            HudItem.BACKGROUND -> toggleBackground()
                            HudItem.AUDIO -> { moreMenu = false; trackMenu = true }
                            HudItem.ROTATE -> rotateScreen()
                            HudItem.SUBTITLE -> { moreMenu = false; showSubtitle = true }
                            HudItem.EQUALIZER -> { moreMenu = false; showEq = true }
                            HudItem.VISUALIZER -> { moreMenu = false; showViz = true }
                            HudItem.ENHANCE -> { moreMenu = false; showEnhance = true }
                            HudItem.LOCK -> { moreMenu = false; lockScreen() }
                            HudItem.SCALE -> { moreMenu = false; showScale = true }
                            HudItem.REPEAT -> viewModel.cycleRepeat()
                            HudItem.PIP -> { moreMenu = false; activity?.enterVideoPip() }
                            HudItem.PLAYLIST -> { moreMenu = false; videoId?.let { playlistUiHud?.addToPlaylist(listOf(it)) } }
                        }
                    },
                    onTogglePlace = {
                        if (place == HudPlace.BOTTOM) { menuNote = null; ui.setPlace(item, HudPlace.TOP) }
                        else {
                            val s = com.localify.app.domain.video.HudBottomLayout.sideForBottom(placements, sides, item, widthDp)
                            if (s == null) menuNote = "Baris bawah penuh di kedua sisi: pindahkan tombol lain dulu"
                            else { menuNote = null; ui.setSide(item, s); ui.setPlace(item, HudPlace.BOTTOM) }
                        }
                    },
                    onToggleSide = {
                        val other = if (side == com.localify.app.domain.video.HudSide.LEFT) com.localify.app.domain.video.HudSide.RIGHT else com.localify.app.domain.video.HudSide.LEFT
                        if (com.localify.app.domain.video.HudBottomLayout.canAssign(placements, sides, item, HudPlace.BOTTOM, other, widthDp)) { menuNote = null; ui.setSide(item, other) }
                        else menuNote = "Sisi ${if (other == com.localify.app.domain.video.HudSide.LEFT) "kiri" else "kanan"} penuh"
                    },
                    onToggleShown = {
                        if (place == HudPlace.HIDDEN) {
                            // Tampilkan di tempat bawaannya; bila bawah penuh, di atas.
                            val s = if (item.defaultPlace == HudPlace.BOTTOM) com.localify.app.domain.video.HudBottomLayout.sideForBottom(placements, sides, item, widthDp) else null
                            menuNote = null
                            if (s != null) { ui.setSide(item, s); ui.setPlace(item, HudPlace.BOTTOM) } else ui.setPlace(item, HudPlace.TOP)
                        } else { menuNote = null; ui.setPlace(item, HudPlace.HIDDEN) }
                    }
                )
            }
        }
        MenuGroup("Lainnya") {
            val playlistUi = com.localify.app.feature.playlist.LocalVideoPlaylistUi.current
            val curVideoId = state.current?.id?.let { com.localify.app.domain.video.VideoMediaIds.videoIdOf(it) }
            if (playlistUi != null && curVideoId != null) {
                MenuRow("Simpan ke playlist") { moreMenu = false; playlistUi.addToPlaylist(listOf(curVideoId)) }
                MenuRow(if (curVideoId in playlistUi.favorites) "Hapus dari Favorit" else "Tambah ke Favorit") { moreMenu = false; playlistUi.setFavorite(curVideoId, curVideoId !in playlistUi.favorites) }
            }
            MenuRow("Bookmark") { moreMenu = false; showBookmark = true }
            MenuRow("Informasi video") { moreMenu = false; showInfo = true }
            MenuRow("Tutup video") { moreMenu = false; viewModel.close() }
        }
    }) {
        var note by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
        MenuGroup("Tampilan") {
            var brightness by remember { mutableFloatStateOf(activity?.windowBrightness() ?: 0.5f) }
            Column(Modifier.padding(horizontal = 14.dp).fillMaxWidth()) {
                Text("Kecerahan ${(brightness * 100).roundToInt()}%", style = MaterialTheme.typography.labelLarge)
                Slider(value = brightness, onValueChange = { brightness = it; activity?.setWindowBrightness(it) }, valueRange = 0.01f..1f, modifier = Modifier.fillMaxWidth())
                // Transparansi window (prototipe): jendela ini sendiri ikut berubah supaya hasilnya langsung terlihat.
                Text("Transparansi window ${(windowAlpha * 100).roundToInt()}%", style = MaterialTheme.typography.labelLarge)
                Slider(
                    value = windowAlpha, onValueChange = { ui.setWindowAlpha(it) },
                    valueRange = com.localify.app.domain.video.HudDefaults.ALPHA_MIN..com.localify.app.domain.video.HudDefaults.ALPHA_MAX,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("HUD tampil ${"%.1f".format(java.util.Locale.US, hudSeconds)} dtk", style = MaterialTheme.typography.labelLarge)
                Slider(
                    value = hudSeconds, onValueChange = { ui.setHudSeconds(it) },
                    valueRange = com.localify.app.domain.video.HudDefaults.HUD_SECONDS_MIN..com.localify.app.domain.video.HudDefaults.HUD_SECONDS_MAX,
                    steps = 17, modifier = Modifier.fillMaxWidth()
                )
                // Remaining Time (sisa waktu, pojok kiri atas): tampil/sembunyi dan ukuran teks; berlaku langsung dan tersimpan.
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Tampilkan sisa waktu (pojok kiri atas)", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                    androidx.compose.material3.Switch(remainingShow, { ui.setRemainingShow(it) })
                }
                if (remainingShow) {
                    Text("Posisi sisa waktu", style = MaterialTheme.typography.labelLarge)
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        com.localify.app.domain.video.RemainingPosition.entries.forEach { p ->
                            androidx.compose.material3.FilterChip(remainingPos == p, { ui.setRemainingPos(p) }, { Text(p.label) })
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Ukuran sisa waktu ${remainingSp.roundToInt()} sp", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                        androidx.compose.material3.TextButton(onClick = { ui.setRemainingSp(com.localify.app.domain.video.RemainingTime.SP_DEFAULT) }) { Text("Default") }
                    }
                    Slider(
                        value = remainingSp, onValueChange = { ui.setRemainingSp(it) },
                        valueRange = com.localify.app.domain.video.RemainingTime.SP_MIN..com.localify.app.domain.video.RemainingTime.SP_MAX, modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
        MenuGroup("Pemutaran") {
            Text(
                buildString {
                    if (state.videoWidth > 0) append("${state.videoWidth}x${state.videoHeight}")
                    state.videoMime?.let { append(" · " + VideoPlayability.codecName(it)) }
                    if (decoder.isNotEmpty()) append(" · $decoder" + if (swForced) " (dipilih)" else " (perkiraan)")
                },
                Modifier.padding(horizontal = 14.dp, vertical = 2.dp), style = MaterialTheme.typography.bodySmall
            )
            // Putar otomatis (ikut sensor): hidup = Otomatis; mati = Potret. Lanskap/Potret tetap dipilih lewat tombol putar layar.
            MenuSwitchRow("Putar otomatis", orientation == 0) { on -> VideoUi.orientationMode.value = if (on) 0 else 2 }
            // Dekoder video: Otomatis (bawaan sistem) atau Software. Memuat ulang video di posisi yang sama; bila perangkat tak punya dekoder software untuk format ini, mode tidak berubah dan pesan tampil.
            val videoDecoderSw by viewModel.videoDecoderSw.collectAsStateWithLifecycle()
            val chooseDecoder = { sw: Boolean ->
                val err = viewModel.setVideoDecoderSw(sw)
                note = err ?: if (sw) "Dekoder video: SW" else "Dekoder video: HW"
            }
            MenuCheckRow("Dekoder video: HW (bawaan)", !videoDecoderSw) { if (videoDecoderSw) chooseDecoder(false) }
            MenuCheckRow("Dekoder video: SW", videoDecoderSw) { if (!videoDecoderSw) chooseDecoder(true) }
            note?.let { Text(it, Modifier.padding(horizontal = 14.dp, vertical = 2.dp), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall) }
        }
        var gestureOpen by remember { mutableStateOf(false) }
        MenuGroup("Gesture", gestureOpen, { gestureOpen = !gestureOpen }) {
            // Dua saklar per baris supaya daftar gesture pendek; tiap gesture bisa dimatikan (bawaan semua hidup).
            listOf<Triple<String, Boolean, (Boolean) -> Unit>>(
                Triple("Geser seek", gestureSettings.seek) { viewModel.setGestures(gestureSettings.copy(seek = it)) },
                Triple("Kecerahan", gestureSettings.brightness) { viewModel.setGestures(gestureSettings.copy(brightness = it)) },
                Triple("Volume", gestureSettings.volume) { viewModel.setGestures(gestureSettings.copy(volume = it)) },
                Triple("Ketuk 2x", gestureSettings.doubleTap) { viewModel.setGestures(gestureSettings.copy(doubleTap = it)) },
                Triple("Cubit zoom", gestureSettings.zoom) { viewModel.setGestures(gestureSettings.copy(zoom = it)) },
                Triple("Subtitle", gestureSettings.subtitle) { viewModel.setGestures(gestureSettings.copy(subtitle = it)) },
                Triple("Ketuk 3x: Potret", gestureSettings.exitTap) { viewModel.setGestures(gestureSettings.copy(exitTap = it)) }
            ).chunked(2).forEach { pair ->
                androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth()) {
                    pair.forEach { (label, on, set) -> androidx.compose.foundation.layout.Box(Modifier.weight(1f)) { MenuSwitchRow(label, on, set) } }
                    if (pair.size == 1) androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                }
            }
            MenuRow("Sensitivitas seek: ${gestureSettings.seekSensitivity.label}") {
                viewModel.setGestures(gestureSettings.copy(seekSensitivity = gestureSettings.seekSensitivity.next()))
            }
        }
    }
    if (showAudioPicker) {
        com.localify.app.feature.files.FilePickerDialog(
            title = "Pilih audio untuk video ini",
            startFolder = mediaFolder, // dibuka di folder video yang sedang diputar
            extensions = listOf("mp3", "m4a", "aac", "flac", "wav", "ogg", "opus", "mka", "ac3", "eac3", "wma"),
            mimeHints = arrayOf("audio/*"),
            onResult = { uris ->
                showAudioPicker = false
                val uri = uris.firstOrNull() ?: return@FilePickerDialog
                runCatching { ctx.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                val name = runCatching {
                    ctx.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
                }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/') ?: "Audio eksternal"
                viewModel.setExternalAudio(com.localify.app.domain.video.ExternalAudio(uri.toString(), name))
            },
            onDismiss = { showAudioPicker = false }
        )
    }
    if (showScale) VideoScaleDialog(mode, aspect, { m, a -> viewModel.setScale(m, a) }) { showScale = false }
    if (showSubtitle) SubtitleDialog(onDismiss = { showSubtitle = false }, startFolder = mediaFolder)
    if (showBookmark) BookmarkDialog(onDismiss = { showBookmark = false })
    if (showEnhance) EnhanceWindow(onDismiss = { showEnhance = false }, sampleThumbnail = { videoId?.let { viewModel.thumbnailPath(it) } })
    if (showViz) com.localify.app.feature.player.VisualizerSheet(com.localify.app.domain.playback.VisualizerPlayer.VIDEO, onDismiss = { showViz = false })
    if (showEq) com.localify.app.feature.equalizer.EqualizerDialog(onDismiss = { showEq = false })
    if (showInfo) state.current?.let { c -> VideoInfoDialog(com.localify.app.domain.video.VideoMediaIds.videoIdOf(c.id), c.title, onDismiss = { showInfo = false }, allowTrash = false) }
    }
}

/** Tempat satu tombol HUD di dalam baris: muncul/hilang dengan pudar dan melebar/menyempit (220 ms), sehingga tombol lain bergeser halus. */
@Composable
private fun androidx.compose.foundation.layout.RowScope.HudSlot(visible: Boolean, content: @Composable () -> Unit) {
    androidx.compose.animation.AnimatedVisibility(
        visible,
        enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(220)) + androidx.compose.animation.expandHorizontally(androidx.compose.animation.core.tween(220)),
        exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(220)) + androidx.compose.animation.shrinkHorizontally(androidx.compose.animation.core.tween(220))
    ) { content() }
}

/**
 * Konfigurasi jendela selama layar penuh video: render sampai tepi layar termasuk area notch (decorFitsSystemWindows=false + cutout SHORT_EDGES). Dipakai bersama (hitung pengguna):
 * nilai cutout AWAL disimpan sekali dan tidak dibaca ulang selama masih ada perubahan yang belum dipulihkan, sehingga masuk-keluar cepat tidak membocorkan SHORT_EDGES. Perubahan jendela di-POST
 * (bukan sinkron di dalam efek komposisi): itu memicu tata letak di tengah komposisi/lookahead dan crash "Placement happened before lookahead". Saat keluar, insets Compose di-reset (DecorView
 * dengan decorFits=true mengonsumsi insets, jadi Compose menyimpan inset cutout landscape terakhir dan layar Sedang Diputar potret mendapat padding kiri basi).
 */
private object FullscreenWindow {
    private var users = 0
    private var original: Int? = null

    fun enter(win: android.view.Window?, composeRoot: android.view.View) {
        win ?: return
        users++
        if (original == null && android.os.Build.VERSION.SDK_INT >= 28) original = win.attributes.layoutInDisplayCutoutMode
        win.decorView.post {
            androidx.core.view.WindowCompat.setDecorFitsSystemWindows(win, false)
            if (android.os.Build.VERSION.SDK_INT >= 28) win.attributes = win.attributes.also { it.layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES }
        }
    }

    fun exit(win: android.view.Window?, composeRoot: android.view.View) {
        win ?: return
        users--
        win.decorView.post {
            if (users > 0) return@post // masuk lagi sebelum pemulihan sempat berjalan: tetap layar penuh
            original?.let { o -> if (android.os.Build.VERSION.SDK_INT >= 28) win.attributes = win.attributes.also { it.layoutInDisplayCutoutMode = o } }
            original = null
            val keepEdge = com.localify.app.core.window.EdgeToEdgeWindow.active // halaman di bawah (immersive biasa/Search/Studio) masih edge-to-edge: jangan kembalikan jendela ke mode lama
            androidx.core.view.WindowCompat.setDecorFitsSystemWindows(win, !keepEdge)
            if (!keepEdge) androidx.core.view.ViewCompat.dispatchApplyWindowInsets(composeRoot, androidx.core.view.WindowInsetsCompat.CONSUMED)
        }
    }
}


/**
 * Pengamat sentuhan HUD: melaporkan apakah ada jari yang menekan layar (lewat lintasan Initial, tanpa mengonsumsi apa pun) dan BERBAGI event dengan lapisan di bawahnya,
 * jadi gestur/ketuk layar tetap bekerja seperti sebelumnya. Dipakai untuk menunda sembunyi-otomatis HUD selama ada interaksi.
 */
private data class HudTouchElement(val onChange: (Boolean) -> Unit) : androidx.compose.ui.node.ModifierNodeElement<HudTouchNode>() {
    override fun create() = HudTouchNode(onChange)
    override fun update(node: HudTouchNode) { node.onChange = onChange }
}

private class HudTouchNode(var onChange: (Boolean) -> Unit) : Modifier.Node(), androidx.compose.ui.node.PointerInputModifierNode {
    override fun sharePointerInputWithSiblings() = true
    override fun onPointerEvent(pointerEvent: androidx.compose.ui.input.pointer.PointerEvent, pass: androidx.compose.ui.input.pointer.PointerEventPass, bounds: androidx.compose.ui.unit.IntSize) {
        if (pass == androidx.compose.ui.input.pointer.PointerEventPass.Initial) onChange(pointerEvent.changes.any { it.pressed })
    }
    override fun onCancelPointerInput() { onChange(false) }
}
