package com.localify.app.feature.video

import android.content.Context
import android.media.AudioManager
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.BrightnessMedium
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.localify.app.MainActivity
import com.localify.app.domain.model.PlaybackState
import com.localify.app.domain.video.VideoAspectPreset
import com.localify.app.domain.video.VideoScaleMode
import com.localify.app.domain.video.VideoScale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

enum class GestureKind { BRIGHTNESS, VOLUME, SEEK, ZOOM, INFO }

/** Geser tegak sepanjang layar mengubah kecerahan dari 0 ke penuh dengan faktor ini (2 = cukup separuh tinggi layar). */
private const val BRIGHTNESS_GAIN = 2f

/** Skala di dalam 100% ± nilai ini ditempelkan ke 100% saat cubit dilepas. */
private const val ZOOM_SNAP = 0.08f

/** Lama dua jari harus menyentuh sebelum cubit zoom/geser mulai berlaku (ms). */
private const val PINCH_HOLD_MS = 300L

/** Langkah lompatan langsung saat geser seek di layar video (ms). */
private const val LIVE_SEEK_STEP_MS = 5_000L

/**
 * Umpan balik gestur. Kecerahan dan volume tampil sebagai bilah vertikal di TEPI layar (kiri/kanan, tengah),
 * sedangkan seek/zoom/info berupa teks kecil di tengah. Semuanya menjauhi baris header, alat, dan kontrol bawah, jadi
 * HUD tidak tertimpa dan tidak ikut muncul atau hilang karena gestur.
 */
@Stable
class GestureFeedback {
    var kind by mutableStateOf<GestureKind?>(null)
    var value by mutableFloatStateOf(0f)
    var text by mutableStateOf("")
    val active: Boolean get() = kind != null

    fun show(kind: GestureKind, value: Float, text: String) { this.kind = kind; this.value = value; this.text = text }
    fun clear() { kind = null }
}

@Composable
fun rememberGestureFeedback(): GestureFeedback {
    val f = remember { GestureFeedback() }
    // Hilang sendiri 0,9 detik setelah pembaruan terakhir.
    LaunchedEffect(f.kind, f.value, f.text) { if (f.kind != null) { delay(900); f.clear() } }
    return f
}

@Composable
fun BoxScope.GestureIndicators(f: GestureFeedback) {
    when (f.kind) {
        GestureKind.BRIGHTNESS -> SideBar(Alignment.CenterStart, f, Icons.Default.BrightnessMedium)
        GestureKind.VOLUME -> SideBar(Alignment.CenterEnd, f, Icons.Default.VolumeUp)
        GestureKind.SEEK, GestureKind.ZOOM, GestureKind.INFO -> Text(
            f.text,
            Modifier.align(Alignment.Center).background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(12.dp)).padding(horizontal = 14.dp, vertical = 6.dp),
            color = Color.White, style = MaterialTheme.typography.titleSmall
        )
        null -> Unit
    }
}

@Composable
private fun BoxScope.SideBar(align: Alignment, f: GestureFeedback, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Column(
        Modifier.align(align).padding(horizontal = 12.dp)
            .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(16.dp)).padding(vertical = 10.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
        Box(Modifier.padding(vertical = 8.dp).size(width = 6.dp, height = 110.dp).background(Color.White.copy(alpha = 0.3f), RoundedCornerShape(3.dp))) {
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(f.value.coerceIn(0f, 1f)).background(Color.White, RoundedCornerShape(3.dp)))
        }
        Text(f.text, color = Color.White, style = MaterialTheme.typography.labelSmall)
    }
}

/**
 * Gestur video (tiga zona, lihat [com.localify.app.domain.video.VideoGestureZones]: geser tegak di sepertiga kiri = kecerahan jendela, tengah = pergantian mode kotak/layar penuh, kanan = volume; diagonal diabaikan); geser mendatar = seek
 * ([allowSeek]); cubit = zoom dan geser saat dizoom ([allowZoom]); ketuk = [onTap]; ketuk dua kali = [onDoubleTap]
 * (posisi, lebar). [gesturesEnabled] false (terkunci): hanya ketuk.
 */
