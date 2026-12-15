package com.localify.app.feature.feed

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.localify.app.domain.feed.FeedTransform
import com.localify.app.domain.feed.MiniSpec
import com.localify.app.domain.model.PlaybackState
import com.localify.app.feature.video.VideoPlayerViewModel
import com.localify.app.feature.video.VideoUi

/**
 * Lapisan kontrol mini player video di Media Feed; digambar VideoPlayerHost DI ATAS kotak video yang sama (satu TextureView), jadi
 * kontrol melayang dan tidak menambah tinggi layout: Previous, Play/Pause, Next dalam satu pil di dalam video bawah (tombol 38 dp,
 * Previous/Next 34 dp, jarak 8 dp, latar 60%), progress bar tipis 3 dp di tepi bawah. Previous/Next mengikuti antrean pemutar video nyata.
 * Muncul bertahap pada separuh akhir transformasi ([FeedTransform.alphaIn]).
 */
@Composable
fun BoxScope.FeedMiniOverlay(viewModel: VideoPlayerViewModel, state: PlaybackState, spec: MiniSpec) {
    val feedVm: MediaFeedViewModel = androidx.hilt.navigation.compose.hiltViewModel()
    val canPrevious by feedVm.canPrevious.collectAsStateWithLifecycle()
    // Auto-hide Previous/Play/Next: tampil saat ada sentuhan di area playback (pengamat Initial, tidak mengonsumsi, jadi tidak mengganggu seek/gestur lain), hilang setelah 5 dtk tanpa interaksi.
    // Selama feed bertransformasi, ada jari di layar, atau item berganti, kontrol tetap tampil dan hitungan diulang. Tombol baru bisa ditekan bila sudah terlihat saat jari turun.
    var shown by remember { mutableStateOf(true) }
    var touching by remember { mutableStateOf(false) }
    var tick by remember { mutableStateOf(0) }
    val armed = remember { booleanArrayOf(true) }
    val settledOpen by remember { derivedStateOf { VideoUi.feedProgress.floatValue >= 0.98f } }
    LaunchedEffect(tick, touching, settledOpen, state.current?.id) {
        if (!settledOpen || touching) { shown = true; return@LaunchedEffect }
        kotlinx.coroutines.delay(AUTO_HIDE_MS)
        shown = false
    }
    val ctrlAlpha by animateFloatAsState(if (shown) 1f else 0f, tween(if (shown) 180 else 320, easing = FastOutSlowInEasing), label = "miniControls")
    Box(
        Modifier.fillMaxSize().graphicsLayer { alpha = FeedTransform.alphaIn(VideoUi.feedProgress.floatValue) }.pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                armed[0] = shown; touching = true; shown = true
                // Geser ke bawah di area video = tutup panel (sama dengan menyeret handle): hanya saat feed terbuka penuh; ketukan dan geser lain tidak terganggu.
                val bridge = VideoUi.feedDrag
                val tracker = androidx.compose.ui.input.pointer.util.VelocityTracker()
                tracker.addPosition(down.uptimeMillis, down.position)
                var dragging = false
                var total = androidx.compose.ui.geometry.Offset.Zero
                do {
                    val ev = awaitPointerEvent(PointerEventPass.Initial)
                    val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                    tracker.addPosition(c.uptimeMillis, c.position)
                    val d = c.position - c.previousPosition
                    if (!dragging && bridge != null && VideoUi.feedProgress.floatValue >= 0.98f && !c.isConsumed) {
                        total += d
                        if (total.y > viewConfiguration.touchSlop && total.y > kotlin.math.abs(total.x) * 1.5f) { dragging = true; bridge.start() }
                    } else if (dragging) { bridge?.by(d.y); c.consume() }
                } while (ev.changes.any { it.pressed })
                if (dragging) bridge?.release(tracker.calculateVelocity().y)
                touching = false; tick++
            }
        }
    ) {
        Row(
            Modifier.align(Alignment.BottomCenter).offset(x = (-2).dp).padding(bottom = 6.dp)
                .graphicsLayer { alpha = ctrlAlpha; val s = 0.92f + 0.08f * ctrlAlpha; scaleX = s; scaleY = s }
                .clip(CircleShape).background(Color.Black.copy(alpha = 0.6f)).padding(horizontal = 10.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically
        ) {
            OverlayButton(Icons.Default.SkipPrevious, "Sebelumnya (riwayat Media Feed)", 34.dp, canPrevious, false) { if (armed[0]) feedVm.feedPrevious() }
            OverlayButton(if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, "Putar atau jeda", 38.dp, true, true) { if (armed[0]) viewModel.togglePlayPause() }
            OverlayButton(Icons.Default.SkipNext, "Berikutnya (rekomendasi Media Feed)", 34.dp, true, false) { if (armed[0]) feedVm.feedNext() }
        }
        if (spec.iconsOverVideo) {
            Row(Modifier.align(Alignment.TopEnd).padding(6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OverlayButton(Icons.Default.Fullscreen, "Layar penuh", 32.dp, true, false) { VideoUi.fullscreen.value = true }
                OverlayButton(Icons.Default.Close, "Tutup Media Feed", 32.dp, true, false) { VideoUi.feedCloseRequest.value = VideoUi.feedCloseRequest.value + 1 }
            }
        }
    }
}

@Composable
private fun OverlayButton(icon: androidx.compose.ui.graphics.vector.ImageVector, description: String, size: androidx.compose.ui.unit.Dp, enabled: Boolean, primary: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(size).clip(CircleShape).background(if (primary) Color.White else Color.White.copy(alpha = 0.14f)).clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = description, Modifier.size(size * 0.55f), tint = (if (primary) Color(0xFF121212) else Color.White).copy(alpha = if (enabled) 1f else 0.38f))
    }
}

