package com.localify.app.feature.player

import com.localify.app.feature.video.SeekPreviewBubble
import androidx.activity.compose.BackHandler
import com.localify.app.core.window.ImmersiveBackButton
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Subject
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.statusBars
import com.localify.app.feature.video.VideoUi
import com.localify.app.feature.feed.FeedTargets
import com.localify.app.feature.feed.RestBounds
import com.localify.app.feature.feed.feedFadeOut
import com.localify.app.feature.feed.feedMoveTo
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.input.pointer.pointerInput
import com.localify.app.feature.video.GestureIndicators
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import kotlinx.coroutines.launch
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localify.app.core.design.Sizes
import com.localify.app.core.design.Spacing
import com.localify.app.core.design.components.ArtworkImage
import com.localify.app.core.util.formatDuration
import com.localify.app.domain.model.RepeatMode
import com.localify.app.domain.ai.AiDisabledReason
import com.localify.app.domain.ai.AiLyricsButtonState
import com.localify.app.domain.lyrics.LyricsKaraoke
import com.localify.app.domain.lyrics.LyricsMode
import com.localify.app.domain.lyrics.LyricsOrigin
import androidx.compose.material.icons.filled.MoreVert

/** Layar Now Playing penuh. Dibuka dari mini player; animasi masuk/keluar diatur pemanggil. */
@Composable
fun NowPlayingScreen(
    onCollapse: () -> Unit,
    viewModel: PlayerViewModel = hiltViewModel(),
    lyricsViewModel: LyricsViewModel = hiltViewModel()
) {
    var showEq by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    var showViz by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    val vizVm: VisualizerViewModel = androidx.hilt.navigation.compose.hiltViewModel()
    val vizMusic by vizVm.settings(com.localify.app.domain.playback.VisualizerPlayer.MUSIC).collectAsStateWithLifecycle()
    val vizAround = vizMusic.style != com.localify.app.domain.playback.VisualizerStyle.OFF && vizMusic.position == com.localify.app.domain.playback.VisualizerPosition.AROUND
    val state by viewModel.state.collectAsStateWithLifecycle()
    val favoriteIds by viewModel.favoriteIds.collectAsStateWithLifecycle()
    val lyrics by lyricsViewModel.lyrics.collectAsStateWithLifecycle()
    val importFailed by lyricsViewModel.importFailed.collectAsStateWithLifecycle()
    val editText by lyricsViewModel.editText.collectAsStateWithLifecycle()
    val lyricsOrigin by lyricsViewModel.origin.collectAsStateWithLifecycle()
    val exportResult by lyricsViewModel.exportResult.collectAsStateWithLifecycle()
    val pendingImport by lyricsViewModel.pendingImport.collectAsStateWithLifecycle()
    val aiButton by lyricsViewModel.aiButton.collectAsStateWithLifecycle()
    val lyricsAlign by lyricsViewModel.align.collectAsStateWithLifecycle()
    val romanize by lyricsViewModel.romanize.collectAsStateWithLifecycle()
    val kanjiReader by lyricsViewModel.kanjiReader.collectAsStateWithLifecycle()
    val lyricsMode by lyricsViewModel.mode.collectAsStateWithLifecycle()
    val karaokeOn = lyricsMode == LyricsMode.KARAOKE
    val karaokeRenderer by lyricsViewModel.karaokeRenderer.collectAsStateWithLifecycle()
    val karaokeAvailable = LyricsKaraoke.canUse(lyrics)
    val karaokeReal = LyricsKaraoke.isAvailable(lyrics)
    val lyricsOffsetMs by lyricsViewModel.offsetMs.collectAsStateWithLifecycle()
    val hasBackup by lyricsViewModel.hasBackup.collectAsStateWithLifecycle()
    var showLyricsMenu by remember { mutableStateOf(false) }
    var showAiConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(state.current?.id) { lyricsViewModel.clearExportResult() }
    val saveFailed by lyricsViewModel.saveFailed.collectAsStateWithLifecycle()
    var showQueue by remember { mutableStateOf(false) }
    var showLyrics by remember { mutableStateOf(false) }
    // Halaman immersive: Sedang Diputar, dan Lirik/Karaoke saat tampil (prioritas lebih tinggi); layar penuh video tetap tertinggi.
    com.localify.app.core.window.ImmersivePageEffect(com.localify.app.domain.ui.ImmersivePage.MUSIC_NOW_PLAYING)
    com.localify.app.core.window.ImmersivePageEffect(com.localify.app.domain.ui.ImmersivePage.LYRICS, active = showLyrics)
    LaunchedEffect(showLyrics) { if (showLyrics) lyricsViewModel.refreshAi() }
    LaunchedEffect(showLyrics, romanize) { if (showLyrics && romanize) lyricsViewModel.refreshKanjiReader() }
    // Impor lirik memakai pemilih berkas Localify, dibuka di folder lagu yang sedang diputar.
    var showImportPicker by remember { mutableStateOf(false) }
    val pickerContext = androidx.compose.ui.platform.LocalContext.current
    val importLauncher = object { fun launch(@Suppress("UNUSED_PARAMETER") types: Array<String>) { showImportPicker = true } }
    if (showImportPicker) {
        com.localify.app.feature.files.FilePickerDialog(
            title = "Pilih berkas lirik",
            extensions = listOf("lrc", "txt"),
            startFolder = remember(state.current?.uri) { com.localify.app.feature.files.MediaFolders.of(pickerContext, state.current?.uri) },
            onResult = { uris ->
                showImportPicker = false
                val id = state.current?.id
                val uri = uris.firstOrNull()
                if (uri != null && id != null) lyricsViewModel.import(id, uri)
            },
            onDismiss = { showImportPicker = false }
        )
    }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val id = state.current?.id
        if (uri != null && id != null) lyricsViewModel.export(id, uri)
    }
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    val track = state.current

    // Layar penuh video punya tombol kembali sendiri: jangan ikut menutup Now Playing.
    val videoFullscreen by com.localify.app.feature.video.VideoUi.fullscreen.collectAsStateWithLifecycle()
    val inheritLandscape by com.localify.app.feature.video.VideoUi.inheritLandscape.collectAsStateWithLifecycle()
    // Kembali: saat Music mewarisi lanskap, hanya mengembalikan Potret (tetap di Music); selain itu seperti biasa.
    BackHandler(enabled = !videoFullscreen) { if (inheritLandscape) com.localify.app.feature.video.VideoUi.inheritLandscape.value = false else onCollapse() }
    LaunchedEffect(track == null) { if (track == null) onCollapse() }
    // Artwork sedikit mengecil saat dijeda (animasi halus).
    val artworkScale by animateFloatAsState(if (state.isPlaying) 1f else 0.9f, label = "artworkScale")
    if (track == null) return

    val primary = MaterialTheme.colorScheme.primary
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val fraction = if (state.durationMs > 0) (state.positionMs.toFloat() / state.durationMs).coerceIn(0f, 1f) else 0f
    // Setelah jari dilepas, tahan posisi tujuan sampai pemutar tiba (state posisi baru berganti tiap 500 ms) supaya thumb dan teks tidak melompat balik.
    var pendingSeekMs by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(pendingSeekMs) { if (pendingSeekMs != null) { kotlinx.coroutines.delay(2_000); pendingSeekMs = null } }
    LaunchedEffect(state.positionMs) { val t = pendingSeekMs; if (t != null && kotlin.math.abs(state.positionMs - t) < 1_500L) pendingSeekMs = null }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { viewModel.scrubCancel() } }
    val pendingFraction = pendingSeekMs?.let { if (state.durationMs > 0) (it.toFloat() / state.durationMs).coerceIn(0f, 1f) else null }
    val shownFraction = if (dragging) dragFraction else pendingFraction ?: fraction
    val isFavorite = track.id in favoriteIds

    if (showLyricsMenu) {
        LyricsMenuSheet(
            hasLyrics = lyrics != null,
            isSynced = lyrics?.isSynced == true,
            align = lyricsAlign,
            romanize = romanize,
            karaoke = karaokeOn,
            karaokeAvailable = karaokeAvailable,
            karaokeRenderer = karaokeRenderer,
            onKaraokeRenderer = lyricsViewModel::setKaraokeRenderer,
            offsetMs = lyricsOffsetMs,
            aiAvailable = aiButton as? AiLyricsButtonState.Available,
            canUndo = hasBackup && aiButton !is AiLyricsButtonState.InProgress,
            onDismiss = { showLyricsMenu = false },
            onGenerateAi = {
                showLyricsMenu = false
                val ai = aiButton as? AiLyricsButtonState.Available
                if (ai?.needsConfirm == true) showAiConfirm = true else lyricsViewModel.generateAi(track.id)
            },
            onUndo = {
                showLyricsMenu = false
                lyricsViewModel.undoReplace(track.id)
            },
            onEdit = {
                showLyricsMenu = false
                lyricsViewModel.loadForEdit(track.id)
            },
            onExport = {
                showLyricsMenu = false
                val nama = track.title.replace(Regex("[\\\\/:*?\"<>|]"), "_").ifBlank { "lirik" }
                exportLauncher.launch("$nama.lrc")
            },
            onImportFile = {
                showLyricsMenu = false
                importLauncher.launch(arrayOf("*/*"))
            },
            onAlign = { lyricsViewModel.setAlign(it) },
            onRomanize = { lyricsViewModel.setRomanize(it) },
            onKaraoke = { lyricsViewModel.setMode(if (it) LyricsMode.KARAOKE else LyricsMode.NORMAL) },
            onAdjustOffset = { lyricsViewModel.adjustOffset(track.id, it) },
            onSetOffset = { lyricsViewModel.setOffset(track.id, it) },
            onResetOffset = { lyricsViewModel.resetOffset(track.id) },
            onVisualizer = { showLyricsMenu = false; showViz = true }
        )
    }
    if (showAiConfirm) {
        com.localify.app.core.window.ImmersiveAlertDialog(
            onDismissRequest = { showAiConfirm = false },
            title = { Text("Ganti lirik dengan hasil AI?") },
            text = {
                Text(
                    "Lirik saat ini (" + (originLabel(lyricsOrigin) ?: "dari kamu").lowercase() +
                        ") akan diganti hasil AI. Teks lama disimpan dan bisa dikembalikan lewat Urungkan di menu lirik."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showAiConfirm = false
                    lyricsViewModel.generateAi(track.id, confirmedReplace = true)
                }) { Text("Ganti") }
            },
            dismissButton = { TextButton(onClick = { showAiConfirm = false }) { Text("Batal") } }
        )
    }
    pendingImport?.let {
        com.localify.app.core.window.ImmersiveAlertDialog(
            onDismissRequest = { lyricsViewModel.cancelPendingImport() },
            title = { Text("Ganti lirik hasil editanmu?") },
            text = { Text("Lirik yang kamu edit akan diganti dengan isi file. Teks lama disimpan sebagai cadangan.") },
            confirmButton = {
                TextButton(onClick = { lyricsViewModel.confirmPendingImport(track.id) }) { Text("Ganti") }
            },
            dismissButton = {
                TextButton(onClick = { lyricsViewModel.cancelPendingImport() }) { Text("Batal") }
            }
        )
    }
    editText?.let { initial ->
        var draft by remember(initial) { mutableStateOf(initial) }
        com.localify.app.core.window.ImmersiveAlertDialog(
            onDismissRequest = { lyricsViewModel.closeEdit() },
            title = { Text("Edit lirik") },
            text = {
                Column {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        modifier = Modifier.fillMaxWidth().height(Sizes.lyricsPanel),
                        label = { Text("Teks LRC") }
                    )
                    if (saveFailed) {
                        Text(
                            "Teks kosong, tidak ada yang disimpan.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { lyricsViewModel.saveEdit(track.id, draft) }) { Text("Simpan") }
            },
            dismissButton = {
                TextButton(onClick = { lyricsViewModel.closeEdit() }) { Text("Batal") }
            }
        )
    }
    // Immersive aktif: tombol Kembali sistem tersembunyi, jadi halaman menampilkan tombol Kembali sendiri di pojok kanan bawah.
    val immersiveHidden = com.localify.app.core.window.rememberImmersiveHidden() && !videoFullscreen
    // Latar Sedang Diputar (musik dan video mode kotak; 10.1e): wallpaper khusus halaman ini, atau global; tanpa wallpaper tetap polos seperti sebelumnya. Backdrop yang sama (opak, scrim otomatis).
    // Musik: artwork lagu sebagai gambar latar dengan efek Theme Studio yang sama; tanpa artwork atau video mode kotak = wallpaper Theme Studio seperti sebelumnya.
    val npWallpaper = com.localify.app.feature.theme.rememberNowPlayingLayer(if (state.isVideo) null else track.artworkPath)
    Surface(Modifier.fillMaxSize(), color = if (npWallpaper != null) androidx.compose.ui.graphics.Color.Transparent else MaterialTheme.colorScheme.background, contentColor = MaterialTheme.colorScheme.onBackground) {
        Box(Modifier.fillMaxSize()) {
        if (npWallpaper != null) com.localify.app.feature.theme.WallpaperBackdrop(npWallpaper, Modifier.fillMaxSize())
        // Adaptif: tombol naik di atas handle Media Feed (tinggi dilaporkan LocalifyApp; 0 bila feed tidak tersedia) agar tidak tertutup.
        val handleDp = com.localify.app.feature.video.VideoUi.feedHandleDp.floatValue.dp
        val miniAvoid by com.localify.app.feature.video.VideoUi.miniWindowBounds.collectAsStateWithLifecycle()
        if (immersiveHidden) ImmersiveBackButton(extraBottom = handleDp, avoid = miniAvoid) {
            if (inheritLandscape) com.localify.app.feature.video.VideoUi.inheritLandscape.value = false else onCollapse()
        }
        if (!state.isVideo) VisualizerOverlay(
            player = com.localify.app.domain.playback.VisualizerPlayer.MUSIC, slot = com.localify.app.domain.playback.VisualizerSlot.SCREEN,
            playing = state.isPlaying, fallbackColor = primary.copy(alpha = 0.9f), artworkPath = track.artworkPath
        )
        val vizSlot = vizMusic.position.slot(com.localify.app.domain.playback.VisualizerPlayer.MUSIC)
        val vizOn = !state.isVideo && vizMusic.style != com.localify.app.domain.playback.VisualizerStyle.OFF
        val hasBelowStrip = vizOn && vizSlot == com.localify.app.domain.playback.VisualizerSlot.BELOW_COVER
        val hasBetweenStrip = vizOn && com.localify.app.domain.playback.PlayerLayout.showBetweenStrip(
            vizSlot == com.localify.app.domain.playback.VisualizerSlot.BETWEEN, showLyrics, vizMusic.style == com.localify.app.domain.playback.VisualizerStyle.BARS
        )
        val wantedStrip = STRIP_RESERVE // tinggi wadah tetap: slider ukuran visualizer tidak memengaruhi tata letak

        // ---- Blok-blok layar (dipakai bersama oleh semua mode tata letak) ----
        val feedDensity = androidx.compose.ui.platform.LocalDensity.current
        val feedWidthPx = with(feedDensity) { androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp.toPx() }
        val feedTopInsetPx = androidx.compose.foundation.layout.WindowInsets.Companion.statusBars.getTop(feedDensity).toFloat()
        val seekRest = remember { RestBounds() }
        val ctrlRest = remember { RestBounds() }
        val feedTargetSeek = { FeedTargets.seek(feedDensity, feedWidthPx, feedTopInsetPx, state.isVideo) }
        val feedTargetTransport = { FeedTargets.transport(feedDensity, feedWidthPx, feedTopInsetPx, state.isVideo) }
        val headerBlock: @Composable () -> Unit = {
            // Geser ke bawah dimulai dari header "Sedang diputar" = minimalkan ke Mini Player (musik dan video memakai header yang sama). Hanya header: kotak video dan area lain tidak ditangkap.
            // Gestur disengaja (bukan sentuhan sekilas): progres minimize (VideoUi.minimizeProgress) mengikuti jari; ambang jarak 40 % atau lemparan cepat (> 1400 px/dtk) setelah
            // bergerak minimal 10 %, selain itu kembali ke Full Player. Naik, mendatar, dan diagonal diabaikan; ketukan biasa tidak berefek; tidak aktif saat feed terbuka.
            val dragScope = androidx.compose.runtime.rememberCoroutineScope()
            // Posisi jari diukur di koordinat AKAR (stabil): header ikut mengecil bersama lapisan NP selama digeser, jadi koordinat lokalnya berubah terhadap jari dan
            // membuat progres berumpan balik (glitch). Pointer-input tidak dimulai ulang tiap recomposition (kunci Unit + onCollapse terbaru).
            val hdrCoords = androidx.compose.runtime.remember { arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(1) }
            val latestCollapse by androidx.compose.runtime.rememberUpdatedState(onCollapse)
            Row(
                Modifier.fillMaxWidth().feedFadeOut(36f).onGloballyPositioned { hdrCoords[0] = it }.pointerInput(Unit) {
                    val distPx = 240.dp.toPx(); val slop = viewConfiguration.touchSlop
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val tracker = androidx.compose.ui.input.pointer.util.VelocityTracker()
                        fun rootPos(p: androidx.compose.ui.geometry.Offset) = hdrCoords[0]?.takeIf { it.isAttached }?.localToRoot(p) ?: p
                        val start = rootPos(down.position)
                        tracker.addPosition(down.uptimeMillis, start)
                        var dragging = false; var rejected = VideoUi.feedProgress.floatValue > 0.02f || VideoUi.minimizeProgress.floatValue > 0.001f // feed terbuka, atau animasi minimize/buka sedang berjalan: abaikan
                        while (true) {
                            val ev = awaitPointerEvent(); val c = ev.changes.firstOrNull() ?: break
                            if (!c.pressed) break
                            val now = rootPos(c.position)
                            tracker.addPosition(c.uptimeMillis, now)
                            val dx = now.x - start.x; val dy = now.y - start.y
                            if (!dragging && !rejected && (kotlin.math.abs(dx) > slop || kotlin.math.abs(dy) > slop)) {
                                if (dy > slop && dy > 2f * kotlin.math.abs(dx)) dragging = true else rejected = true // naik, mendatar, atau diagonal: bukan minimize
                            }
                            if (dragging) { c.consume(); VideoUi.minimizeProgress.floatValue = ((dy - slop) / distPx).coerceIn(0f, 1f) }
                        }
                        if (dragging) {
                            val q = VideoUi.minimizeProgress.floatValue
                            val vy = tracker.calculateVelocity().y
                            val qv = (vy / distPx).coerceIn(-6f, 6f) // progres/dtk saat dilepas
                            if (q > 0.4f || (vy > 1400f && q > 0.1f)) { VideoUi.minimizeReleaseVelocity = qv.coerceAtLeast(0f); latestCollapse() }
                            else dragScope.launch { androidx.compose.animation.core.animate(q, 0f, initialVelocity = qv, animationSpec = androidx.compose.animation.core.spring(dampingRatio = 1f, stiffness = 500f)) { v, _ -> VideoUi.minimizeProgress.floatValue = v.coerceIn(0f, 1f) }; VideoUi.minimizeProgress.floatValue = 0f }
                        }
                    }
                },
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onCollapse) {
                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Tutup Now Playing")
                }
                Text(
                    "Sedang diputar",
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center
                )
                if (showLyrics) {
                    IconButton(onClick = { showLyricsMenu = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = "Menu lirik")
                    }
                } else {
                    Spacer(Modifier.size(Sizes.icon * 2)) // penyeimbang tombol tutup agar judul tetap di tengah
                }
            }
        }
        val lyricsPanelBlock: @Composable (Modifier, Boolean) -> Unit = { mod, fill ->
            LyricsPanel(
                doc = lyrics,
                positionMs = state.positionMs,
                importFailed = importFailed,
                onSeek = viewModel::seekTo,
                onImport = { importLauncher.launch(arrayOf("*/*")) },
                align = lyricsAlign,
                offsetMs = lyricsOffsetMs,
                romanize = romanize,
                kanjiReader = kanjiReader,
                karaoke = karaokeOn,
                renderer = karaokeRenderer,
                isPlaying = state.isPlaying,
                livePositionMs = lyricsViewModel::livePositionMs,
                modifier = mod.feedFadeOut(60f),
                fillHeight = fill
            )
        }
        val lyricsExtras: @Composable () -> Unit = {
            Column(Modifier.feedFadeOut(60f), horizontalAlignment = Alignment.CenterHorizontally) {
                when (val ai = aiButton) {
                    AiLyricsButtonState.Hidden -> {}
                    is AiLyricsButtonState.Disabled -> Text(
                        if (ai.reason == AiDisabledReason.AI_OFF) "Lirik AI sedang mati. Nyalakan di Pengaturan > Lirik AI."
                        else "Model AI belum terpasang. Pasang di Pengaturan > Lirik AI.",
                        style = MaterialTheme.typography.bodySmall,
                        color = muted
                    )
                    is AiLyricsButtonState.Available -> if (!ai.needsConfirm) {
                        TextButton(onClick = { lyricsViewModel.generateAi(track.id) }) {
                            Text(if (ai.regenerate) "Buat ulang lirik (AI)" else "Buat lirik (AI)")
                        }
                    }
                    is AiLyricsButtonState.InProgress -> {
                        Text(
                            if (ai.waiting) "Lirik AI menunggu giliran..." else "Membuat lirik AI: " + ai.percent + "%",
                            style = MaterialTheme.typography.bodySmall,
                            color = muted
                        )
                        TextButton(onClick = { lyricsViewModel.cancelAi() }) { Text("Batalkan") }
                    }
                    is AiLyricsButtonState.Failed -> {
                        Text(ai.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        TextButton(onClick = {
                            // Lirik buatan manusia butuh konfirmasi lagi; jangan diganti diam-diam saat "Coba lagi".
                            if (lyricsOrigin != null && lyricsOrigin != LyricsOrigin.AI_GENERATED) showAiConfirm = true
                            else lyricsViewModel.generateAi(track.id)
                        }) { Text("Coba lagi") }
                    }
                }
                when (exportResult) {
                    true -> Text("Lirik diekspor.", style = MaterialTheme.typography.bodySmall, color = muted)
                    false -> Text("Gagal mengekspor lirik.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    null -> {}
                }
                if (karaokeOn && lyrics != null) {
                    val note = when {
                        !karaokeAvailable -> "Karaoke butuh lirik bertanda waktu."
                        !karaokeReal -> "Karaoke perkiraan dari waktu baris."
                        else -> null
                    }
                    note?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = muted) }
                }
                originLabel(lyricsOrigin)?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = muted)
                }
            }
        }
        // side = null: selebar kolom dan persegi (mode gulir); selain itu sisi persegi tetap hasil PlayerLayout.
        val volumeFeedback = com.localify.app.feature.video.rememberGestureFeedback()
        val coverBlock: @Composable (androidx.compose.ui.unit.Dp?) -> Unit = { side ->
            val sizeMod = if (side == null) Modifier.fillMaxWidth().aspectRatio(1f) else Modifier.size(side)
            if (state.isVideo) {
                // Video tampil di kotak sampul: kotak ini hanya melaporkan batasnya; gambar digambar VideoPlayerHost di atasnya.
                com.localify.app.feature.video.VideoInlineSlot(sizeMod)
            } else Box(
                sizeMod
                    .onGloballyPositioned { VideoUi.musicCoverBounds.value = com.localify.app.feature.video.npRestBounds(it) }
                    // Saat feed bergerak sampul digantikan sampul melayang (satu elemen yang berpindah ke slot mini seperti prototipe); disembunyikan di sini agar tidak ganda.
                    .graphicsLayer { scaleX = artworkScale; scaleY = artworkScale; alpha = if (VideoUi.feedProgress.floatValue > 0.02f) 0f else 1f }
                    .clip(MaterialTheme.shapes.large)
                    .albumVolumeGesture(volumeFeedback)
            ) {
                ArtworkImage(
                    path = track.artworkPath,
                    modifier = if (vizAround) Modifier.fillMaxSize(0.62f).align(Alignment.Center) else Modifier.fillMaxSize(),
                    shape = if (vizAround) androidx.compose.foundation.shape.CircleShape else MaterialTheme.shapes.large
                )
                VisualizerOverlay(
                    player = com.localify.app.domain.playback.VisualizerPlayer.MUSIC, slot = com.localify.app.domain.playback.VisualizerSlot.COVER,
                    playing = state.isPlaying, fallbackColor = primary.copy(alpha = 0.9f), artworkPath = track.artworkPath,
                    modifier = Modifier.fillMaxSize()
                )
                VisualizerChip({ showViz = true }, Modifier.align(Alignment.TopEnd))
                GestureIndicators(volumeFeedback)
            }
        }
        val belowStripBlock: @Composable (androidx.compose.ui.unit.Dp?) -> Unit = { h ->
            if (!state.isVideo) {
                if (handleDp.value > 0f) {
                    // Media Feed tersedia: SATU Visualizer digambar di lapisan feed (FloatingFeedVisualizer) dan berpindah ke header saat feed dibuka. Di sini hanya penanda ruang
                    // dengan ukuran sama (tata letak tidak berubah) yang melaporkan batasnya; tanpa instance kedua (tanpa analisis ganda).
                    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { com.localify.app.feature.video.VideoUi.vizRestBounds.value = null } }
                    Box(
                        Modifier.padding(top = Spacing.sm).fillMaxWidth().height(h ?: com.localify.app.feature.player.STRIP_RESERVE)
                            .onGloballyPositioned { com.localify.app.feature.video.VideoUi.vizRestBounds.value = com.localify.app.feature.video.npRestBounds(it) }
                    )
                } else VisualizerOverlay(
                    player = com.localify.app.domain.playback.VisualizerPlayer.MUSIC, slot = com.localify.app.domain.playback.VisualizerSlot.BELOW_COVER,
                    playing = state.isPlaying, fallbackColor = primary.copy(alpha = 0.9f), artworkPath = track.artworkPath,
                    modifier = Modifier.padding(top = Spacing.sm).feedFadeOut(60f), heightOverride = h
                )
            }
        }
        val lyricsStripBlock: @Composable (androidx.compose.ui.unit.Dp) -> Unit = { h ->
            VisualizerOverlay(
                player = com.localify.app.domain.playback.VisualizerPlayer.MUSIC, slot = com.localify.app.domain.playback.VisualizerSlot.BELOW_COVER,
                playing = state.isPlaying, fallbackColor = primary.copy(alpha = 0.9f), artworkPath = track.artworkPath,
                lyricsStrip = true, heightOverride = h, modifier = Modifier.feedFadeOut(60f)
            )
        }
        val titleBlock: @Composable () -> Unit = {
            Column(Modifier.fillMaxWidth().feedFadeOut(60f)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(track.title, maxLines = 1, style = MaterialTheme.typography.headlineSmall)
                    Text(
                        if (state.isVideo) "Video" else track.artist ?: "Artis tidak diketahui",
                        maxLines = 1,
                        style = MaterialTheme.typography.bodyLarge,
                        color = muted
                    )
                    track.album?.let {
                        Text(it, maxLines = 1, style = MaterialTheme.typography.bodyMedium, color = muted)
                    }
                }
                if (state.isVideo) {
                    // Video: hati = Favorit (sistem tersendiri); ikon di sebelahnya membuka bottom sheet "Simpan ke..." (playlist manual).
                    val plUi = com.localify.app.feature.playlist.LocalVideoPlaylistUi.current
                    val vId = com.localify.app.domain.video.VideoMediaIds.videoIdOf(track.id)
                    val vFav = plUi != null && vId in plUi.favorites
                    // Ikon playlist berwarna aksen bila video sudah ada di playlist (seperti hati Favorit); abu-abu bila belum.
                    val vInPlaylist = plUi != null && vId in plUi.inPlaylists
                    if (plUi != null) {
                        IconButton(onClick = { plUi.addToPlaylist(listOf(vId)) }) {
                            Icon(
                                Icons.AutoMirrored.Filled.PlaylistAdd,
                                contentDescription = if (vInPlaylist) "Simpan ke playlist (sudah ada di playlist)" else "Simpan ke playlist",
                                tint = if (vInPlaylist) primary else muted
                            )
                        }
                        IconButton(onClick = { plUi.setFavorite(vId, !vFav) }) {
                            Icon(
                                if (vFav) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                contentDescription = if (vFav) "Hapus dari Favorit" else "Tambah ke Favorit",
                                tint = if (vFav) primary else muted
                            )
                        }
                    }
                }
                if (!state.isVideo) IconButton(onClick = { viewModel.setFavorite(track.id, !isFavorite) }) {
                    Icon(
                        if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = if (isFavorite) "Hapus dari favorit" else "Tambah ke favorit",
                        tint = if (isFavorite) primary else muted
                    )
                }
            }
            state.error?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            if (hasBetweenStrip) VisualizerOverlay(
                player = com.localify.app.domain.playback.VisualizerPlayer.MUSIC, slot = com.localify.app.domain.playback.VisualizerSlot.BETWEEN,
                playing = state.isPlaying, fallbackColor = primary.copy(alpha = 0.9f), artworkPath = track.artworkPath,
                modifier = Modifier.padding(top = Spacing.sm)
            )
            }
        }
        val seekBlock: @Composable () -> Unit = {
            Column(Modifier.fillMaxWidth().feedMoveTo(seekRest) { feedTargetSeek() }) {
            // Mode kotak video: geser bilah waktu menampilkan gelembung pratinjau tepat di atas bilah, di ruang bawah kotak video
            // (kotak video digambar di lapisan atas, jadi gelembung dibuat cukup kecil agar tidak menyentuhnya; waktu di dalam gambar).
            val activeFrac: Float? = if (dragging) dragFraction else null
            val previewMs = ((activeFrac ?: 0f) * state.durationMs).toLong()
            val preview = com.localify.app.feature.video.rememberSeekPreview(track.uri, state.isVideo && activeFrac != null, previewMs, video = state.isVideo)
            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
                Slider(
                    value = shownFraction,
                    onValueChange = { if (!dragging) viewModel.scrubStart(state.isVideo); dragging = true; dragFraction = it },
                    onValueChangeFinished = {
                        val target = (dragFraction * state.durationMs).toLong()
                        pendingSeekMs = target
                        viewModel.scrubEnd(target, state.isVideo)
                        dragging = false
                    },
                    enabled = state.durationMs > 0,
                    modifier = Modifier.fillMaxWidth()
                )
                if (state.isVideo && activeFrac != null) {
                    SeekPreviewBubble(
                        preview.frame, previewMs, activeFrac, maxWidth, IntArray(com.localify.app.domain.video.ReplayHeat.BUCKETS),
                        state.durationMs, gap = 8.dp, fallbackAspect = com.localify.app.feature.video.videoAspectOf(state),
                        maxImageHeight = 60.dp, timeInside = true, video = preview.engine
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                val shownPosition = if (activeFrac != null) (activeFrac * state.durationMs).toLong() else pendingSeekMs ?: state.positionMs
                Text(formatDuration(shownPosition), style = MaterialTheme.typography.bodySmall, color = muted)
                Text(
                    "-" + formatDuration(state.durationMs - shownPosition),
                    style = MaterialTheme.typography.bodySmall,
                    color = muted
                )
            }
            }
        }
        val controlsBlock: @Composable (Boolean) -> Unit = { compact ->
            Row(
                Modifier.fillMaxWidth().feedMoveTo(ctrlRest) { feedTargetTransport() },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = viewModel::toggleShuffle) {
                    Icon(Icons.Default.Shuffle, contentDescription = "Acak", tint = if (state.shuffleEnabled) primary else muted)
                }
                IconButton(onClick = viewModel::previous) {
                    Icon(Icons.Default.SkipPrevious, contentDescription = "Sebelumnya", modifier = Modifier.size(Sizes.icon * 1.5f))
                }
                FilledIconButton(onClick = viewModel::togglePlayPause, modifier = Modifier.size(if (compact) Sizes.playButton * 0.85f else Sizes.playButton * 1.12f)) {
                    Icon(
                        if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (state.isPlaying) "Jeda" else "Putar",
                        modifier = Modifier.size(Sizes.icon * 1.5f)
                    )
                }
                IconButton(onClick = viewModel::next, enabled = state.hasNext) {
                    Icon(Icons.Default.SkipNext, contentDescription = "Berikutnya", modifier = Modifier.size(Sizes.icon * 1.5f))
                }
                IconButton(onClick = viewModel::cycleRepeat) {
                    Icon(
                        if (state.repeatMode == RepeatMode.ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                        contentDescription = "Ulangi",
                        tint = if (state.repeatMode != RepeatMode.OFF) primary else muted
                    )
                }
            }
            Spacer(Modifier.height(Spacing.xs))
            Row(
                Modifier.fillMaxWidth().feedFadeOut(60f),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { showLyrics = !showLyrics }, enabled = !state.isVideo) {
                    Icon(
                        if (showLyrics) Icons.Default.Album else Icons.Default.Subject,
                        contentDescription = if (showLyrics) "Tampilkan album" else "Tampilkan lirik",
                        tint = if (showLyrics) primary else muted
                    )
                }
                SpeedMenu(state.speed, viewModel::setSpeed)
                SleepTimerMenu(
                    timer = state.sleepTimer,
                    onMinutes = viewModel::setSleepTimer,
                    onEndOfTrack = viewModel::sleepAtEndOfTrack,
                    onCancel = viewModel::cancelSleepTimer
                )
                IconButton(onClick = { showEq = true }) {
                    Icon(Icons.Default.Equalizer, contentDescription = "Equalizer", tint = muted)
                }
                IconButton(onClick = { showQueue = true }) {
                    Icon(Icons.Default.QueueMusic, contentDescription = "Antrean", tint = muted)
                }
            }
            sleepStatusText(state.sleepTimer)?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = muted, modifier = Modifier.feedFadeOut(60f))
            }
        }

        // ---- Tata letak: ditentukan PlayerLayout dari ruang yang tersedia dan skala font (tanpa ukuran perangkat tetap) ----
        androidx.compose.foundation.layout.BoxWithConstraints(
            Modifier.fillMaxSize()
                .windowInsetsPadding(androidx.compose.foundation.layout.WindowInsets.systemBars.union(androidx.compose.foundation.layout.WindowInsets.displayCutout))
                .padding(bottom = if (immersiveHidden) com.localify.app.core.window.ImmersiveBackSpace + com.localify.app.feature.video.VideoUi.feedHandleDp.floatValue.dp else 0.dp)
        ) {
            val fontScale = androidx.compose.ui.platform.LocalDensity.current.fontScale
            val mode = com.localify.app.domain.playback.PlayerLayout.mode(
                landscape = maxWidth > maxHeight, lyrics = showLyrics, availH = maxHeight.value, fontScale = fontScale,
                extraFixed = if (hasBetweenStrip) wantedStrip.value + 8f else 0f
            )
            when (mode) {
                com.localify.app.domain.playback.PlayerLayoutMode.FIT_PORTRAIT -> Column(
                    Modifier.fillMaxSize().padding(horizontal = Spacing.lg),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    headerBlock()
                    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                        if (showLyrics) {
                            // Strip antara panel lirik dan informasi lagu; panel lirik mengisi sisa tinggi (min. 160 dp), strip diperkecil lebih dulu.
                            val lay = com.localify.app.domain.playback.VisualizerLayout.lyricsPortrait(
                                com.localify.app.domain.playback.LRect(0f, 0f, maxWidth.value, maxHeight.value),
                                com.localify.app.domain.playback.LRect(0f, 0f, maxWidth.value, maxHeight.value),
                                com.localify.app.domain.playback.LInsets(), com.localify.app.domain.playback.LInsets(), wantedStrip.value
                            )
                            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                                lyricsPanelBlock(Modifier.weight(1f).fillMaxWidth(), true)
                                lyricsExtras()
                                lay.bars?.let { b -> Spacer(Modifier.height(Spacing.sm)); lyricsStripBlock(b.height.dp) }
                            }
                        } else {
                            val cs = com.localify.app.domain.playback.PlayerLayout.coverAndStrip(maxWidth.value, maxHeight.value, wantedStrip.value, hasBelowStrip)
                            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                                coverBlock(cs.coverSide.dp)
                                if (cs.strip > 0f) belowStripBlock(cs.strip.dp)
                            }
                        }
                    }
                    Spacer(Modifier.height(Spacing.md))
                    titleBlock()
                    Spacer(Modifier.height(Spacing.sm))
                    seekBlock()
                    Spacer(Modifier.height(Spacing.sm))
                    controlsBlock(false)
                    // Jarak bawah: kontrol naik menjauhi bilah navigasi sistem dan tidak terasa menempel di dasar layar.
                    Spacer(Modifier.height(Spacing.md))
                }
                com.localify.app.domain.playback.PlayerLayoutMode.LANDSCAPE_PANES -> Column(
                    Modifier.fillMaxSize().padding(horizontal = Spacing.lg)
                ) {
                    headerBlock()
                    Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.lg)) {
                        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.weight(0.42f).fillMaxHeight()) {
                            val cs = com.localify.app.domain.playback.PlayerLayout.coverAndStrip(maxWidth.value, maxHeight.value, wantedStrip.value, hasBelowStrip)
                            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                                coverBlock(cs.coverSide.dp)
                                if (cs.strip > 0f) belowStripBlock(cs.strip.dp)
                            }
                        }
                        Column(
                            Modifier.weight(0.58f).fillMaxHeight().verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.Center
                        ) {
                            titleBlock()
                            Spacer(Modifier.height(Spacing.xs))
                            seekBlock()
                            Spacer(Modifier.height(Spacing.xs))
                            controlsBlock(true)
                        }
                    }
                }
                // Lirik di layar lanskap: tampilan sederhana. Kolom kiri: tombol Kembali, menu lirik, dan visualizer; kolom kanan: lirik. Tanpa header, info, dan kontrol.
                // Tombol Kembali hanya menutup tampilan lirik (showLyrics = false): pemutaran, posisi lirik, dan pengaturan tidak disentuh.
                com.localify.app.domain.playback.PlayerLayoutMode.LYRICS_LANDSCAPE -> {
                    androidx.activity.compose.BackHandler(enabled = !videoFullscreen) { if (inheritLandscape) com.localify.app.feature.video.VideoUi.inheritLandscape.value = false else showLyrics = false }
                    val showVizPane = vizOn && vizMusic.style == com.localify.app.domain.playback.VisualizerStyle.BARS && vizSlot != com.localify.app.domain.playback.VisualizerSlot.SCREEN
                    val lay = com.localify.app.domain.playback.LyricsViewLayout.landscape(
                        com.localify.app.domain.playback.LRect(0f, 0f, maxWidth.value, maxHeight.value),
                        com.localify.app.domain.playback.LInsets(), com.localify.app.domain.playback.LInsets(), showVizPane
                    )
                    fun Modifier.at(r: com.localify.app.domain.playback.LRect) = this.offset(r.left.dp, r.top.dp).size(r.width.dp, r.height.dp)
                    Box(Modifier.fillMaxSize()) {
                        lay.viz?.let { r -> Box(Modifier.at(r)) { lyricsStripBlock(r.height.dp) } }
                        Column(Modifier.at(lay.lyrics), horizontalAlignment = Alignment.CenterHorizontally) {
                            lyricsPanelBlock(Modifier.weight(1f).fillMaxWidth(), true)
                            lyricsExtras()
                        }
                        IconButton(onClick = { showLyrics = false }, modifier = Modifier.at(lay.back)) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali ke pemutar")
                        }
                        IconButton(onClick = { showLyricsMenu = true }, modifier = Modifier.at(lay.menu)) {
                            Icon(Icons.Default.MoreVert, contentDescription = "Menu lirik")
                        }
                    }
                }
                // Cadangan: layar potret terlalu pendek -> tampilan bergulir seperti semula.
                com.localify.app.domain.playback.PlayerLayoutMode.SCROLL -> Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Spacing.lg),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    headerBlock()
                    // Mode lirik: jarak diganti pita blur milik panel lirik (LyricsBleed), jadi tidak ada ruang ganda.
                    Spacer(Modifier.height(if (showLyrics) 0.dp else Spacing.md))
                    if (showLyrics) {
                        lyricsPanelBlock(Modifier.fillMaxWidth(), false)
                        lyricsExtras()
                        if (!state.isVideo) {
                            val cfg = androidx.compose.ui.platform.LocalConfiguration.current
                            val lay = com.localify.app.domain.playback.VisualizerLayout.lyricsPortrait(
                                com.localify.app.domain.playback.LRect(0f, 0f, cfg.screenWidthDp.toFloat(), Sizes.lyricsPanel.value + com.localify.app.domain.playback.VisualizerLayout.STRIP_GAP_DP + wantedStrip.value),
                                com.localify.app.domain.playback.LRect(0f, 0f, cfg.screenWidthDp.toFloat(), cfg.screenHeightDp.toFloat()),
                                com.localify.app.domain.playback.LInsets(), com.localify.app.domain.playback.LInsets(), wantedStrip.value
                            )
                            lay.bars?.let { b -> Spacer(Modifier.height(Spacing.sm)); lyricsStripBlock(b.height.dp) }
                        }
                    } else {
                        coverBlock(null)
                        belowStripBlock(null)
                    }
                    Spacer(Modifier.height(if (showLyrics) Spacing.sm else Spacing.lg))
                    titleBlock()
                    Spacer(Modifier.height(Spacing.md))
                    seekBlock()
                    Spacer(Modifier.height(Spacing.md))
                    controlsBlock(false)
                    Spacer(Modifier.height(Spacing.md))
                }
            }
        }
        }
    }
    if (showQueue) QueueSheet(state, viewModel) { showQueue = false }
    if (showEq) com.localify.app.feature.equalizer.EqualizerDialog(onDismiss = { showEq = false })
    if (showViz) VisualizerSheet(com.localify.app.domain.playback.VisualizerPlayer.MUSIC, onDismiss = { showViz = false }, positionLocked = showLyrics && vizMusic.style == com.localify.app.domain.playback.VisualizerStyle.BARS, artworkPath = track.artworkPath)
}

