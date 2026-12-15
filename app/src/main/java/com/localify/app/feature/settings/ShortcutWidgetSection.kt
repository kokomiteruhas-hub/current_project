package com.localify.app.feature.settings

import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import com.localify.app.core.design.ListItem
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.localify.app.data.shortcut.ShortcutWidgetData
import com.localify.app.data.shortcut.ShortcutWidgetPrefs
import com.localify.app.data.shortcut.WidgetItem
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class ShortcutWidgetViewModel @Inject constructor(@ApplicationContext private val context: Context, data: ShortcutWidgetData) : ViewModel() {
    init { ShortcutWidgetPrefs.init(context) }

    /** Isi widget dengan nama terkini (urutan sama dengan daftar tersimpan). */
    @OptIn(ExperimentalCoroutinesApi::class)
    val items: StateFlow<List<WidgetItem>> = ShortcutWidgetPrefs.items.mapLatest { data.resolve(it).items }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun move(i: WidgetItem, delta: Int) = ShortcutWidgetPrefs.move(context, i.target, delta)
    fun remove(i: WidgetItem) = ShortcutWidgetPrefs.remove(context, i.target)
    fun setScrimOn(on: Boolean) = ShortcutWidgetPrefs.setScrimOn(context, on)
    fun setScrim(p: Int) = ShortcutWidgetPrefs.setScrimPercent(context, p)
    fun setOpacity(p: Int) = ShortcutWidgetPrefs.setBgOpacity(context, p)
    fun setBlur(p: Int) = ShortcutWidgetPrefs.setBgBlur(context, p)
    fun clearBackground() = ShortcutWidgetPrefs.clearBackground(context)
    fun setBackground(uri: android.net.Uri): Boolean = ShortcutWidgetPrefs.setBackground(context, uri)
    val hasBackground: Boolean get() = ShortcutWidgetPrefs.bgFile(context).exists()
}

/**
 * Pengaturan Widget "Localify Shortcuts": isi (urutan, hapus dari widget saja; folder/playlist sumber tidak tersentuh), wallpaper widget sendiri, dan scrim.
 * Terpisah dari Theme Studio. Menambah item dilakukan dari menu ⋮ folder/playlist.
 */
@Composable
fun ShortcutWidgetSection(vm: ShortcutWidgetViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val items by vm.items.collectAsStateWithLifecycle()
    val scrimOn by ShortcutWidgetPrefs.scrimOn.collectAsState()
    val scrim by ShortcutWidgetPrefs.scrimPercent.collectAsState()
    val bgVersion by ShortcutWidgetPrefs.bgVersion.collectAsState()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null && !vm.setBackground(uri)) Toast.makeText(context, "Gambar tidak bisa dibaca.", Toast.LENGTH_SHORT).show()
    }
    var sliderValue by remember(scrim) { mutableFloatStateOf(scrim.toFloat()) }
    val opacity by ShortcutWidgetPrefs.bgOpacity.collectAsState()
    val blur by ShortcutWidgetPrefs.bgBlur.collectAsState()
    var blurValue by remember(blur) { mutableFloatStateOf(blur.toFloat()) }
    var opacityValue by remember(opacity) { mutableFloatStateOf(opacity.toFloat()) }
    Column {
        ListItem(
            headlineContent = { Text("Widget Shortcut") },
            supportingContent = { Text("Pasang widget \"Localify Shortcuts\" di Home Screen. Tambahkan folder atau playlist lewat menu ⋮ masing-masing (\"Tambahkan ke Widget Shortcut\").") }
        )
        if (items.isEmpty()) ListItem(headlineContent = { Text("Belum ada item") })
        items.forEachIndexed { index, item ->
            ListItem(
                leadingContent = { Icon(if (item.isFolder) Icons.Default.Folder else Icons.Default.PlaylistPlay, null) },
                headlineContent = { Text(item.label, maxLines = 1) },
                trailingContent = {
                    Row {
                        IconButton(onClick = { vm.move(item, -1) }, enabled = index > 0) { Icon(Icons.Default.ArrowUpward, contentDescription = "Naikkan") }
                        IconButton(onClick = { vm.move(item, 1) }, enabled = index < items.lastIndex) { Icon(Icons.Default.ArrowDownward, contentDescription = "Turunkan") }
                        IconButton(onClick = { vm.remove(item) }) { Icon(Icons.Default.Delete, contentDescription = "Hapus dari Widget Shortcut") }
                    }
                }
            )
        }
        ListItem(
            headlineContent = { Text("Wallpaper widget") },
            supportingContent = { Text(if (bgVersion > 0L) "Gambar sendiri dipakai. Tidak memengaruhi Theme Studio." else "Latar bawaan Localify.") },
            trailingContent = {
                Row {
                    TextButton(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { Text("Pilih gambar") }
                    if (bgVersion > 0L) TextButton(onClick = { vm.clearBackground() }) { Text("Bawaan") }
                }
            }
        )
        ListItem(
            headlineContent = { Text("Opasitas latar widget") },
            supportingContent = { Text("${opacityValue.toInt()}% — 0% = transparan (wallpaper Home Screen terlihat). Hanya mengatur latar widget.") }
        )
        Slider(
            value = opacityValue, onValueChange = { opacityValue = it }, onValueChangeFinished = { vm.setOpacity(opacityValue.toInt()) },
            valueRange = 0f..100f, modifier = Modifier.padding(horizontal = 16.dp)
        )
        if (bgVersion > 0L) {
            ListItem(
                headlineContent = { Text("Blur wallpaper widget") },
                supportingContent = { Text("${blurValue.toInt()}% — memburamkan gambar wallpaper widget sendiri. Tidak memburamkan wallpaper Home Screen dan tidak memengaruhi tile.") }
            )
            Slider(
                value = blurValue, onValueChange = { blurValue = it }, onValueChangeFinished = { vm.setBlur(blurValue.toInt()) },
                valueRange = 0f..100f, modifier = Modifier.padding(horizontal = 16.dp)
            )
        }
        ListItem(
            headlineContent = { Text("Scrim") },
            supportingContent = { Text("Lapisan gelap di atas wallpaper agar teks dan ikon terbaca.") },
            trailingContent = { Switch(scrimOn, { vm.setScrimOn(it) }) }
        )
        if (scrimOn) Slider(
            value = sliderValue, onValueChange = { sliderValue = it }, onValueChangeFinished = { vm.setScrim(sliderValue.toInt()) },
            valueRange = 0f..80f, modifier = Modifier.padding(horizontal = 16.dp)
        )
    }
}