private const val AUTO_HIDE_MS = 5_000L

/**
 * HUD musik di dalam album compact (seperti [FeedMiniOverlay] video): pil Previous/Play/Next dan bilah waktu tipis di tepi bawah album, hilang otomatis setelah
 * 5 detik tanpa interaksi (fade + skala), muncul lagi dengan sentuhan di album (pengamat Initial, tidak mengonsumsi; ketukan yang hanya memunculkan tidak menekan tombol).
 * Tetap tampil selama jari menyentuh atau feed belum terbuka penuh. Muncul bertahap pada separuh akhir transformasi ([FeedTransform.alphaIn]).
 */
@Composable
fun BoxScope.MusicMiniHud(playerVm: com.localify.app.feature.player.PlayerViewModel, state: PlaybackState) {
    val feedVm: MediaFeedViewModel = androidx.hilt.navigation.compose.hiltViewModel()
    val canPrevious by feedVm.canPrevious.collectAsStateWithLifecycle()
    var shown by remember { mutableStateOf(true) }
    var touching by remember { mutableStateOf(false) }
    var tick by remember { mutableStateOf(0) }
    val armed = remember { booleanArrayOf(true) }
    val settledOpen by remember { derivedStateOf { VideoUi.feedProgress.floatValue >= 0.98f } }
    LaunchedEffect(tick, touching, settledOpen, state.current?.id) {
        if (!settledOpen || touching) { shown = true; return@LaunchedEffect }
        kotlinx.coroutines.delay(HUD_HIDE_MS)
        shown = false
    }
    val ctrlAlpha by animateFloatAsState(if (shown) 1f else 0f, tween(if (shown) 180 else 320, easing = FastOutSlowInEasing), label = "musicHud")
    Box(
        Modifier.fillMaxSize().graphicsLayer { alpha = FeedTransform.alphaIn(VideoUi.feedProgress.floatValue) }.pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                armed[0] = shown; touching = true; shown = true
                do { val ev = awaitPointerEvent(PointerEventPass.Initial) } while (ev.changes.any { it.pressed })
                touching = false; tick++
            }
        }
    ) {
        if (ctrlAlpha > 0.02f) {
            Row(
                Modifier.align(Alignment.BottomCenter).offset(x = (-2).dp).padding(bottom = 6.dp)
                    .graphicsLayer { alpha = ctrlAlpha; val s = 0.92f + 0.08f * ctrlAlpha; scaleX = s; scaleY = s }
                    .clip(CircleShape).background(Color.Black.copy(alpha = 0.6f)).padding(horizontal = 10.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically
            ) {
                OverlayButton(Icons.Default.SkipPrevious, "Sebelumnya (riwayat Media Feed)", 34.dp, canPrevious, false) { if (armed[0]) feedVm.feedPrevious() }
                OverlayButton(if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, "Putar atau jeda", 38.dp, true, true) { if (armed[0]) playerVm.togglePlayPause() }
                OverlayButton(Icons.Default.SkipNext, "Berikutnya (rekomendasi Media Feed)", 34.dp, true, false) { if (armed[0]) feedVm.feedNext() }
            }
        }
    }
}

private const val HUD_HIDE_MS = 5_000L