private fun originLabel(origin: String?): String? = when (origin) {
    "FILE" -> "Dari file"
    "MANUAL_IMPORT" -> "Impor manual"
    "USER_EDITED" -> "Diedit pengguna"
    else -> null
}

/**
 * Geser tegak di sepertiga KANAN sampul = volume (seperti gestur volume di pemutar video: bilah di tepi kanan, langkah sama). Hanya geseran yang dominan tegak
 * dan melewati ambang sentuh yang diambil alih; ketukan, tombol, dan gulir di luar zona itu tidak terganggu.
 */
@androidx.compose.runtime.Composable
private fun Modifier.albumVolumeGesture(feedback: com.localify.app.feature.video.GestureFeedback): Modifier {
    val am = androidx.compose.ui.platform.LocalContext.current.getSystemService(android.content.Context.AUDIO_SERVICE) as android.media.AudioManager
    return pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (down.position.x < size.width * 2f / 3f) return@awaitEachGesture // hanya sepertiga kanan
            val max = am.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            val start = am.getStreamVolume(android.media.AudioManager.STREAM_MUSIC)
            var active = false
            while (true) {
                val ev = awaitPointerEvent()
                val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                if (!c.pressed) break
                val dx = c.position.x - down.position.x
                val dy = c.position.y - down.position.y
                if (!active) {
                    if (kotlin.math.abs(dy) > viewConfiguration.touchSlop && kotlin.math.abs(dy) > 2f * kotlin.math.abs(dx)) active = true
                    else if (kotlin.math.abs(dx) > viewConfiguration.touchSlop) break // mendatar: bukan volume
                }
                if (active) {
                    c.consume()
                    val v = (start - dy / size.height * max * 1.2f).let { Math.round(it) }.coerceIn(0, max)
                    am.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, v, 0)
                    feedback.show(com.localify.app.feature.video.GestureKind.VOLUME, v.toFloat() / max, "$v/$max")
                }
            }
        }
    }
}