@Composable
fun Modifier.videoGestures(
    activity: MainActivity?,
    state: PlaybackState,
    zoom: Float,
    panX: Float,
    panY: Float,
    feedback: GestureFeedback,
    gesturesEnabled: Boolean = true,
    allowSeek: Boolean = false,
    allowZoom: Boolean = false,
    onTransform: (Float, Float, Float) -> Unit = { _, _, _ -> },
    onSeek: (Long) -> Unit = {},
    /** Lompatan langsung selama geser seek (tiap kelipatan 5 dtk yang dilewati); bawaan tidak melakukan apa pun. */
    onSeekLive: (Long) -> Unit = {},
    onTap: () -> Unit = {},
    onDoubleTap: (Offset, Int) -> Unit = { _, _ -> },
    /** Geser tegak yang DIMULAI di area hitam (di luar gambar): mengganti mode layar. Di gambar, geser tegak tetap kecerahan/volume. */
    zone: ((Offset, Float, Float) -> Boolean)? = null,
    zoneSwipeUp: Boolean = false,
    /** Geser tegak di sepertiga TENGAH (arah [zoneSwipeUp]) memanggil [onZoneSwipe]; false (mis. sesi Shorts) = zona tengah mati. */
    centerSwitch: Boolean = true,
    onZoneSwipe: () -> Unit = {},
    /** Gesture yang dimatikan pengguna dan sensitivitas seek; bawaan = semua hidup, Normal (perilaku lama). */
    settings: com.localify.app.domain.video.VideoGestureSettings = com.localify.app.domain.video.VideoGestureSettings(),
    /** Gestur di atas teks subtitle (geser mendatar, geser tegak, cubit); null = tidak ada. */
    subtitle: SubtitleGestureHandler? = null,
    /** Dipanggil selama geser seek dengan posisi tujuan 0..1 (supaya bilah waktu menampilkan pratinjau adegan di tempat yang sama); null saat selesai. */
    onSeekProgress: (Float?) -> Unit = {},
    /**
     * Ketuk tiga kali (hanya layar penuh): dipasang pemanggil, mis. kembali Potret saat layar penuh lanskap; null = gestur ini mati.
     * Ketuk kedua tetap langsung menjalankan [onDoubleTap] tanpa jeda; ketuk ketiga memanggil ini, jadi pemanggil membatalkan efek ketuk dua kali tadi.
     * [tripleActive] dicek saat ketuk kedua: false = ketuk ketiga diperlakukan sebagai ketukan baru seperti biasa.
     */
    onTripleTap: ((Offset) -> Unit)? = null,
    tripleActive: () -> Boolean = { false }
): Modifier {
    val ctx = LocalContext.current
    val s by rememberUpdatedState(state)
    val z by rememberUpdatedState(zoom)
    val px by rememberUpdatedState(panX)
    val py by rememberUpdatedState(panY)
    val tap by rememberUpdatedState(onTap)
    val doubleTap by rememberUpdatedState(onDoubleTap)
    val transform by rememberUpdatedState(onTransform)
    val seek by rememberUpdatedState(onSeek)
    val liveSeek by rememberUpdatedState(onSeekLive)
    val zoneCheck by rememberUpdatedState(zone)
    val zoneSwipe by rememberUpdatedState(onZoneSwipe)
    val cfg by rememberUpdatedState(settings)
    val seekProgress by rememberUpdatedState(onSeekProgress)
    val subHandler by rememberUpdatedState(subtitle)
    val triple by rememberUpdatedState(onTripleTap)
    val tripleOk by rememberUpdatedState(tripleActive)
    return this
        .pointerInput(settings.doubleTap, gesturesEnabled) {
            // Ketuk 1x = onTap (tertunda sebentar bila ketuk dua kali hidup, menunggu ketukan kedua); ketuk ke-2 langsung onDoubleTap;
            // ketuk ke-3 dalam jendela yang sama = onTripleTap bila aktif. Ketuk dua kali dimatikan: tanpa penundaan sama sekali.
            val window = viewConfiguration.doubleTapTimeoutMillis
            val dblOn = settings.doubleTap && gesturesEnabled
            kotlinx.coroutines.coroutineScope {
                val scope = this
                var count = 0
                var lastUp = 0L
                var lastPos = Offset.Zero
                var pending: kotlinx.coroutines.Job? = null
                awaitEachGesture {
                    awaitFirstDown()
                    val up = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) { waitForUpOrCancellation() } ?: return@awaitEachGesture
                    val now = up.uptimeMillis
                    val pos = up.position
                    count = if (count > 0 && now - lastUp <= window && (pos - lastPos).getDistance() < 120f) count + 1 else 1
                    lastUp = now; lastPos = pos
                    pending?.cancel()
                    if (!dblOn) { count = 0; tap(); return@awaitEachGesture }
                    when (count) {
                        1 -> pending = scope.launch { delay(window); count = 0; tap() }
                        2 -> {
                            val tripleNext = triple != null && tripleOk()
                            doubleTap(pos, size.width)
                            if (tripleNext) pending = scope.launch { delay(window); count = 0 } else count = 0
                        }
                        else -> { count = 0; triple?.invoke(pos) }
                    }
                }
            }
        }
        .pointerInput(gesturesEnabled, allowSeek, allowZoom, settings.seek, settings.zoom) {
            if (!gesturesEnabled) return@pointerInput
            val seekOn = allowSeek && cfg.seek
            val zoomOn = allowZoom && cfg.zoom
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val w = size.width.toFloat().coerceAtLeast(1f)
                val h = size.height.toFloat().coerceAtLeast(1f)
                val slop = viewConfiguration.touchSlop * 2f
                var gesture = 0 // 0 belum, 1 seek, 2 kecerahan, 3 volume, 4 cubit, 5 geser (zoom), -1 diabaikan
                var dx = 0f
                var dy = 0f
                var seekDelta = 0L
                var curZoom = z
                var curPx = px
                var curPy = py
                var startBrightness = 0.5f
                var startVolume = 0
                var zoneFired = false
                var subFired = false
                var twoFinger = false // dua jari pernah menyentuh: sisa gerakan satu jari tidak dipakai lagi
                var twoMode = 0 // 0 belum diputuskan (menunggu tahan + gerakan), 1 cubit zoom/geser berlaku
                var tz = 1f; var tpx = 0f; var tpy = 0f
                var twoStartMs = -1L
                val pinchMove = 72.dp.toPx()
                // Gestur subtitle hanya bila jari pertama menyentuh teks subtitle (batasnya dilaporkan SubtitleLayer).
                val onSub = cfg.subtitle && subHandler?.bounds()?.contains(down.position) == true
                val zoneDistance = 48.dp.toPx()
                val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                val maxVolume = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                var seekStarted = false; var seekStartPos = 0L; var liveBucket = 0L; var liveMoved = false // geser seek: posisi awal tetap + lompatan langsung per 5 dtk
                var seekShown = false // pratinjau seek sedang ditampilkan: harus selalu dimatikan saat gestur berakhir, dibatalkan, atau berganti
                try {
                do {
                    val event = awaitPointerEvent()
                    val pressed = event.changes.count { it.pressed }
                    if (pressed >= 2 && !twoFinger && gesture == 1 && zoomOn) {
                        // Jari kedua mendarat di tengah geser seek (mis. mulai cubit): seek dibatalkan, pratinjau dimatikan, tidak ada lompatan saat dilepas.
                        gesture = -1; seekDelta = 0L
                        if (seekShown) { seekProgress(null); seekShown = false }
                        if (liveMoved) { liveMoved = false; seek(seekStartPos) } // kembali ke posisi awal geseran
                    }
                    if (pressed >= 2 && onSub) {
                        gesture = 7
                        subHandler?.onScale(event.calculateZoom())
                        event.changes.forEach { it.consume() }
                    } else if (pressed >= 2 && zoomOn) {
                        // Dua jari: cubit zoom dan geser gambar baru berlaku setelah dua jari tertahan PINCH_HOLD_MS dan sudah bergerak jelas;
                        // gerakan sebelum itu dibuang agar gambar tidak melompat.
                        twoFinger = true
                        val nowMs = event.changes.maxOf { it.uptimeMillis }
                        if (twoStartMs < 0L) twoStartMs = nowMs
                        if (twoMode == 0) {
                            tz *= event.calculateZoom()
                            val p0 = event.calculatePan(); tpx += p0.x; tpy += p0.y
                            if (nowMs - twoStartMs >= PINCH_HOLD_MS && (abs(tz - 1f) > 0.08f || abs(tpx) + abs(tpy) > pinchMove)) {
                                twoMode = 1
                                gesture = 4
                            }
                            event.changes.forEach { it.consume() }
                            continue
                        }
                        gesture = 4
                        curZoom = (curZoom * event.calculateZoom()).coerceIn(VideoScale.MIN_ZOOM, VideoScale.MAX_ZOOM)
                        val pan = event.calculatePan()
                        curPx += pan.x; curPy += pan.y
                        transform(curZoom, curPx, curPy)
                        feedback.show(GestureKind.ZOOM, 0f, "${VideoScale.zoomPercent(curZoom)}%")
                        event.changes.forEach { it.consume() }
                    } else if (!twoFinger && gesture != 4 && gesture != 7) {
                        val c: PointerInputChange = event.changes.firstOrNull() ?: break
                        val d = c.positionChange()
                        dx += d.x; dy += d.y
                        if (gesture == 0 && (abs(dx) > slop || abs(dy) > slop)) {
                            gesture = when {
                                onSub -> if (abs(dx) > abs(dy)) 8 else 9
                                // Area hitam di luar gambar: pergantian mode seperti sebelumnya (didahulukan).
                                abs(dy) > abs(dx) && zoneCheck?.invoke(down.position, w, h) == true -> if ((dy < 0) == zoneSwipeUp) 6 else -1
                                // Tiga zona horizontal; diagonal (ambigu) diabaikan, satu gerakan = satu aksi.
                                abs(dy) > abs(dx) -> when (com.localify.app.domain.video.VideoGestureZones.verticalAction(down.position.x, w, dx, dy, cfg.brightness, cfg.volume, centerSwitch, zoneSwipeUp)) {
                                    com.localify.app.domain.video.VerticalAction.BRIGHTNESS -> 2
                                    com.localify.app.domain.video.VerticalAction.VOLUME -> 3
                                    com.localify.app.domain.video.VerticalAction.MODE_SWITCH -> 6
                                    com.localify.app.domain.video.VerticalAction.NONE -> -1
                                }
                                abs(dx) > abs(dy) -> if (!seekOn) -1 else if (s.canSeek) 1 else {
                                    feedback.show(GestureKind.INFO, 0f, com.localify.app.domain.video.SeekAvailability.UNSUPPORTED_MESSAGE); -1
                                }
                                else -> -1
                            }
                            startBrightness = activity?.windowBrightness() ?: 0.5f
                            startVolume = am.getStreamVolume(AudioManager.STREAM_MUSIC)
                        }
                        when (gesture) {
                            1 -> {
                                if (!seekStarted) { seekStarted = true; seekStartPos = s.positionMs; liveBucket = seekStartPos / LIVE_SEEK_STEP_MS }
                                seekDelta = com.localify.app.domain.video.VideoGestureSettings.seekDeltaMs(dx, w, cfg.seekSensitivity, s.durationMs)
                                val target = (seekStartPos + seekDelta).coerceIn(0L, s.durationMs.coerceAtLeast(0L))
                                // Pemutaran langsung: video utama ikut lompat tiap melewati kelipatan 5 dtk selama jari menggeser.
                                if (s.durationMs > 0 && target / LIVE_SEEK_STEP_MS != liveBucket) {
                                    liveBucket = target / LIVE_SEEK_STEP_MS
                                    liveMoved = true
                                    liveSeek((liveBucket * LIVE_SEEK_STEP_MS).coerceIn(0L, s.durationMs))
                                }
                                if (s.durationMs > 0) { seekProgress((target.toFloat() / s.durationMs).coerceIn(0f, 1f)); seekShown = true }
                                feedback.show(GestureKind.SEEK, 0f, (if (seekDelta >= 0) "+" else "-") + formatDuration(abs(seekDelta)) + "  ›  " + formatDuration(target))
                            }
                            2 -> {
                                val b = (startBrightness - dy / h * BRIGHTNESS_GAIN).coerceIn(0.01f, 1f)
                                activity?.setWindowBrightness(b)
                                feedback.show(GestureKind.BRIGHTNESS, b, "${(b * 100).roundToInt()}%")
                            }
                            3 -> {
                                val v = (startVolume - dy / h * maxVolume * 1.2f).roundToInt().coerceIn(0, maxVolume)
                                am.setStreamVolume(AudioManager.STREAM_MUSIC, v, 0)
                                feedback.show(GestureKind.VOLUME, v.toFloat() / maxVolume, "$v/$maxVolume")
                            }
                            5 -> { curPx += d.x; curPy += d.y; transform(curZoom, curPx, curPy) }
                            6 -> if (!zoneFired && abs(dy) > zoneDistance) { zoneFired = true; zoneSwipe() }
                            8 -> if (!subFired && abs(dx) > zoneDistance) {
                                subFired = true
                                if (subHandler?.onJump(if (dx > 0) 1 else -1) == false) feedback.show(GestureKind.INFO, 0f, "Lompat baris: hanya subtitle impor atau lirik")
                            }
                            9 -> subHandler?.onMove(-d.y / h * 100f)
                        }
                        if (gesture > 0) c.consume()
                    }
                } while (event.changes.any { it.pressed })
                } finally {
                    if (seekShown) seekProgress(null)
                }
                if (gesture == 7 || gesture == 9) subHandler?.onEnd()
                // Skala yang hampir 100% ditempelkan kembali ke 100% (posisi geser ikut dikembalikan).
                if (gesture == 4 && abs(curZoom - 1f) < ZOOM_SNAP) transform(1f, 0f, 0f)
                if (gesture == 1) { seekProgress(null); seek((seekStartPos + seekDelta).coerceIn(0L, s.durationMs.coerceAtLeast(0L))) }
            }
        }
}

