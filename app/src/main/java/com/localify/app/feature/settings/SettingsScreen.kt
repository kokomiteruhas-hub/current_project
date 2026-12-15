package com.localify.app.feature.settings

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import com.localify.app.core.design.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localify.app.core.design.Spacing
import com.localify.app.data.scanner.MediaStoreAccess
import com.localify.app.domain.playback.PlayPauseFade
import com.localify.app.core.design.components.SectionHeader
import com.localify.app.domain.model.ScanResult
import com.localify.app.domain.model.ScanState
import com.localify.app.navigation.LocalAppNavigator
import java.text.DateFormat
import java.util.Date

@Composable
fun SettingsScreen(viewModel: SettingsViewModel = hiltViewModel()) {
    com.localify.app.core.window.ImmersivePageEffect(com.localify.app.domain.ui.ImmersivePage.SETTINGS)
    val context = LocalContext.current
    val versionName = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "-"
    }
    val folders by viewModel.folders.collectAsStateWithLifecycle()
    val scanState by viewModel.scanState.collectAsStateWithLifecycle()
    val crossfade by viewModel.crossfadeSeconds.collectAsStateWithLifecycle()
    val playPauseFade by viewModel.playPauseFadeMs.collectAsStateWithLifecycle()
    val homeHeader by viewModel.homeHeader.collectAsStateWithLifecycle()
    val videoSeek by viewModel.videoSeek.collectAsStateWithLifecycle()
    val replayGain by viewModel.replayGain.collectAsStateWithLifecycle()
    val btAutoPlay by viewModel.bluetoothAutoPlay.collectAsStateWithLifecycle()
    var btPermissionDenied by remember { mutableStateOf(false) }
    val hasBtPermission = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
    val btPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        btPermissionDenied = !granted
        viewModel.setBluetoothAutoPlay(granted)
    }
    val mediaStoreVideoEnabled by viewModel.mediaStoreVideoEnabled.collectAsStateWithLifecycle()
    var videoDenied by remember { mutableStateOf(false) }
    val hasFullVideo = MediaStoreAccess.hasFullVideoPermission(context)
    val hasPartialVideo = MediaStoreAccess.hasPartialVideoPermission(context)
    val videoPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        val ok = MediaStoreAccess.hasAnyVideoPermission(context)
        videoDenied = !ok
        viewModel.setMediaStoreVideoEnabled(ok)
    }
    val thumbBytes by viewModel.thumbnailCacheBytes.collectAsStateWithLifecycle()
    androidx.compose.runtime.LaunchedEffect(Unit) { viewModel.refreshThumbnailCache() }
    val mediaStoreEnabled by viewModel.mediaStoreEnabled.collectAsStateWithLifecycle()
    val scanIncludeHidden by viewModel.scanIncludeHidden.collectAsStateWithLifecycle()
    var mediaDenied by remember { mutableStateOf(false) }
    val hasMediaPermission = MediaStoreAccess.hasPermission(context)
    val mediaPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        mediaDenied = !granted
        viewModel.setMediaStoreEnabled(granted)
    }
    val navigator = LocalAppNavigator.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) viewModel.onFolderPicked(uri)
    }
    val scanning = scanState is ScanState.Scanning
    var showLicense by remember { mutableStateOf(false) }
    var showFileFolders by remember { mutableStateOf(false) }
    if (showFileFolders) FileFolderDialog(onDismiss = { showFileFolders = false })
    val licenseText = remember(showLicense) { if (showLicense) readLicenseText(context) else "" }

    var openGroup by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    LazyColumn(Modifier.fillMaxSize()) {
        fun LazyListScope.plain(title: String, content: LazyListScope.() -> Unit) {
            item(key = "plain_$title") { SectionHeader(title) }
            content()
        }
        fun LazyListScope.group(title: String, content: LazyListScope.() -> Unit) {
            val open = openGroup == title
            item(key = "group_$title") { GroupHeader(title, open) { openGroup = if (open) null else title } }
            if (open) content()
        }
        plain("Folder musik") {
        item {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = Spacing.md),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                Button(onClick = { launcher.launch(null) }, enabled = !scanning) { Text("Tambah folder") }
                OutlinedButton(onClick = viewModel::rescan, enabled = !scanning && (folders.isNotEmpty() || mediaStoreEnabled)) {
                    Text("Pindai ulang")
                }
            }
        }
        item { ScanStatus(scanState) }
        if (folders.isEmpty()) {
            item {
                Text(
                    "Belum ada folder. Pilih folder yang berisi musikmu; subfolder ikut dipindai.",
                    Modifier.padding(Spacing.md),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (folders.isNotEmpty()) group("Folder terdaftar (${folders.size})") {
        items(folders, key = { it.id }) { folder ->
            ListItem(
                headlineContent = { Text(folder.displayName) },
                supportingContent = {
                    Text(
                        folder.lastScannedAt?.let { "Terakhir dipindai: " + DateFormat.getDateTimeInstance().format(Date(it)) }
                            ?: "Belum dipindai"
                    )
                },
                leadingContent = { Icon(Icons.Default.Folder, contentDescription = null) }
            )
        }
        }
        item {
            ListItem(
                headlineContent = { Text("Temukan media otomatis") },
                supportingContent = {
                    Text(
                        when {
                            mediaDenied -> "Izin ditolak, pengaturan tetap mati. Folder pilihanmu tetap bisa dipakai."
                            mediaStoreEnabled && !hasMediaPermission -> "Izin dicabut: pencarian otomatis tidak berjalan."
                            else -> "Mencari semua audio di penyimpanan tanpa memilih folder. Perlu izin membaca audio; " +
                                "lagu yang sama dengan folder pilihanmu tidak digandakan. Lirik .lrc hanya terbaca dari folder pilihan."
                        }
                    )
                },
                trailingContent = {
                    Switch(
                        checked = mediaStoreEnabled,
                        enabled = !scanning,
                        onCheckedChange = { enabled ->
                            when {
                                !enabled -> viewModel.setMediaStoreEnabled(false)
                                hasMediaPermission -> {
                                    mediaDenied = false
                                    viewModel.setMediaStoreEnabled(true)
                                }
                                else -> mediaPermissionLauncher.launch(MediaStoreAccess.requiredPermission())
                            }
                        }
                    )
                }
            )
        }
        item(key = "history_entry") { com.localify.app.feature.history.HistoryPreview(onOpen = { navigator.openHistory() }) }
        if (mediaStoreEnabled) {
            group("Lirik untuk lagu otomatis") {
                item { LyricsAccessSection(onPickFolder = viewModel::onFolderPicked) }
            }
        }
        }
        group("Aturan folder") {
        item { FolderRulesSection(includeHidden = scanIncludeHidden, onIncludeHiddenChange = viewModel::setScanIncludeHidden, onAddHiddenFolder = { showFileFolders = true }, toggleEnabled = !scanning) }
        }
        group("Video") {
        item {
            ListItem(
                headlineContent = { Text("Temukan video otomatis") },
                supportingContent = {
                    Text(
                        when {
                            videoDenied -> "Izin ditolak, pengaturan tetap mati. Video dari folder pilihanmu tetap muncul."
                            mediaStoreVideoEnabled && hasPartialVideo ->
                                "Akses sebagian: hanya video yang kamu pilih saat memberi izin yang terlihat. Daftar tidak lengkap; beri akses penuh di pengaturan aplikasi Android."
                            mediaStoreVideoEnabled && !hasFullVideo -> "Izin dicabut: pencarian video otomatis tidak berjalan."
                            else -> "Mencari semua video di penyimpanan tanpa memilih folder. Perlu izin membaca video; video yang sama dengan folder pilihanmu tidak digandakan."
                        }
                    )
                },
                trailingContent = {
                    Switch(
                        checked = mediaStoreVideoEnabled,
                        enabled = !scanning,
                        onCheckedChange = { enabled ->
                            when {
                                !enabled -> viewModel.setMediaStoreVideoEnabled(false)
                                MediaStoreAccess.hasAnyVideoPermission(context) -> {
                                    videoDenied = false
                                    viewModel.setMediaStoreVideoEnabled(true)
                                }
                                else -> videoPermissionLauncher.launch(MediaStoreAccess.videoPermissions())
                            }
                        }
                    )
                }
            )
        }
        item {
            ListItem(
                headlineContent = { Text("Cache thumbnail video") },
                supportingContent = {
                    Text("Ukuran: ${"%.1f".format(thumbBytes / 1_048_576.0)} MB. Dibuat ulang otomatis bila dibutuhkan; menghapusnya tidak menghapus video atau data apa pun.")
                },
                trailingContent = { TextButton(onClick = viewModel::clearThumbnailCache, enabled = thumbBytes > 0) { Text("Bersihkan") } }
            )
        }
        }
        group("Tema") {
        item {
            val navigator = com.localify.app.navigation.LocalAppNavigator.current
            ListItem(
                headlineContent = { Text("Theme Studio") },
                supportingContent = { Text("Mode gelap/terang/ikuti sistem, Dynamic Color, warna aksen dan palet, dengan pratinjau langsung.") },
                modifier = Modifier.clickable { navigator.openThemeStudio() }
            )
        }
        }
        group("Header Home") {
        item { HomeHeaderSection(homeHeader, viewModel::setHomeHeader) }
        }
        group("Media Feed") {
        item { val feedVm: MediaFeedSettingsViewModel = hiltViewModel(); val feed by feedVm.settings.collectAsStateWithLifecycle(); MediaFeedSection(feed, feedVm::set) }
        }
        group("Playlist Video") {
        item { PlaylistSection() }
        }
        group("Rekomendasi notifikasi") {
        item { RecommendationNotificationSection() }
        }
        group("Layar penuh imersif") {
        item { ImmersiveSection() }
        }
        group("Widget Shortcut") {
        item { ShortcutWidgetSection() }
        }
        group("Pemutar video") {
        item {
            ListItem(
                headlineContent = { Text("Seek presisi") },
                supportingContent = { Text("Hidup: saat video dijeda dan saat melepas bilah waktu, lompat ke bingkai yang tepat (bisa ada jeda pada video dengan keyframe jarang). Mati: lompat ke keyframe terdekat dan langsung jalan, seperti MX Player. Ketuk dua kali saat memutar selalu langsung jalan; titik A pada ulang A-B selalu tepat.") },
                trailingContent = { Switch(videoSeek.exact, { viewModel.setVideoSeek(videoSeek.copy(exact = it)) }) }
            )
        }
        item { SkipSecondsSetting(videoSeek.skipSeconds) { viewModel.setVideoSeek(videoSeek.copy(skipSeconds = it)) } }
        }
        group("Pemutaran lanjutan") {
        item { CrossfadeSetting(crossfade, viewModel::setCrossfade) }
        item { PlayPauseFadeSetting(playPauseFade, viewModel::setPlayPauseFade) }
        item { Text("Visualizer diatur langsung dari tombol di pemutar musik dan video.", Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        item {
            ReplayGainRow(
                "Smart Volume (ReplayGain)", "Menyamakan kenyaringan antar lagu dari tag ReplayGain bila ada; lagu tanpa tag tidak berubah. Hanya meredam; bekerja bersama Crossfade dan Equalizer.",
                replayGain.mode.label, com.localify.app.domain.audio.ReplayGainMode.entries.map { it.label to it.stored }
            ) { viewModel.setReplayGain(replayGain.copy(mode = com.localify.app.domain.audio.ReplayGainMode.fromStored(it))) }
        }
        if (replayGain.mode != com.localify.app.domain.audio.ReplayGainMode.OFF) item {
            ReplayGainRow(
                "Ruang naik", "Seluruh volume diturunkan sebesar ini agar lagu yang pelan bisa terdengar relatif lebih keras. 0 = tanpa ruang.",
                "${replayGain.headroomDb} dB", com.localify.app.domain.audio.ReplayGainSettings.HEADROOM_OPTIONS.map { "$it dB" to it.toString() }
            ) { viewModel.setReplayGain(replayGain.copy(headroomDb = it.toInt())) }
        }
        item {
            ListItem(
                headlineContent = { Text("Putar otomatis saat Bluetooth tersambung") },
                supportingContent = {
                    Text(
                        when {
                            btPermissionDenied -> "Izin Bluetooth ditolak, pengaturan tetap mati."
                            btAutoPlay && !hasBtPermission -> "Izin Bluetooth dicabut: putar otomatis tidak akan berjalan."
                            else -> "Memutar antrean terakhir saat speaker/headset Bluetooth tersambung. " +
                                "Bisa tidak berjalan bila Android membatasi aplikasi di latar belakang."
                        }
                    )
                },
                trailingContent = {
                    Switch(
                        checked = btAutoPlay,
                        onCheckedChange = { enabled ->
                            when {
                                !enabled -> viewModel.setBluetoothAutoPlay(false)
                                hasBtPermission -> {
                                    btPermissionDenied = false
                                    viewModel.setBluetoothAutoPlay(true)
                                }
                                else -> btPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                            }
                        }
                    )
                }
            )
        }
        item {
            ListItem(
                modifier = Modifier.clickable { navigator.openEqualizer() },
                headlineContent = { Text("Equalizer") },
                supportingContent = { Text("Atur band dan preset (bergantung perangkat)") }
            )
        }
        }
        group("Data dan penyimpanan") {
        item {
            ListItem(
                modifier = Modifier.clickable { navigator.openStatistics() },
                headlineContent = { Text("Statistik mendengarkan") },
                supportingContent = { Text("Lagu dan artis teratas, perkiraan waktu dengar") }
            )
        }
        item {
            ListItem(
                modifier = Modifier.clickable { navigator.openBackupRestore() },
                headlineContent = { Text("Backup & Restore") },
                supportingContent = { Text("Simpan atau pulihkan playlist, favorit, riwayat, bookmark, dan pengaturan (JSON)") }
            )
        }
        item {
            ListItem(
                modifier = Modifier.clickable { navigator.openStorageUsage() },
                headlineContent = { Text("Pemakaian penyimpanan") },
                supportingContent = { Text("Ruang yang dipakai Localify dan pembersihan cache") }
            )
        }
        item {
            ListItem(
                modifier = Modifier.clickable { navigator.openDiagnostics() },
                headlineContent = { Text("Diagnostik") },
                supportingContent = { Text("RAM yang dipakai dan perkiraan daya perangkat") }
            )
        }
        item { com.localify.app.feature.files.StorageAccessRows() }
        item {
            ListItem(
                modifier = Modifier.clickable { navigator.openTrash() },
                headlineContent = { Text("Sampah") },
                supportingContent = { Text("Pulihkan atau hapus permanen lagu dan video yang dibuang") }
            )
        }
        }
        group("Lirik AI") {
        item { AiLyricsSection() }
        }
        group("Romaji") {
        item { KanjiDictionarySection() }
        }
        plain("Lisensi") {
        item {
            ListItem(
                modifier = Modifier.clickable { showLicense = true },
                headlineContent = { Text("Lisensi sumber terbuka") },
                supportingContent = { Text("whisper.cpp dan model Whisper (MIT), Kuromoji (Apache-2.0)") }
            )
            if (showLicense) {
                com.localify.app.core.window.ImmersiveAlertDialog(
                    onDismissRequest = { showLicense = false },
                    title = { Text("Lisensi sumber terbuka") },
                    text = {
                        Text(
                            licenseText,
                            Modifier.verticalScroll(rememberScrollState()),
                            style = MaterialTheme.typography.bodySmall
                        )
                    },
                    confirmButton = { TextButton(onClick = { showLicense = false }) { Text("Tutup") } }
                )
            }
        }
        }
        plain("Tentang") {
        item {
            Text(
                "Gapless: ditangani mesin pemutar secara default; hasilnya bergantung pada metadata gapless file dan decoder perangkat (tidak ada pengaturan).",
                Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        item {
            Text(
                "Widget layar utama: tekan lama layar utama > Widget > Localify.",
                Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        item {
            Text(
                "Localify v$versionName — bekerja sepenuhnya offline.",
                Modifier.padding(horizontal = Spacing.md),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        }
    }
}

@Composable
private fun ScanStatus(state: ScanState) {
    when (state) {
        ScanState.Idle -> Unit
        is ScanState.Scanning -> {
            Text(
                if (state.total > 0) "Memindai… ${state.scanned}/${state.total}" else "Menyiapkan pemindaian…",
                Modifier.padding(Spacing.md),
                style = MaterialTheme.typography.bodyMedium
            )
            if (state.total > 0) {
                LinearProgressIndicator(
                    progress = { state.scanned.toFloat() / state.total },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.md)
                )
            } else {
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = Spacing.md))
            }
        }
        is ScanState.Finished -> Text(summary(state.result), Modifier.padding(Spacing.md), style = MaterialTheme.typography.bodyMedium)
        is ScanState.Failed -> Text(
            "Pemindaian gagal: ${state.message}",
            Modifier.padding(Spacing.md),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error
        )
    }
}

private fun readLicenseText(context: android.content.Context): String {
    val header = "Mesin: whisper.cpp (lisensi MIT).\nModel: Whisper dari OpenAI (lisensi MIT).\n" +
        "Pemecah kata Jepang: Kuromoji (Apache-2.0). Kamus kanji lengkap opsional memakai data mecab-ipadic (NAIST/ICOT).\n\n"
    fun asset(name: String): String = runCatching {
        context.assets.open("licenses/$name").bufferedReader().use { it.readText() }
    }.getOrElse { "Berkas lisensi tidak dapat dibuka." }
    val divider = "\n\n----------------------------------------\n\n"
    return header + "whisper.cpp\n\n" + asset("whisper.cpp-LICENSE.txt") +
        divider + "Kuromoji (pemberitahuan dan data kamus)\n\n" + asset("kuromoji-NOTICE.txt") +
        divider + "Kuromoji (Apache License 2.0)\n\n" + asset("kuromoji-LICENSE.txt")
}

private fun summary(r: ScanResult): String = buildString {
    append("Selesai: ${r.filesFound} file audio ditemukan, ${r.added} baru, ${r.updated} diperbarui")
    if (r.markedMissing > 0) append(", ${r.markedMissing} tidak tersedia")
    if (r.duplicatesSkipped > 0) append(", ${r.duplicatesSkipped} duplikat dilewati")
    if (r.lyricsImported > 0) append(", ${r.lyricsImported} lirik LRC dimuat")
    if (r.unreadableMetadata > 0) append(", ${r.unreadableMetadata} metadata tidak terbaca")
    if (r.videosFound > 0 || r.videosAdded > 0) append(", ${r.videosFound} video (${r.videosAdded} baru)")
    if (r.videosMissing > 0) append(", ${r.videosMissing} video tidak tersedia")
    if (r.excludedByRules > 0) append(", ${r.excludedByRules} dikecualikan aturan folder")
    append('.')
    if (r.skippedNoMedia > 0) {
        append(" ${r.skippedNoMedia} folder dilewati karena berisi .nomedia")
        if (r.filesFound == 0) append(" (0 media: folder berisi .nomedia)")
        append('.')
    }
}

@Composable
private fun CrossfadeSetting(seconds: Int, onSelect: (Int) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    ListItem(
        headlineContent = { Text("Crossfade (fade antar lagu)") },
        supportingContent = {
            Text("Volume turun di akhir lagu dan naik di awal lagu berikutnya. Bukan overlap sejati.")
        },
        trailingContent = {
            Box {
                TextButton(onClick = { expanded = true }) { Text(if (seconds == 0) "Mati" else "$seconds dtk") }
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) { com.localify.app.core.window.ImmersivePopupEffect()
                    listOf(0, 2, 4, 6, 8, 10, 12).forEach { option ->
                        DropdownMenuItem(
                            text = { Text(if (option == 0) "Mati" else "$option detik") },
                            onClick = {
                                expanded = false
                                onSelect(option)
                            }
                        )
                    }
                }
            }
        }
    )
}

@Composable
private fun PlayPauseFadeSetting(ms: Int, onSelect: (Int) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    ListItem(
        headlineContent = { Text("Fade saat putar dan jeda") },
        supportingContent = {
            Text(
                "Volume naik halus saat memutar dan turun halus sebelum jeda. Tidak berlaku untuk jeda otomatis " +
                    "dari sistem (mis. headset dicabut)."
            )
        },
        trailingContent = {
            Box {
                TextButton(onClick = { expanded = true }) { Text(PlayPauseFade.label(ms)) }
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) { com.localify.app.core.window.ImmersivePopupEffect()
                    PlayPauseFade.OPTIONS_MS.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(PlayPauseFade.label(option)) },
                            onClick = {
                                expanded = false
                                onSelect(option)
                            }
                        )
                    }
                }
            }
        }
    )
}

