package com.localify.app.feature.video

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.roundToInt

/**
 * SATU-SATUNYA penggerak progres sesi Shorts ([VideoUi.shortsReveal]), berjalan di jam frame Compose (selaras vsync): masuk 0 -> 1 saat sesi aktif dan
 * layar penuh terbuka; keluar 1 -> 0 saat layar penuh ditutup (Back) sementara sesi masih ada. Memulai arah lain membatalkan yang berjalan dan
 * meneruskannya dari nilai saat ini (tidak ada lompatan). Selesai keluar: titik asal, penahan permukaan, dan mode Shorts dibereskan. Selalu terpasang
 * (di LocalifyApp), tidak bergantung pada kapan [VideoPlayerHost] terpasang.
 */
@Composable
fun ShortsRevealDriver(viewModel: VideoPlayerViewModel = hiltViewModel()) {
    val shorts by VideoUi.shortsMode.collectAsStateWithLifecycle()
    val full by VideoUi.fullscreen.collectAsStateWithLifecycle()
    val active = shorts && full
    LaunchedEffect(active) {
        if (active) {
            VideoUi.shortsClosing.value = false
            animate(VideoUi.shortsReveal.floatValue, 1f, animationSpec = tween(ENTER_MS, easing = FastOutSlowInEasing)) { v, _ -> VideoUi.shortsReveal.floatValue = v }
        } else if (VideoUi.shortsMode.value) {
            VideoUi.shortsClosing.value = true
            // Kembali ke kartu hanya bila item yang tampil masih kartu yang diketuk (belum digeser ke Shorts lain); selain itu fade/skala sederhana.
            VideoUi.shortsOrigin.value?.let { if (it.mediaId != viewModel.state.value.current?.id) VideoUi.shortsOrigin.value = null }
            // Playback utama dipulihkan sejak awal animasi keluar (bukan setelah selesai): persiapan item berjalan paralel dengan animasi; animasi tidak menunggunya.
            viewModel.restoreMainNow()
            var completed = false
            try {
                animate(VideoUi.shortsReveal.floatValue, 0f, animationSpec = tween(EXIT_MS, easing = FastOutSlowInEasing)) { v, _ -> VideoUi.shortsReveal.floatValue = v }
                completed = true
            } finally {
                // Dibatalkan karena Shorts dibuka lagi: jangan membereskan sesi yang baru; selain itu (selesai / driver dilepas) bereskan.
                if (completed || !(VideoUi.shortsMode.value && VideoUi.fullscreen.value)) {
                    VideoUi.shortsOrigin.value = null
                    VideoUi.shortsReveal.floatValue = 0f
                    VideoUi.surfaceHold.value = true
                    VideoUi.shortsMode.value = false
                    VideoUi.shortsClosing.value = false
                }
            }
        }
    }
}

/**
 * Kartu Shorts yang membesar menjadi layar penuh dan sebaliknya (satu objek), digerakkan progres [VideoUi.shortsReveal] yang sama dengan fade layar
 * penuh di [VideoPlayerHost]. Murni visual: hanya `Image` (tanpa Surface/pointerInput, tidak menyerap sentuhan) dan hanya terkomposisi selama animasi.
 * Tanpa [VideoUi.shortsOrigin] yang valid Host memakai fade+skala sederhana.
 */
@Composable
fun ShortsFlyOverlay() {
    val origin by VideoUi.shortsOrigin.collectAsStateWithLifecycle()
    val o = origin ?: return
    val animating by remember { derivedStateOf { VideoUi.shortsReveal.floatValue < 0.995f } }
    if (!animating) return
    // Ukuran tujuan = container ini; ia saudara VideoPlayerHost di induk yang sama sehingga koordinatnya identik dengan rect layar penuh Host.
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val to = Rect(0f, 0f, constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
        androidx.compose.foundation.layout.Box(
            Modifier
                .layout { m, _ ->
                    val p = VideoUi.shortsReveal.floatValue.coerceIn(0f, 1f)
                    val w = lerp(o.rect.width, to.width, p).roundToInt().coerceAtLeast(1)
                    val h = lerp(o.rect.height, to.height, p).roundToInt().coerceAtLeast(1)
                    val pl = m.measure(Constraints.fixed(w, h))
                    layout(w, h) { pl.place(IntOffset(lerp(o.rect.left, to.left, p).roundToInt(), lerp(o.rect.top, to.top, p).roundToInt())) }
                }
                .graphicsLayer {
                    val p = VideoUi.shortsReveal.floatValue.coerceIn(0f, 1f)
                    // Penuh sampai p 0,9 lalu memudar (layar penuh Host baru menyala dari p 0,8): satu rumus simetris untuk masuk dan keluar.
                    alpha = if (p < FADE_FROM) 1f else ((1f - p) / (1f - FADE_FROM)).coerceIn(0f, 1f)
                    shape = RoundedCornerShape(lerp(12f, 0f, p).dp); clip = true
                }
        ) { Image(o.image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
    }
}

private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t
private const val FADE_FROM = 0.9f
private const val ENTER_MS = 420
private const val EXIT_MS = 380

/** Kartu asal masih layak dipakai: berukuran wajar dan beririsan dengan layar; selain itu transisi memakai fade sederhana. */
internal fun validShortsOrigin(rect: Rect?, windowW: Int, windowH: Int): Boolean =
    rect != null && rect.width > 8f && rect.height > 8f && rect.right > 0f && rect.bottom > 0f && rect.left < windowW && rect.top < windowH
