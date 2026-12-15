package com.localify.app.feature.video

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.localify.app.domain.video.AbRepeat

/**
 * Kartu kecil "Ulangi A-B" (ala MX Player) di pojok kanan bawah, tepat di atas bilah waktu: tombol A dan B menyimpan posisi sekarang (waktu tampil di
 * tombol), ikon panah di tengah mengosongkan keduanya, X menutup kartu (ulang tetap berjalan bila A dan B sudah diatur). Tidak memblokir HUD di sekitarnya.
 */
@Composable
internal fun BoxScope.AbRepeatPanel(
    visible: Boolean, ab: AbRepeat, onSetA: () -> Unit, onSetB: () -> Unit, onClear: () -> Unit, onClose: () -> Unit,
    bottomInset: androidx.compose.ui.unit.Dp = AB_PANEL_BOTTOM
) {
    androidx.compose.animation.AnimatedVisibility(visible, Modifier.fillMaxSize(), enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(200)), exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(160))) { Box(Modifier.fillMaxSize()) {
    val accent = MaterialTheme.colorScheme.primary
    val p = com.localify.app.core.window.overlayPanelColors()
    Column(
        Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = 12.dp, bottom = bottomInset)
            .width(200.dp)
            .background(p.bg, RoundedCornerShape(10.dp))
            .border(BorderStroke(1.dp, p.border), RoundedCornerShape(10.dp))
            .pointerInput(Unit) { detectTapGestures { } } // ketukan di kartu tidak sampai ke lapisan gestur
            .padding(start = 10.dp, end = 4.dp, top = 2.dp, bottom = 8.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Ulangi A-B", Modifier.weight(1f), color = p.fg, style = MaterialTheme.typography.labelLarge)
            Box(Modifier.size(32.dp).clickable(onClick = onClose), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.Close, contentDescription = "Tutup", tint = p.fg, modifier = Modifier.size(18.dp))
            }
        }
        Row(Modifier.fillMaxWidth().padding(end = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            PointButton("A", ab.a, ab.a != null, accent, Modifier.weight(1f), onSetA)
            Box(Modifier.size(28.dp).clickable(onClick = onClear), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.SwapHoriz, contentDescription = "Kosongkan A-B", tint = if (ab.a != null) accent else p.fg, modifier = Modifier.size(20.dp))
            }
            PointButton("B", ab.b, ab.b != null, accent, Modifier.weight(1f), onSetB)
        }
    }
    }
    }
}

/** Jarak kartu dari bawah: bilah waktu (grafik + slider) dan baris kontrol bawah, agar kartu berada tepat di atas bilah waktu. */
private val AB_PANEL_BOTTOM = 108.dp

@Composable
private fun PointButton(name: String, positionMs: Long?, set: Boolean, accent: Color, modifier: Modifier, onClick: () -> Unit) {
    val p = com.localify.app.core.window.overlayPanelColors()
    Box(
        modifier.height(34.dp).background(if (set) accent.copy(alpha = 0.25f) else p.inner2, RoundedCornerShape(6.dp)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            if (positionMs == null) name else "$name ${formatDuration(positionMs)}",
            color = if (set) accent else p.fg, style = MaterialTheme.typography.labelMedium, maxLines = 1, textAlign = TextAlign.Center
        )
    }
}
