package com.localify.app.feature.video

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.text.drawText
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localify.app.core.design.Spacing
import com.localify.app.domain.model.PlaybackState
import com.localify.app.domain.video.ReplayHeat
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private val WHITE = Color.White
private val SLIDER_INSET = 10.dp
private val GRAPH_H = 26.dp
private val PREVIEW_W = 168.dp
private val AB_MARK = Color(0xFFFFD54F)

/** Titik bilah dianggap sudah sampai bila pemutar berada dalam batas ini dari tujuan seek; penahanan paling lama. */
private const val SEEK_SETTLE_MS = 1_500L
private const val SEEK_HOLD_MAX_MS = 2_000L

/** Lama sentuhan sebelum gelembung pratinjau tampil (ms). */
private const val PREVIEW_DELAY_MS = 180L

/**
 * Bilah waktu video: grafik "sering diulang" di atas jalur (ala YouTube), pratinjau adegan + waktu saat digeser, penanda puncak, dan penanda ulang A-B.
 * Jalur digambar sendiri (bukan Slider M3) supaya titik, isi, dan penanda A-B memakai satu geometri yang sama dan tepat. Posisi hidup dibaca dari
 * [livePosition] tiap frame saat memutar (state pemutar hanya berganti tiap 500 ms), dan hanya mengulang penggambaran jalur, bukan seluruh bilah.
 * [dragging] = posisi geser 0..1 (null bila tidak digeser); [heat] boleh kosong.
 */
@Composable
internal fun VideoSeekBar(
    state: PlaybackState,
    heat: IntArray,
    dragging: Float?,
    onDragging: (Float?) -> Unit,
    onSeek: (Long) -> Unit,
    livePosition: () -> Long = { state.positionMs },
    /** Dipanggil saat bilah disentuh tetapi video tidak bisa di-seek (berkas tanpa indeks waktu). */
    onSeekBlocked: () -> Unit = {}
) {
    val duration = state.durationMs.coerceAtLeast(1L)
    val accent = MaterialTheme.colorScheme.primary
    val abRepeat by VideoUi.abRepeat.collectAsStateWithLifecycle()
    val latestLive by androidx.compose.runtime.rememberUpdatedState(livePosition)
    var live by androidx.compose.runtime.remember { androidx.compose.runtime.mutableLongStateOf(state.positionMs) }
    // Setelah jari dilepas, bilah menahan posisi tujuan sampai pemutar benar-benar tiba di dekatnya (atau 2 dtk), supaya titik tidak
    // melompat kembali ke posisi lama sesaat lalu maju lagi (state pemutar baru berganti sesudah seek selesai).
    var pending by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<Long?>(null) }
    var pendingAt by androidx.compose.runtime.remember { androidx.compose.runtime.mutableLongStateOf(0L) }
    val resolve = { p: Long ->
        val t = pending
        if (t == null) p
        else if (kotlin.math.abs(p - t) < SEEK_SETTLE_MS || android.os.SystemClock.elapsedRealtime() - pendingAt > SEEK_HOLD_MAX_MS) { pending = null; p }
        else t
    }
    // Sinkron ke state pemutar (seek, ganti video, jeda); selama memutar posisi diinterpolasi tiap frame dari pemutar.
    LaunchedEffect(state.positionMs, state.current?.id) { live = resolve(state.positionMs) }
    LaunchedEffect(state.isPlaying, state.current?.id, dragging == null) {
        if (!state.isPlaying || dragging != null) return@LaunchedEffect
        while (true) { androidx.compose.runtime.withFrameNanos { live = resolve(latestLive().coerceAtLeast(0L)) } }
    }
    val progressNow = { dragging ?: (live.toFloat() / duration).coerceIn(0f, 1f) }
    val previewMs = ((dragging ?: 0f) * duration).toLong()
    // Pratinjau baru tampil bila sentuhan bertahan (geser), bukan sekadar ketukan singkat: mencegah gelembung berkedip sesaat lalu hilang.
    var previewReady by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    LaunchedEffect(dragging != null) {
        if (dragging != null) { delay(PREVIEW_DELAY_MS); previewReady = true } else previewReady = false
    }
    val preview = rememberSeekPreview(state.current?.uri.orEmpty(), dragging != null, previewMs)
    // Teks waktu hanya berganti tiap detik (derivedStateOf), supaya bilah tidak disusun ulang tiap frame.
    val shownSec by androidx.compose.runtime.remember(dragging) { androidx.compose.runtime.derivedStateOf { if (dragging != null) previewMs / 1000 else live / 1000 } }

    Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.md), verticalAlignment = Alignment.CenterVertically) {
        Text(formatDuration(shownSec * 1000), color = WHITE, style = MaterialTheme.typography.labelMedium)
        BoxWithConstraints(Modifier.weight(1f).padding(horizontal = Spacing.sm)) {
            val boxW = maxWidth
            val norm = remember(heat) { ReplayHeat.normalized(heat) }
            val hasHeat = norm.any { it > 0f }
            if (hasHeat) {
                HeatGraph(norm, heat, accent, Modifier.align(Alignment.TopStart).offset(y = -GRAPH_H).fillMaxWidth().height(GRAPH_H).padding(horizontal = SLIDER_INSET))
                PeakLabel(heat, duration, boxW)
            }
            SeekTrack(
                progress = progressNow, dragging = dragging != null, ab = abRepeat, durationMs = duration, accent = accent,
                enabled = state.canSeek, onBlocked = onSeekBlocked,
                onDrag = { onDragging(it) },
                onEnd = { f ->
                    val target = (f * duration).toLong()
                    live = target; pending = target; pendingAt = android.os.SystemClock.elapsedRealtime()
                    onSeek(target); onDragging(null)
                },
                modifier = Modifier.fillMaxWidth().height(36.dp)
            )
            if (dragging != null && previewReady) SeekPreviewBubble(preview.frame, previewMs, dragging, boxW, heat, duration, gap = GRAPH_H + 6.dp, fallbackAspect = videoAspectOf(state), video = preview.engine)
        }
        Text("-" + formatDuration(((state.durationMs - shownSec * 1000)).coerceAtLeast(0)), color = WHITE, style = MaterialTheme.typography.labelMedium)
    }
}

