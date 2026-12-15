package com.localify.app.feature.feed

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.localify.app.domain.feed.FeedTransform
import com.localify.app.domain.feed.MiniLayout
import com.localify.app.feature.video.VideoUi

/**
 * Transformasi Sedang Diputar mengikuti progres feed (prototipe `render(p)`): judul/info/ikon bawah naik ~60 dp dan memudar (p 0 → 0,35); bilah waktu
 * dan kontrol utama BERPINDAH dan menyusut ke posisi di header feed (musik) atau di dalam kotak video mini (video), lalu bertukar halus dengan elemen
 * header yang muncul pada p 0,55 → 1. Posisi tujuan = hasil ukur header asli bila sudah pernah terbuka, selain itu perkiraan dari tata letak header.
 */
object FeedTargets {
    /** Album compact musik (kiri header), setinggi kotak video mini ([MUSIC_MINI_DP]); sumber tunggal untuk sampul, HUD, bilah waktu, dan tujuan kartu musik. */
    fun album(density: Density, topInsetPx: Float): Rect = with(density) {
        val left = MiniLayout.MARGIN_DP.dp.toPx(); val top = topInsetPx + MiniLayout.HANDLE_ROW_DP.dp.toPx(); val side = MUSIC_MINI_DP.dp.toPx()
        Rect(left, top, left + side, top + side)
    }

    fun transport(density: Density, widthPx: Float, topInsetPx: Float, video: Boolean): Rect = with(density) {
        if (video) {
            val mini = VideoUi.feedMiniBounds.value
            if (mini != null) {
                val w = 140.dp.toPx(); val h = 46.dp.toPx(); val cx = mini.center.x - 2.dp.toPx()
                return Rect(cx - w / 2, mini.bottom - 6.dp.toPx() - h, cx + w / 2, mini.bottom - 6.dp.toPx())
            }
        }
        // Musik: pil HUD di dalam album compact (bawah-tengah), sama dengan pil video di kotak video mini.
        val a = album(density, topInsetPx)
        val w = 140.dp.toPx(); val h = 46.dp.toPx(); val cx = a.center.x - 2.dp.toPx()
        Rect(cx - w / 2, a.bottom - 6.dp.toPx() - h, cx + w / 2, a.bottom - 6.dp.toPx())
    }

    /** Visualizer musik: kolom kanan album, penuh sampai margin kanan, dari bawah judul/artis (44 dp) sampai dasar album. */
    fun viz(density: Density, widthPx: Float, topInsetPx: Float): Rect = with(density) {
        val a = album(density, topInsetPx)
        Rect(a.right + MiniLayout.GAP_DP.dp.toPx(), a.top + 44.dp.toPx(), widthPx - MiniLayout.MARGIN_DP.dp.toPx(), a.bottom)
    }

    fun seek(density: Density, widthPx: Float, topInsetPx: Float, video: Boolean): Rect = with(density) {
        if (video) {
            val mini = VideoUi.feedMiniBounds.value
            if (mini != null) return Rect(mini.left, mini.bottom - 16.dp.toPx(), mini.right, mini.bottom)
        }
        // Musik: bilah waktu tipis di tepi bawah album compact.
        val a = album(density, topInsetPx)
        Rect(a.left, a.bottom - 16.dp.toPx(), a.right, a.bottom)
    }
}

/** Naik [shiftDp] dp dan memudar mengikuti progres feed (konten yang digantikan header feed). */
fun Modifier.feedFadeOut(shiftDp: Float): Modifier = graphicsLayer {
    val p = VideoUi.feedProgress.floatValue
    if (p > 0f) { translationY = -shiftDp.dp.toPx() * p; alpha = FeedTransform.alphaOut(p) }
}

/** Posisi/ukuran blok di keadaan diam; diisi [feedMoveTo]. */
class RestBounds { @Volatile var rect: Rect? = null }

/** Memindahkan dan menyusutkan blok dari posisinya ke [target] seiring progres feed; memudar saat elemen header menggantikannya (p 0,55 → 1). */
fun Modifier.feedMoveTo(rest: RestBounds, target: () -> Rect?): Modifier =
    onGloballyPositioned { if (VideoUi.feedProgress.floatValue <= 0.001f) rest.rect = com.localify.app.feature.video.npRestBounds(it) }
        .graphicsLayer {
            val p = VideoUi.feedProgress.floatValue
            val src = rest.rect; val t = if (p > 0f) target() else null
            if (p > 0f && src != null && t != null && src.width > 0f) {
                translationX = (t.center.x - src.center.x) * p
                translationY = (t.center.y - src.center.y) * p
                val s = FeedTransform.lerp(1f, (t.width / src.width).coerceIn(0.2f, 1f), p)
                scaleX = s; scaleY = s
                alpha = 1f - FeedTransform.alphaIn(p)
            }
        }





