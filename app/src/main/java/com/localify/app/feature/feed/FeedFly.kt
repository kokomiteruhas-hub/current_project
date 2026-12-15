package com.localify.app.feature.feed

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.localify.app.feature.video.VideoUi
import kotlin.math.roundToInt

/** Batas kartu di koordinat akar (diperbarui tanpa recomposition); dipakai sebagai titik awal transisi pilih rekomendasi. */
class BoundsHolder { var rect: Rect? = null }

fun Modifier.flyOrigin(holder: BoundsHolder): Modifier = onGloballyPositioned { holder.rect = it.boundsInRoot() }

/** Satu transisi "kartu terbang": gambar kartu membesar/mengecil dari [from] ke [to] lalu memudar menampakkan tujuan yang sebenarnya. */
class FeedFlySpec(
    val key: Long, val from: Rect, val to: Rect, val fromCorner: Dp, val toCorner: Dp,
    /** true = tujuan layar penuh: latar hitam pemutar ikut menguat (Shorts). */
    val dimBackground: Boolean, val content: @Composable () -> Unit
)

object FeedFly {
    val spec = mutableStateOf<FeedFlySpec?>(null)
    private var counter = 0L
    /** Memulai transisi; permintaan baru menggantikan yang berjalan (interruptible). [from] null (kartu belum terukur) = tanpa animasi. */
    fun start(from: Rect?, to: Rect, fromCorner: Dp, toCorner: Dp, dimBackground: Boolean, content: @Composable () -> Unit) {
        VideoUi.feedFlyBg.floatValue = if (dimBackground) 0f else 1f
        if (from == null || from.width <= 0f || from.height <= 0f) { spec.value = null; VideoUi.feedFlyBg.floatValue = 1f; return }
        spec.value = FeedFlySpec(++counter, from, to, fromCorner, toCorner, dimBackground, content)
    }
}

private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

/** Digambar di atas pemutar (dipasang setelah VideoPlayerHost). Hanya GPU/layout selama ~440 ms; tanpa pemutar, dekoder, atau penundaan tambahan. */
@Composable
fun FeedFlyOverlay() {
    val s = FeedFly.spec.value
    DisposableEffect(Unit) { onDispose { VideoUi.feedFlyBg.floatValue = 1f } }
    if (s == null) return
    val t = remember(s.key) { Animatable(0f) }
    LaunchedEffect(s.key) {
        t.animateTo(1f, tween(DURATION_MS, easing = FastOutSlowInEasing)) { if (s.dimBackground) VideoUi.feedFlyBg.floatValue = value }
        VideoUi.feedFlyBg.floatValue = 1f
        if (FeedFly.spec.value?.key == s.key) FeedFly.spec.value = null
    }
    val density = androidx.compose.ui.platform.LocalDensity.current
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .layout { m, _ ->
                    val p = t.value
                    val w = lerp(s.from.width, s.to.width, p).roundToInt().coerceAtLeast(1)
                    val h = lerp(s.from.height, s.to.height, p).roundToInt().coerceAtLeast(1)
                    val placeable = m.measure(Constraints.fixed(w, h))
                    layout(w, h) { placeable.place(IntOffset(lerp(s.from.left, s.to.left, p).roundToInt(), lerp(s.from.top, s.to.top, p).roundToInt())) }
                }
                .graphicsLayer { alpha = if (t.value < FADE_FROM) 1f else ((1f - t.value) / (1f - FADE_FROM)).coerceIn(0f, 1f) }
                .clip(androidx.compose.foundation.shape.RoundedCornerShape(lerp(s.fromCorner.value, s.toCorner.value, 0.5f).dp))
        ) { s.content() }
    }
}

private const val DURATION_MS = 440
private const val FADE_FROM = 0.72f