/**
 * Jalur waktu gambar sendiri: jalur redup, isi aksen, pita dan garis A-B (kuning, berbingkai hitam, huruf di lingkaran kecil), lalu titik di posisi sekarang.
 * Ketuk atau geser di mana pun pada jalur memindahkan posisi (diteruskan lewat [onDrag]); [onEnd] dipanggil saat jari dilepas dengan posisi akhir.
 * Penggambaran membaca [progress] di fase gambar sehingga posisi yang berubah tiap frame tidak menyusun ulang komposisi.
 */
@Composable
private fun SeekTrack(
    progress: () -> Float, dragging: Boolean, ab: com.localify.app.domain.video.AbRepeat, durationMs: Long, accent: Color,
    enabled: Boolean, onBlocked: () -> Unit,
    onDrag: (Float) -> Unit, onEnd: (Float) -> Unit, modifier: Modifier
) {
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val letterStyle = androidx.compose.ui.text.TextStyle(color = Color.Black, fontSize = 7.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
    val onDragNow by androidx.compose.runtime.rememberUpdatedState(onDrag)
    val onEndNow by androidx.compose.runtime.rememberUpdatedState(onEnd)
    val onBlockedNow by androidx.compose.runtime.rememberUpdatedState(onBlocked)
    Canvas(
        modifier.alpha(if (enabled) 1f else 0.45f).pointerInput(enabled) {
            val inset = SLIDER_INSET.toPx()
            awaitEachGesture {
                val down = awaitFirstDown()
                if (!enabled) {
                    // Video tanpa indeks waktu: tidak ada seek; beri tahu sekali per sentuhan dan habiskan gestur.
                    onBlockedNow()
                    down.consume()
                    do { val e = awaitPointerEvent(); e.changes.forEach { it.consume() } } while (e.changes.any { it.pressed })
                    return@awaitEachGesture
                }
                val trackW = (size.width - 2 * inset).coerceAtLeast(1f)
                fun frac(x: Float) = ((x - inset) / trackW).coerceIn(0f, 1f)
                var last = frac(down.position.x)
                onDragNow(last)
                down.consume()
                do {
                    val event = awaitPointerEvent()
                    val c = event.changes.firstOrNull() ?: break
                    last = frac(c.position.x)
                    onDragNow(last)
                    c.consume()
                } while (event.changes.any { it.pressed })
                onEndNow(last)
            }
        }
    ) {
        val inset = SLIDER_INSET.toPx()
        val trackW = size.width - 2 * inset
        val cy = size.height / 2f
        val th = 4.dp.toPx()
        fun xOf(ms: Long) = inset + trackW * (ms.toFloat() / durationMs).coerceIn(0f, 1f)
        val x = inset + trackW * progress().coerceIn(0f, 1f)
        drawRoundRect(Color.White.copy(alpha = 0.3f), Offset(inset, cy - th / 2), Size(trackW, th), CornerRadius(th / 2))
        drawRoundRect(accent, Offset(inset, cy - th / 2), Size((x - inset).coerceAtLeast(0f), th), CornerRadius(th / 2))
        // A-B: pita, lalu dua garis; bila A dan B sangat dekat, huruf digeser ke sisi agar tidak bertumpuk.
        val xa = ab.a?.let(::xOf)
        val xb = ab.b?.let(::xOf)
        if (xa != null && xb != null) drawRoundRect(AB_MARK.copy(alpha = 0.9f), Offset(xa, cy - 1.5.dp.toPx()), Size((xb - xa).coerceAtLeast(2.dp.toPx()), 3.dp.toPx()), CornerRadius(1.5.dp.toPx()))
        val close = xa != null && xb != null && xb - xa < 12.dp.toPx()
        fun marker(letter: String, mx: Float, shift: Float) {
            val half = 7.dp.toPx()
            drawRoundRect(Color.Black.copy(alpha = 0.8f), Offset(mx - 2.dp.toPx(), cy - half), Size(4.dp.toPx(), half * 2), CornerRadius(2.dp.toPx()))
            drawRoundRect(AB_MARK, Offset(mx - 1.dp.toPx(), cy - half + 1.dp.toPx()), Size(2.dp.toPx(), half * 2 - 2.dp.toPx()), CornerRadius(1.dp.toPx()))
            val cx = mx + shift
            val cyc = cy - half - 3.dp.toPx()
            drawCircle(Color.Black.copy(alpha = 0.8f), radius = 6.dp.toPx(), center = Offset(cx, cyc))
            drawCircle(AB_MARK, radius = 5.dp.toPx(), center = Offset(cx, cyc))
            val t = measurer.measure(letter, letterStyle)
            drawText(t, topLeft = Offset(cx - t.size.width / 2f, cyc - t.size.height / 2f))
        }
        if (xa != null) marker("A", xa, if (close) -5.dp.toPx() else 0f)
        if (xb != null) marker("B", xb, if (close) 5.dp.toPx() else 0f)
        // Titik posisi di atas penanda: kecil saat memutar, sedikit lebih besar dengan lingkaran luar saat digeser.
        if (dragging) drawCircle(accent.copy(alpha = 0.3f), radius = 12.dp.toPx(), center = Offset(x, cy))
        drawCircle(Color.White, radius = (if (dragging) 8.dp else 6.dp).toPx(), center = Offset(x, cy))
        drawCircle(accent, radius = (if (dragging) 5.dp else 3.5.dp).toPx(), center = Offset(x, cy))
    }
}

@Composable
private fun HeatGraph(norm: FloatArray, heat: IntArray, accent: Color, modifier: Modifier) {
    Canvas(modifier) {
        val n = norm.size
        val w = size.width / n
        for (i in 0 until n) {
            val h = (norm[i] * size.height).coerceAtLeast(if (norm[i] > 0f) 2f else 0f)
            if (h <= 0f) continue
            val peak = ReplayHeat.isPeak(heat, i)
            drawRoundRect(
                color = if (peak) accent else Color.White.copy(alpha = 0.35f),
                topLeft = Offset(i * w, size.height - h),
                size = Size((w - 1f).coerceAtLeast(1f), h),
                cornerRadius = CornerRadius(1.5f, 1.5f)
            )
        }
    }
}

/** Label kecil "api + waktu" di atas puncak tertinggi (menampilkan menit yang paling sering diulang). */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.PeakLabel(heat: IntArray, durationMs: Long, boxW: androidx.compose.ui.unit.Dp) {
    val top = heat.indices.maxByOrNull { heat[it] } ?: return
    if (!ReplayHeat.isPeak(heat, top)) return
    val accent = MaterialTheme.colorScheme.primary
    val trackW = boxW - SLIDER_INSET * 2
    val labelW = 54.dp
    Row(
        Modifier
            .align(Alignment.TopStart)
            .offset {
                val cx = (SLIDER_INSET + trackW * ((top + 0.5f) / ReplayHeat.BUCKETS)).roundToPx()
                IntOffset((cx - labelW.roundToPx() / 2).coerceIn(0, (boxW - labelW).roundToPx().coerceAtLeast(0)), -(GRAPH_H + 16.dp).roundToPx())
            }
            .width(labelW),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Default.Whatshot, null, tint = accent, modifier = Modifier.size(12.dp))
        Text(formatDuration(ReplayHeat.bucketStartMs(top, durationMs)), color = accent, style = MaterialTheme.typography.labelSmall)
    }
}

