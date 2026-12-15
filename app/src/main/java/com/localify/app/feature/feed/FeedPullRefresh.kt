package com.localify.app.feature.feed

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.localify.app.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Tarik-untuk-segarkan Media Feed. Hanya tarikan JARI di puncak daftar (sisa gulir turun yang tidak dipakai daftar) yang dihitung, dengan redaman 0,5x;
 * dilepas setelah [thresholdPx] → [onRefresh] dijalankan (mesin refresh yang sama dengan refresh otomatis) dan posisi tertahan di [holdPx] sampai
 * [awaitDone] selesai; sebelum ambang → kembali ke 0 dengan pegas. Offset hanya dibaca di fase gambar (graphicsLayer/Canvas), tanpa recomposition per frame.
 */
@Stable
class FeedPullState(private val scope: CoroutineScope, val thresholdPx: Float) {
    var offset by mutableFloatStateOf(0f); private set
    private val maxPx = thresholdPx * 1.7f
    val holdPx = thresholdPx * 0.75f
    var enabled = true
    var onRefresh: () -> Boolean = { false }
    var awaitDone: suspend () -> Unit = {}
    private var job: Job? = null
    private var triggered = false

    val progress: Float get() = (offset / thresholdPx)

    private fun cancelAnim() { job?.cancel(); job = null }

    val connection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (!enabled || source != NestedScrollSource.Drag || offset <= 0f || available.y >= 0f) return Offset.Zero
            cancelAnim()
            val d = maxOf(available.y, -offset / DAMP) // tarikan balik ke atas mengurangi offset dulu sebelum daftar bergulir
            offset = (offset + d * DAMP).coerceAtLeast(0f)
            return Offset(0f, d)
        }

        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            if (!enabled || source != NestedScrollSource.Drag || available.y <= 0f) return Offset.Zero
            if (triggered) return Offset.Zero // sedang menyegarkan: tarikan tambahan tidak dihitung
            cancelAnim()
            offset = (offset + available.y * DAMP).coerceAtMost(maxPx)
            return Offset(0f, available.y)
        }

        override suspend fun onPreFling(available: Velocity): Velocity {
            if (offset <= 0f) return Velocity.Zero
            release(); return available
        }
    }

    private fun release() {
        cancelAnim()
        val go = enabled && !triggered && offset >= thresholdPx && onRefresh()
        job = scope.launch {
            if (go) {
                triggered = true
                try {
                    animate(offset, holdPx, 0f, spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium)) { v, _ -> offset = v }
                    awaitDone() // mengikuti proses nyata: berhenti segera saat daftar baru terpasang, tanpa jeda buatan
                } finally { triggered = false }
            }
            animate(offset, 0f, 0f, spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)) { v, _ -> offset = v }
        }
    }

    private companion object { const val DAMP = 0.5f }
}

/**
 * Indikator Localify: cincin yang terisi mengikuti tarikan dengan logo berputar halus; saat ambang tercapai logo "membal" sekali dan cincin penuh
 * (siap dilepas); saat menyegarkan cincin berputar. [progress] dan [spinning] dibaca di fase gambar.
 */
@Composable
fun LocalifyRefreshIndicator(progress: () -> Float, spinning: () -> Boolean, modifier: Modifier = Modifier) {
    val primary = MaterialTheme.colorScheme.primary
    val spin by rememberInfiniteTransition(label = "spin").animateFloat(0f, 360f, infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart), label = "spinAngle")
    val ready by androidx.compose.runtime.remember { androidx.compose.runtime.derivedStateOf { progress() >= 1f && !spinning() } }
    val pop by animateFloatAsState(if (ready) 1.14f else 1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium), label = "pop")
    Box(modifier.size(40.dp).scale(pop).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(40.dp)) {
            val stroke = Stroke(width = 2.5.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
            val inset = stroke.width / 2
            val arc = Size(size.width - stroke.width, size.height - stroke.width)
            if (spinning()) rotate(spin) { drawArc(primary, 0f, 270f, false, Offset(inset, inset), arc, style = stroke) }
            else drawArc(primary, -90f, progress().coerceIn(0f, 1f) * 360f, false, Offset(inset, inset), arc, style = stroke)
        }
        androidx.compose.foundation.Image(
            painterResource(R.drawable.ic_stat_localify), null,
            Modifier.size(20.dp).graphicsLayer { rotationZ = if (spinning()) 0f else progress().coerceIn(0f, 1.2f) * 160f },
            colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(primary)
        )
    }
}
