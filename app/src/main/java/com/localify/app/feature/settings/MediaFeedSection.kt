package com.localify.app.feature.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.FilterChip
import com.localify.app.core.design.ListItem
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.viewModelScope
import com.localify.app.domain.feed.FeedOrder
import com.localify.app.domain.feed.MediaFeedSettings
import com.localify.app.domain.feed.MiniPlayerLayout
import com.localify.app.domain.repository.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Pengaturan Media Feed: tampilan, isi rekomendasi, dan urutan. Mengikuti pola dan gaya pengaturan Header Home. */
@Composable
fun MediaFeedSection(settings: MediaFeedSettings, onChange: (MediaFeedSettings) -> Unit) {
    var showPhotoFolders by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    if (showPhotoFolders) FolderPermissionDialog(photo = true, onDismiss = { showPhotoFolders = false })
    Column {
        ListItem(
            headlineContent = { Text("Aktifkan Media Feed") },
            supportingContent = { Text("Tarik panel di bawah layar Sedang Diputar untuk membuka feed video, Shorts, musik, dan foto.") },
            trailingContent = { Switch(settings.enabled, { onChange(settings.copy(enabled = it)) }) }
        )
        if (!settings.enabled) return@Column

        SubHeader("Tampilan")
        ListItem(
            headlineContent = { Text("Tampilkan info file") },
            supportingContent = { Text("Resolusi, ukuran, dan folder di bawah judul video.") },
            trailingContent = { Switch(settings.showFileInfo, { onChange(settings.copy(showFileInfo = it)) }) }
        )
        ListItem(
            headlineContent = { Text("Refresh otomatis") },
            supportingContent = { Text("Saat tab feed dibuka lagi dan isinya sudah berumur 10 menit atau lebih, feed dimuat ulang. Tidak ada refresh saat feed tidak dibuka.") },
            trailingContent = { Switch(settings.autoRefresh, { onChange(settings.copy(autoRefresh = it)) }) }
        )
        ChipRow("Tata letak mini player", "Posisi video saat feed terbuka. Lebar penuh menampilkan video memenuhi lebar layar.") {
            FilterChip(settings.miniLayout == MiniPlayerLayout.LEFT_TEXT, { onChange(settings.copy(miniLayout = MiniPlayerLayout.LEFT_TEXT)) }, { Text("Kiri + teks") })
            FilterChip(settings.miniLayout == MiniPlayerLayout.FULL_WIDTH, { onChange(settings.copy(miniLayout = MiniPlayerLayout.FULL_WIDTH)) }, { Text("Lebar penuh") })
        }

        SubHeader("Preview video")
        ListItem(
            headlineContent = { Text("Preview saat ditahan") },
            supportingContent = { Text("Tahan kartu video untuk melihat cuplikan beberapa frame, tanpa memutar video.") },
            trailingContent = { Switch(settings.previewEnabled, { onChange(settings.copy(previewEnabled = it)) }) }
        )
        if (settings.previewEnabled) ChipRow("Durasi preview", "3 sampai 10 detik.") {
            MediaFeedSettings.PREVIEW_OPTIONS.forEach { s -> FilterChip(settings.previewSeconds == s, { onChange(settings.copy(previewSeconds = s)) }, { Text("$s detik") }) }
        }
        if (settings.previewEnabled) ChipRow("Frame rate preview", "Frame per detik pada cuplikan. Lebih tinggi = lebih halus, tetapi lebih banyak ekstraksi frame (CPU, baterai, memori); berlaku hanya untuk preview Media Feed.") {
            com.localify.app.domain.feed.FramePreview.FPS_OPTIONS.forEach { f -> FilterChip(settings.previewFps == f, { onChange(settings.copy(previewFps = f)) }, { Text("$f fps") }) }
        }

        ListItem(
            headlineContent = { Text("Folder foto") },
            supportingContent = { Text("Pilih folder foto untuk rekomendasi Media Feed dengan File Manager Localify. Terpisah dari izin folder audio dan video.") },
            trailingContent = { androidx.compose.material3.OutlinedButton(onClick = { showPhotoFolders = true }) { Text("Kelola") } }
        )
        SubHeader("Isi rekomendasi")
        ListItem(
            headlineContent = { Text("Rekomendasi Shorts") },
            supportingContent = { Text("Rak video vertikal di antara video.") },
            trailingContent = { Switch(settings.shorts, { onChange(settings.copy(shorts = it)) }) }
        )
        ListItem(
            headlineContent = { Text("Rekomendasi musik") },
            supportingContent = { Text("Lagu dan rak Shorts musik di antara video.") },
            trailingContent = { Switch(settings.music, { onChange(settings.copy(music = it)) }) }
        )
        ListItem(
            headlineContent = { Text("Community Post") },
            supportingContent = { Text("Kartu foto dari galeri (butuh izin foto; hanya dibaca di perangkat).") },
            trailingContent = { Switch(settings.community, { onChange(settings.copy(community = it)) }) }
        )
        if (settings.community) ListItem(
            headlineContent = { Text("Foto acak") },
            supportingContent = { Text("Mati: foto tampil berurutan dari yang terbaru.") },
            trailingContent = { Switch(settings.randomPhotos, { onChange(settings.copy(randomPhotos = it)) }) }
        )

        SubHeader("Urutan")
        ChipRow("Urutan video", "Acak, dari yang terbaru, atau campuran terbaru dan acak.") {
            listOf(FeedOrder.RANDOM to "Acak", FeedOrder.NEWEST to "Terbaru", FeedOrder.MIXED to "Campuran").forEach { (o, label) ->
                FilterChip(settings.order == o, { onChange(settings.copy(order = o)) }, { Text(label) })
            }
        }
        ListItem(
            headlineContent = { Text("Hindari duplikat") },
            supportingContent = { Text("Item yang baru tampil tidak diulang sebelum yang lain.") },
            trailingContent = { Switch(settings.avoidDuplicates, { onChange(settings.copy(avoidDuplicates = it)) }) }
        )
    }
}

@HiltViewModel
class MediaFeedSettingsViewModel @Inject constructor(private val repository: SettingsRepository) : androidx.lifecycle.ViewModel() {
    val settings: StateFlow<MediaFeedSettings> = repository.observeMediaFeed().stateIn(viewModelScope, SharingStarted.Eagerly, MediaFeedSettings())
    fun set(s: MediaFeedSettings) { viewModelScope.launch { repository.setMediaFeed(s) } }
}