/**
 * Gambar pratinjau untuk posisi [positionMs] selama [active] (sedang digeser). Satu pekerja mengambil gambar posisi terbaru satu per
 * satu; tidak dibatalkan tiap posisi berganti (geseran cepat mengganti posisi puluhan kali per detik), jadi pratinjau menyusul tanpa
 * membebani. Sejak pemutar pratinjau ([rememberSeekPreview]) hanya dipakai sebagai cadangan bila pemutar itu gagal untuk video tertentu.
 */
@Composable
internal fun rememberPreviewFrame(uri: String, active: Boolean, positionMs: Long): ImageBitmap? {
    val ctx = LocalContext.current
    val loader = remember(uri) { VideoFrameLoader(ctx.applicationContext, uri) }
    DisposableEffect(loader) { onDispose { loader.close() } }
    var frame by remember(uri) { mutableStateOf<ImageBitmap?>(null) }
    val latestMs by androidx.compose.runtime.rememberUpdatedState(positionMs)
    LaunchedEffect(uri, active) {
        if (!active) return@LaunchedEffect
        var last = -1L
        var failedSec = -1L
        var failures = 0
        while (true) {
            val t = latestMs / 1000L
            if (t != last) {
                last = t
                val bmp = loader.frame(t * 1000L)
                if (bmp != null) frame = bmp.asImageBitmap()
                else {
                    // Gagal: coba lagi sekali (dekoder kadang gagal sesaat), lalu berhenti untuk detik itu sampai jari pindah; tidak berulang tanpa batas.
                    failures = if (t == failedSec) failures + 1 else 1
                    failedSec = t
                    if (failures < MAX_FRAME_ATTEMPTS) { last = -1L; delay(250) }
                }
            } else delay(40)
        }
    }
    return frame
}

