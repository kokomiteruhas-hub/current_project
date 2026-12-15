package com.localify.app.core.window

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import com.localify.app.feature.video.findMainActivity

/**
 * Efek tanpa tampilan untuk isi Dialog/AlertDialog/ModalBottomSheet: menerapkan status bar-sistem yang sama dengan halaman di bawahnya ke jendela dialog
 * ini, supaya dialog tidak memunculkan navigation bar saat mengambil fokus. Tidak berpengaruh bila tidak ada halaman immersive aktif.
 */
@Composable
fun ImmersiveWindowEffect() {
    val view = LocalView.current
    val window = (view.parent as? DialogWindowProvider)?.window ?: return
    val bars = LocalContext.current.findMainActivity()?.systemBars
    val dim = windowScrim().alpha
    SideEffect { bars?.applyTo(window, view); window.addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND); window.setDimAmount(dim) } // scrim: 40% (terang) / 50% (gelap); jendela yang menyetel sendiri (Visualizer) menimpa sesudahnya
}

/** AlertDialog dengan [ImmersiveWindowEffect]; tanda tangan sama dengan yang dipakai di layar penuh video, tampilan tidak berubah. */
@Composable
fun ImmersiveAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: @Composable (() -> Unit)? = null,
    title: @Composable (() -> Unit)? = null,
    text: @Composable (() -> Unit)? = null,
    // Default sama dengan AlertDialog biasa, supaya semua dialog aplikasi memakai satu jalur window (warna tema, opasitas, scrim).
    icon: @Composable (() -> Unit)? = null,
    properties: androidx.compose.ui.window.DialogProperties = androidx.compose.ui.window.DialogProperties()
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = { ImmersiveWindowEffect(); confirmButton() },
        modifier = modifier, dismissButton = dismissButton, title = title, text = text, icon = icon, properties = properties,
        containerColor = windowContainer(androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerHigh),
        titleContentColor = windowContent(androidx.compose.material3.MaterialTheme.colorScheme.onSurface),
        textContentColor = windowContent(androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant)
    )
}

/** Mendaftarkan halaman ke pengelola bar sistem selama tampil dan [active]; dilepas otomatis saat keluar. Halaman tidak memanggil hide/show sendiri. */
@Composable
fun ImmersivePageEffect(page: com.localify.app.domain.ui.ImmersivePage, active: Boolean = true) {
    val bars = LocalContext.current.findMainActivity()?.systemBars
    androidx.compose.runtime.DisposableEffect(bars, page, active) {
        val id = if (active) bars?.request(page) else null
        onDispose { if (id != null) bars?.release(id) }
    }
}

/** true selama bar sistem disembunyikan (immersive aktif), supaya halaman menampilkan tombol Kembali sendiri. */
@Composable
fun rememberImmersiveHidden(): Boolean {
    val bars = LocalContext.current.findMainActivity()?.systemBars ?: return false
    val hidden by bars.hidden.collectAsState()
    return hidden
}

/**
 * Tombol Kembali untuk halaman immersive (tombol Kembali sistem tersembunyi). Bulat 44 dp, latar semi transparan, ditaruh di pojok kanan bawah
 * (sama dengan panah keluar di layar penuh video). Halaman menyisihkan ruang [ImmersiveBackSpace] di bawah isinya supaya tidak menimpa kontrol.
 */
val ImmersiveBackSpace = 56.dp

@Composable
fun BoxScope.ImmersiveBackButton(extraBottom: androidx.compose.ui.unit.Dp = 0.dp, avoid: androidx.compose.ui.geometry.Rect? = null, onClick: () -> Unit) {
    // Adaptif: bila jendela video mini ([avoid], koordinat akar) beririsan dengan tombol, tombol digeser naik tepat di atasnya (posisi diam diukur sebelum geseran).
    val rest = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    val gapPx = with(androidx.compose.ui.platform.LocalDensity.current) { 8.dp.toPx() }
    androidx.compose.material3.Surface(
        onClick = onClick,
        modifier = Modifier.align(androidx.compose.ui.Alignment.BottomEnd).padding(end = 16.dp, bottom = 6.dp + extraBottom).size(44.dp)
            .onGloballyPositioned { rest.value = it.boundsInRoot() }
            .graphicsLayer {
                val r = rest.value
                if (avoid != null && r != null && r.overlaps(avoid)) translationY = -(r.bottom - avoid.top + gapPx)
            },
        shape = androidx.compose.foundation.shape.CircleShape,
        color = androidx.compose.material3.MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f)
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) {
            androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
        }
    }
}

/**
 * Untuk isi DropdownMenu/Popup (jendela popup yang mengambil fokus): menerapkan penyembunyian bar sistem yang sama dengan halaman di bawahnya ke jendela popup
 * lewat pengendali inset view-nya, supaya menu ⋮ tampil seperti biasa tanpa memunculkan navigation bar saat mode immersive aktif.
 */
@Composable
fun ImmersivePopupEffect() {
    val hidden = rememberImmersiveHidden()
    val bars = LocalContext.current.findMainActivity()?.systemBars
    val view = LocalView.current
    SideEffect {
        if (hidden && android.os.Build.VERSION.SDK_INT >= 30) view.windowInsetsController?.let {
            it.systemBarsBehavior = android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            it.hide(if (bars?.currentMode == com.localify.app.domain.ui.BarsMode.NAV_HIDDEN) android.view.WindowInsets.Type.navigationBars() else android.view.WindowInsets.Type.systemBars())
        }
    }
}
