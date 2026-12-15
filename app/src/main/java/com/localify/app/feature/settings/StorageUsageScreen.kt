package com.localify.app.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localify.app.core.design.Spacing
import com.localify.app.core.window.windowTint
import com.localify.app.domain.storage.StorageFormat
import com.localify.app.domain.storage.StorageUsage
import com.localify.app.domain.ui.WindowRole
import com.localify.app.navigation.LocalAppNavigator

private enum class ClearTarget { THUMBS, CACHE }

/**
 * Settings -> Data dan penyimpanan -> Pemakaian penyimpanan. Total + bilah per jenis + baris: thumbnail video dan cache sementara bisa dibersihkan (konfirmasi dulu),
 * sampul lagu dan wallpaper hanya dilihat (dipakai aplikasi). Seluruh warna dari MaterialTheme (Theme Studio); latar kartu ikut "Transparansi window".
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StorageUsageScreen(viewModel: StorageUsageViewModel = hiltViewModel()) {
    val navigator = LocalAppNavigator.current
    val ui by viewModel.state.collectAsStateWithLifecycle()
    var confirm by remember { mutableStateOf<ClearTarget?>(null) }
    com.localify.app.core.window.ImmersivePageEffect(com.localify.app.domain.ui.ImmersivePage.SETTINGS)
    val endPad = if (com.localify.app.core.window.rememberImmersiveHidden()) com.localify.app.core.window.ImmersiveBackSpace else androidx.compose.ui.unit.Dp.Hairline
    val u = ui.usage ?: StorageUsage()
    val cs = MaterialTheme.colorScheme
    val card = cs.surfaceContainer.windowTint(WindowRole.SHEET)
    val cThumbs = cs.primary; val cArt = cs.tertiary; val cWall = cs.secondary; val cOther = cs.outline

    Column(Modifier.verticalScroll(rememberScrollState())) {
        Row(Modifier.padding(Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { navigator.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali") }
            Text("Pemakaian penyimpanan", style = MaterialTheme.typography.titleLarge)
        }
        Column(Modifier.padding(start = Spacing.md, end = Spacing.md, bottom = endPad), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(card).padding(16.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Dipakai Localify", style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                    Text(if (ui.usage == null) "…" else StorageFormat.bytes(u.total), style = MaterialTheme.typography.headlineSmall)
                }
                Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 10.dp).height(10.dp).clip(RoundedCornerShape(5.dp)).background(cs.surfaceVariant)) {
                    Segment(u.fraction(u.videoThumbs), cThumbs); Segment(u.fraction(u.songArtwork), cArt)
                    Segment(u.fraction(u.wallpapers), cWall); Segment(u.fraction(u.other), cOther)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Legend("Thumbnail video", cThumbs); Legend("Sampul lagu", cArt); Legend("Wallpaper", cWall); Legend("Lainnya", cOther)
                }
            }
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(card)) {
                UsageRow(Icons.Default.Photo, "Thumbnail video", "${StorageFormat.bytes(u.videoThumbs)} · dibuat ulang otomatis", clearEnabled = u.videoThumbs > 0 && !ui.busy, onClear = { confirm = ClearTarget.THUMBS })
                UsageRow(Icons.Default.MusicNote, "Sampul lagu", "${StorageFormat.bytes(u.songArtwork)} · hanya lihat", locked = true)
                UsageRow(Icons.Default.Wallpaper, "Wallpaper", "${StorageFormat.bytes(u.wallpapers)} · hapus lewat menu wallpaper", locked = true)
                UsageRow(Icons.Default.Folder, "Cache sementara", "${StorageFormat.bytes(u.cacheOther)} · aman dihapus", clearEnabled = u.cacheOther > 0 && !ui.busy, onClear = { confirm = ClearTarget.CACHE })
            }
            Text(
                "Yang bisa dibersihkan hanya cache. Sampul lagu, wallpaper, dan data lain dipakai aplikasi sehingga tidak dihapus dari sini.",
                style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant
            )
            ui.message?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = cs.primary) }
        }
    }

    confirm?.let { target ->
        val (title, bytes) = when (target) {
            ClearTarget.THUMBS -> "Bersihkan thumbnail video?" to u.videoThumbs
            ClearTarget.CACHE -> "Bersihkan cache sementara?" to u.cacheOther
        }
        com.localify.app.core.window.ImmersiveAlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(title) },
            text = { Text("Sekitar ${StorageFormat.bytes(bytes)} akan dibebaskan. " + if (target == ClearTarget.THUMBS) "Thumbnail dibuat ulang saat dibutuhkan; video dan data lain tidak terhapus." else "Video, lagu, dan data lain tidak terhapus.") },
            confirmButton = { TextButton(onClick = { confirm = null; if (target == ClearTarget.THUMBS) viewModel.clearThumbs() else viewModel.clearOtherCache() }) { Text("Bersihkan") } },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Batal") } }
        )
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.Segment(fraction: Float, color: Color) {
    if (fraction > 0f) Box(Modifier.weight(fraction).height(10.dp).background(color))
}

@Composable
private fun Legend(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(RoundedCornerShape(2.dp)).background(color))
        Text(label, Modifier.padding(start = 5.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun UsageRow(icon: ImageVector, title: String, detail: String, locked: Boolean = false, clearEnabled: Boolean = false, onClear: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(icon, contentDescription = null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (locked) Icon(Icons.Default.Lock, contentDescription = "Tidak bisa dihapus dari sini", Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        else TextButton(onClick = onClear, enabled = clearEnabled) { Text("Bersihkan") }
    }
}