/** Pratinjau bilah waktu: [engine] (pemutar pratinjau berdekoder tetap) bila tersedia; [frame] = gambar cara lama bila mesin gagal untuk video ini. */
@androidx.compose.runtime.Stable
internal class SeekPreview(val engine: SeekPreviewEngine?, val frame: ImageBitmap?)

/** Lama jari diam di satu posisi sebelum pratinjau diganti bingkai tujuan akhir (selama bergerak: keyframe terdekat, cepat). */
private const val PREVIEW_REST_MS = 150L
private const val MAX_FRAME_ATTEMPTS = 2
/** Pemutar pratinjau disiapkan sesaat setelah layar video tampil, tidak bersamaan dengan pembukaan video. */
private const val PREWARM_DELAY_MS = 1_000L

/**
 * Pratinjau untuk posisi [positionMs] selama [active] (sedang digeser). Memakai [SeekPreviewEngine] bersama per video
 * ([SeekPreviewEngines]): disiapkan [PREWARM_DELAY_MS] setelah layar video tampil (dihentikan saat aplikasi tidak tampil), seek digabung
 * (hanya tujuan terbaru yang menunggu), keyframe terdekat selagi jari bergerak, dan setelah jari diam [PREVIEW_REST_MS] bingkai yang
 * SAMA dengan tempat mendarat saat jari dilepas ("Seek presisi" hidup = bingkai tepat, mati = keyframe, lihat SeekPolicy).
 * Bila mesin gagal untuk video ini, kembali ke [rememberPreviewFrame] (MediaMetadataRetriever). [video] = false untuk lagu (tanpa mesin).
 */
@Composable
internal fun rememberSeekPreview(uri: String, active: Boolean, positionMs: Long, video: Boolean = true): SeekPreview {
    val ctx = LocalContext.current
    val engine = remember(uri, video) { if (uri.isBlank() || !video) null else SeekPreviewEngines.acquire(ctx.applicationContext, uri) }
    DisposableEffect(engine) { onDispose { engine?.let { SeekPreviewEngines.release(it) } } }
    val useEngine = engine != null && !engine.failed
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    val lifecycleState by lifecycle.currentStateFlow.collectAsStateWithLifecycle()
    val shown = lifecycleState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)
    LaunchedEffect(engine, useEngine, shown) {
        if (engine == null || !useEngine) return@LaunchedEffect
        if (shown) { delay(PREWARM_DELAY_MS); engine.prewarm() } else engine.cool()
    }
    LaunchedEffect(engine, active, useEngine) {
        if (engine == null || !useEngine) return@LaunchedEffect
        if (active) engine.begin() else engine.end()
    }
    LaunchedEffect(engine, active, positionMs, useEngine) {
        if (engine == null || !useEngine || !active) return@LaunchedEffect
        engine.request(positionMs, exact = false)
        delay(PREVIEW_REST_MS)
        engine.request(positionMs, exact = com.localify.app.playback.SeekHints.userExact)
    }
    val frame = rememberPreviewFrame(uri, active && video && !useEngine, positionMs)
    return SeekPreview(if (useEngine) engine else null, frame)
}