/** Tombol skala: ketuk = mode berikutnya (Pas, Rentangkan, Potong, 100%, Kostum, ...), tahan = dialog pilihan. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ScaleButton(modifier: Modifier, tint: Color, onCycle: () -> Unit, onLongPress: () -> Unit, iconSize: androidx.compose.ui.unit.Dp = 24.dp) {
    Box(
        modifier.combinedClickable(onClick = onCycle, onLongClick = onLongPress),
        contentAlignment = Alignment.Center
    ) {
        Icon(Icons.Default.AspectRatio, contentDescription = "Skala video (ketuk: berikutnya, tahan: pilihan)", tint = tint, modifier = Modifier.size(iconSize))
    }
}

/** true bila [p] (koordinat lapisan gestur selebar [w] x [h]) jatuh di area hitam di luar gambar video. */
internal fun outsideVideo(
    p: Offset, w: Float, h: Float, s: PlaybackState, mode: VideoScaleMode, aspect: VideoAspectPreset, zoom: Float, panX: Float, panY: Float
): Boolean {
    if (s.audioOnly) return false
    val (vw, vh) = VideoScale.displaySize(s.videoWidth, s.videoHeight, s.videoPixelRatio, s.videoRotation)
    if (vw <= 0f || vh <= 0f) return false
    return VideoScale.layout(w, h, vw, vh, mode, aspect.value, zoom, panX, panY).isOutside(p.x, p.y)
}

/**
 * Gestur di atas teks subtitle (ala MX Player): [onJump] geser mendatar ke baris sebelumnya (-1) atau berikutnya (+1), [onMove] geser tegak memindah
 * posisi (perubahan jarak-dari-bawah dalam persen tinggi), [onScale] cubit mengubah ukuran teks (faktor per kejadian), [onEnd] gestur selesai
 * (simpan). [bounds] = batas teks subtitle di koordinat lapisan gestur, null bila tidak ada subtitle tampil.
 */
interface SubtitleGestureHandler {
    fun bounds(): androidx.compose.ui.geometry.Rect?
    /** false bila tidak ada daftar baris untuk dilompati (mis. subtitle tertanam). */
    fun onJump(direction: Int): Boolean
    fun onMove(deltaPercent: Float)
    fun onScale(factor: Float)
    fun onEnd()
}
