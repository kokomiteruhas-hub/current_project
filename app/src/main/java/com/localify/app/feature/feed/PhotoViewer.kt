package com.localify.app.feature.feed

import android.net.Uri
import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.localify.app.data.feed.PhotoInfo
import com.localify.app.data.feed.PhotoInfoReader
import com.localify.app.domain.feed.PhotoZoom

private val SCRIM_TOP = Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent))
private val SCRIM_BOTTOM = Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f)))

/**
 * Penampil foto layar penuh: geser mendatar antar foto, cubit/ketuk dua kali untuk zoom, geser untuk menggeser gambar saat diperbesar (gestur
 * hanya dikonsumsi saat diperbesar atau dua jari, jadi geser antar foto tetap berjalan pada 1x), tombol Info (metadata yang tersedia saja), dan tutup.
 * Gambar didekode sekali pada ukuran terbatas (1600 px); zoom memakai transformasi grafis, tanpa dekode ulang.
 */
/** Permintaan membuka penampil foto dari mana pun (Media Feed); dirender sebagai lapisan di jendela utama oleh [PhotoViewerOverlay], bukan jendela dialog. */
object PhotoViewerHost {
    val request = kotlinx.coroutines.flow.MutableStateFlow<Pair<List<Uri>, Int>?>(null)
    fun open(uris: List<Uri>, start: Int) { request.value = uris to start }
}

/**
 * Lapisan penampil foto di atas SELURUH aplikasi (dipasang di MainActivity). Sengaja bukan Dialog: jendela dialog diukur Compose sebesar area di antara bar sistem lalu diletakkan di tengah,
 * sehingga saat bar navigasi/status disembunyikan (imersif) muncul celah yang memperlihatkan halaman di belakangnya. Sebagai lapisan di jendela utama, ia otomatis memenuhi layar
 * mengikuti mode bar sistem yang sedang berlaku, dan Back menutupnya lebih dulu.
 */
@Composable
fun PhotoViewerOverlay() {
    val req by PhotoViewerHost.request.collectAsState()
    req?.let { (uris, start) ->
        androidx.activity.compose.BackHandler { PhotoViewerHost.request.value = null }
        PhotoViewer(uris, start) { PhotoViewerHost.request.value = null }
    }
}

@Composable
internal fun PhotoViewer(uris: List<Uri>, start: Int, onClose: () -> Unit) {
    val pager = rememberPagerState(initialPage = start.coerceIn(0, uris.lastIndex), pageCount = { uris.size })
    var zoomed by remember { mutableStateOf(false) }
    var showInfo by remember { mutableStateOf(false) }
    // Menelan semua sentuhan agar halaman di bawahnya tidak ikut bereaksi.
    Box(Modifier.fillMaxSize().background(Color.Black).pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }) {
        HorizontalPager(pager, Modifier.fillMaxSize(), beyondViewportPageCount = 0, userScrollEnabled = !zoomed) { page ->
            ZoomableImage(uris[page], active = page == pager.currentPage) { z -> if (page == pager.currentPage) zoomed = z }
        }
        // Scrim atas dan bawah: teks dan tombol tetap terbaca di atas foto terang maupun gelap.
        Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().height(110.dp).background(SCRIM_TOP))
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(110.dp).background(SCRIM_BOTTOM))
        Row(Modifier.align(Alignment.TopCenter).fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${pager.currentPage + 1}/${uris.size}", color = Color.White, fontSize = 14.sp, modifier = Modifier.padding(start = 8.dp).weight(1f), style = MaterialTheme.typography.labelLarge.copy(shadow = androidx.compose.ui.graphics.Shadow(Color.Black, blurRadius = 6f)))
            IconButton(onClick = { showInfo = !showInfo }) { Icon(Icons.Default.Info, contentDescription = "Info foto", tint = Color.White) }
            IconButton(onClick = onClose) { Icon(Icons.Default.Close, contentDescription = "Tutup foto", tint = Color.White) }
        }
        if (showInfo) PhotoInfoPanel(uris[pager.currentPage], Modifier.align(Alignment.BottomCenter)) { showInfo = false }
    }
}

@Composable
private fun ZoomableImage(uri: Uri, active: Boolean, onZoomed: (Boolean) -> Unit) {
    val ctx = LocalContext.current
    var scale by remember(uri) { mutableFloatStateOf(1f) }
    var offset by remember(uri) { mutableStateOf(Offset.Zero) }
    var box by remember { mutableStateOf(IntSize.Zero) }
    // Foto lain di pager kembali ke 1x saat tidak aktif; status zoom dilaporkan agar pager tidak ikut bergeser saat diperbesar.
    LaunchedEffect(active) { if (!active) { scale = 1f; offset = Offset.Zero } }
    LaunchedEffect(scale, active) { if (active) onZoomed(scale > 1.01f) }
    Box(
        Modifier.fillMaxSize().onSizeChanged { box = it }
            .pointerInput(Unit) {
                detectTapGestures(onDoubleTap = { tap ->
                    val next = PhotoZoom.doubleTapScale(scale)
                    val c = Offset(box.width / 2f, box.height / 2f)
                    offset = PhotoZoom.clampOffset(PhotoZoom.offsetForTap(tap - c, next), next, box.width.toFloat(), box.height.toFloat())
                    scale = next
                })
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val multi = event.changes.count { it.pressed } > 1
                        // Satu jari pada 1x tidak dikonsumsi: pager menggeser antar foto. Dua jari atau sedang diperbesar: zoom/geser gambar.
                        if (multi || scale > 1.01f) {
                            val newScale = PhotoZoom.clampScale(scale * event.calculateZoom())
                            val pan = event.calculatePan()
                            offset = PhotoZoom.clampOffset(offset * (newScale / scale) + pan, newScale, box.width.toFloat(), box.height.toFloat())
                            scale = newScale
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
    ) {
        coil.compose.AsyncImage(
            model = coil.request.ImageRequest.Builder(ctx).data(uri).size(1600, 1600).build(),
            contentDescription = null, contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = scale; scaleY = scale; translationX = offset.x; translationY = offset.y }
        )
    }
}

@Composable
private fun PhotoInfoPanel(uri: Uri, modifier: Modifier, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val info by produceState<PhotoInfo?>(null, uri) { value = null; value = PhotoInfoReader.read(ctx, uri) }
    val rows = info?.let { i ->
        PhotoInfoReader.rows(i, { Formatter.formatFileSize(ctx, it) }, { java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT).format(java.util.Date(it)) })
    }
    Column(
        modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xE6121212)).clickable(onClick = onDismiss).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Info foto", color = Color.White, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Text("Ketuk untuk menutup", color = Color.White.copy(alpha = 0.6f), fontSize = 11.sp)
        }
        when {
            rows == null -> Text("Memuat...", color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp)
            rows.isEmpty() -> Text("Tidak ada informasi yang tersedia.", color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp)
            else -> rows.forEach { (k, v) ->
                Row {
                    Text(k, color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp, modifier = Modifier.padding(end = 12.dp).fillMaxWidth(0.32f))
                    Text(v, color = Color.White, fontSize = 13.sp)
                }
            }
        }
    }
}