/** Judul grup pengaturan yang bisa dibuka dan ditutup; hanya satu grup terbuka sekali waktu agar daftar tetap ringkas. */
@Composable
private fun GroupHeader(title: String, open: Boolean, onToggle: () -> Unit) {
    ListItem(
        modifier = Modifier.clickable(onClick = onToggle),
        headlineContent = { Text(title, style = MaterialTheme.typography.titleMedium) },
        trailingContent = {
            Icon(
                if (open) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                contentDescription = if (open) "Tutup" else "Buka"
            )
        }
    )
    androidx.compose.material3.HorizontalDivider()
}

@Composable
private fun SkipSecondsSetting(seconds: Int, onSelect: (Int) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    ListItem(
        headlineContent = { Text("Lompatan ketuk dua kali") },
        supportingContent = { Text("Ketuk dua kali di sisi kiri atau kanan layar penuh melompat mundur atau maju sejauh ini.") },
        trailingContent = {
            Box {
                TextButton(onClick = { expanded = true }) { Text("$seconds dtk") }
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) { com.localify.app.core.window.ImmersivePopupEffect()
                    com.localify.app.domain.video.VideoSeekSettings.SKIP_OPTIONS.forEach { option ->
                        DropdownMenuItem(text = { Text("$option detik") }, onClick = { expanded = false; onSelect(option) })
                    }
                }
            }
        }
    )
}

@Composable
private fun ReplayGainRow(title: String, info: String, current: String, options: List<Pair<String, String>>, onSelect: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(info) },
        trailingContent = {
            Box {
                TextButton(onClick = { expanded = true }) { Text(current) }
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) { com.localify.app.core.window.ImmersivePopupEffect()
                    options.forEach { (label, value) -> DropdownMenuItem(text = { Text(label) }, onClick = { expanded = false; onSelect(value) }) }
                }
            }
        }
    )
}
