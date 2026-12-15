package com.localify.app.feature.video

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.localify.app.core.window.ImmersiveWindowEffect
import com.localify.app.core.window.windowContainer
import com.localify.app.core.window.windowContent

/**
 * Menu ⋮ video sebagai jendela (bukan menu kecil): judul, tombol tutup, dan isi yang bisa digulir; lebar dan tinggi lega. Latar mengikuti
 * transparansi pilihan pengguna; redup di belakang dibuat tipis supaya video tetap terlihat saat transparansi disetel.
 */
@Composable
internal fun VideoMenuWindow(
    onDismiss: () -> Unit, title: String = "Menu video", right: (@Composable ColumnScope.() -> Unit)? = null,
    /** true = kolom kanan (layar lebar) tetap di tempat; hanya kolom kiri yang menggulir (mis. sampel Peningkat Video yang harus selalu terlihat). */
    rightPinned: Boolean = false,
    /** Hanya layar sempit (satu kolom): isi yang tetap di atas dan tidak ikut menggulir (mis. pratinjau subtitle). Diabaikan di layar lebar. */
    pinnedTop: (@Composable ColumnScope.() -> Unit)? = null,
    left: @Composable ColumnScope.() -> Unit
) {
    // Layar lebar (lanskap): dua kolom berdampingan supaya tidak perlu banyak menggulir; layar sempit: satu kolom.
    val wide = right != null && LocalConfiguration.current.screenWidthDp >= 600
    val maxH = (LocalConfiguration.current.screenHeightDp * 0.92f).dp
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        ImmersiveWindowEffect()
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect { window?.setDimAmount(0.25f) }
        Surface(
            Modifier.fillMaxWidth(0.94f).widthIn(max = if (wide) 860.dp else 520.dp).heightIn(max = maxH),
            shape = MaterialTheme.shapes.extraLarge,
            color = windowContainer(MaterialTheme.colorScheme.surfaceContainerHigh, com.localify.app.domain.ui.WindowRole.OVERLAY),
            contentColor = windowContent(MaterialTheme.colorScheme.onSurface),
            tonalElevation = 0.dp
        ) {
            Column {
                Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, contentDescription = "Tutup") }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                if (wide && rightPinned) Row(Modifier.weight(1f, fill = false).padding(bottom = 10.dp)) {
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), content = left)
                    Column(Modifier.weight(1f), content = right!!)
                } else if (wide) Row(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(bottom = 10.dp)) {
                    Column(Modifier.weight(1f), content = left)
                    Column(Modifier.weight(1f), content = right!!)
                } else Column(Modifier.weight(1f, fill = false)) {
                    pinnedTop?.invoke(this)
                    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(bottom = 10.dp)) { left(); right?.invoke(this) }
                }
            }
        }
    }
}