/**
 * Menahan pemutar pratinjau video [uri] tetap siap selama pemanggil tampil (layar penuh), walau bilah waktu di HUD dibuat ulang setiap kali
 * HUD muncul. Tanpa gambar; tidak mendekode apa pun selama tidak digeser.
 */
@Composable
internal fun SeekPreviewKeeper(uri: String) {
    rememberSeekPreview(uri, active = false, positionMs = 0L)
}

/** Permukaan gambar pemutar pratinjau; disembunyikan sampai bingkai pertama di permukaan ini tampil (tidak berkedip hitam). */
@Composable
private fun SeekPreviewVideo(engine: SeekPreviewEngine, modifier: Modifier) {
    androidx.compose.ui.viewinterop.AndroidView(
        factory = { c -> android.view.TextureView(c).also { engine.attach(it) } },
        onRelease = { engine.detach(it) },
        modifier = modifier.alpha(if (engine.frameReady) 1f else 0f)
    )
}

/** Gelembung pratinjau (gambar adegan + waktu, dan tanda "sering diulang" bila menitnya puncak) tepat di atas jalur geser. */
@Composable
internal fun androidx.compose.foundation.layout.BoxScope.SeekPreviewBubble(
    frame: ImageBitmap?, previewMs: Long, progress: Float, boxW: androidx.compose.ui.unit.Dp,
    heat: IntArray, durationMs: Long, gap: androidx.compose.ui.unit.Dp, fallbackAspect: Float = 16f / 9f, below: Boolean = false,
    maxImageHeight: androidx.compose.ui.unit.Dp = 150.dp,
    timeInside: Boolean = false,
    video: SeekPreviewEngine? = null
) {
    // Gambar mengikuti skala video (tidak dipotong): rasio dari gambar yang diambil, atau dari ukuran video sebelum gambar siap.
    val aspect = (frame?.let { it.width.toFloat() / it.height.coerceAtLeast(1) } ?: fallbackAspect).coerceIn(0.3f, 3.5f)
    val maxImgW = PREVIEW_W - 12.dp
    val imgW = if (maxImgW / aspect <= maxImageHeight) maxImgW else maxImageHeight * aspect
    val imgH = imgW / aspect
    val accent = MaterialTheme.colorScheme.primary
    val peak = ReplayHeat.isPeak(heat, ReplayHeat.bucketOf(previewMs, durationMs))
    val trackW = boxW - SLIDER_INSET * 2
    Column(
        Modifier
            .align(if (below) Alignment.BottomStart else Alignment.TopStart)
            // Di atas jalur (bagian bawah pratinjau menempel di jalur/grafik) atau, bila [below], di bawahnya.
            .layout { measurable, constraints ->
                val p = measurable.measure(constraints)
                val px = (SLIDER_INSET + trackW * progress).roundToPx() - p.width / 2
                val x = px.coerceIn(0, (boxW.roundToPx() - p.width).coerceAtLeast(0))
                layout(p.width, 0) { p.place(x, if (below) gap.roundToPx() else -gap.roundToPx() - p.height) }
            }
            .widthIn(min = 72.dp)
            .background(Color.Black.copy(alpha = 0.8f), RoundedCornerShape(10.dp))
            .padding(if (timeInside) 3.dp else 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.size(imgW, imgH).clip(RoundedCornerShape(6.dp)).background(Color.White.copy(alpha = 0.08f)), contentAlignment = Alignment.Center) {
            frame?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
            video?.let { SeekPreviewVideo(it, Modifier.fillMaxSize()) }
            if (timeInside) Text(
                formatDuration(previewMs), Modifier.align(Alignment.BottomCenter).padding(bottom = 3.dp)
                    .background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(50)).padding(horizontal = 7.dp),
                color = WHITE, style = MaterialTheme.typography.labelSmall
            )
        }
        if (!timeInside) Text(formatDuration(previewMs), color = WHITE, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 4.dp))
        if (peak) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                Icon(Icons.Default.Whatshot, null, tint = accent, modifier = Modifier.size(14.dp))
                Text("Sering diulang", color = accent, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

/** Rasio tampil video (memperhitungkan rasio piksel dan rotasi); 16:9 bila belum diketahui. */
internal fun videoAspectOf(state: PlaybackState): Float {
    val (w, h) = com.localify.app.domain.video.VideoScale.displaySize(state.videoWidth, state.videoHeight, state.videoPixelRatio, state.videoRotation)
    return if (w > 0f && h > 0f) w / h else 16f / 9f
}
