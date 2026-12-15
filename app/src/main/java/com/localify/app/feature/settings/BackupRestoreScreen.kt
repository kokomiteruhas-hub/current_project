package com.localify.app.feature.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localify.app.core.design.Spacing
import com.localify.app.domain.backup.BackupData
import com.localify.app.domain.backup.RestoreSummary
import com.localify.app.navigation.LocalAppNavigator
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Settings → Data dan penyimpanan → Backup & Restore. Backup manual satu berkas JSON lewat SAF; Restore = Merge (tidak menghapus apa pun). */
@Composable
fun BackupRestoreScreen(viewModel: BackupRestoreViewModel = hiltViewModel()) {
    val navigator = LocalAppNavigator.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val createLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri -> if (uri != null) viewModel.createBackup(uri) }
    com.localify.app.core.window.ImmersivePageEffect(com.localify.app.domain.ui.ImmersivePage.SETTINGS) // sub-halaman Pengaturan ikut saklar immersive Pengaturan
    val endPad = if (com.localify.app.core.window.rememberImmersiveHidden()) com.localify.app.core.window.ImmersiveBackSpace else androidx.compose.ui.unit.Dp.Hairline
    val openLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) viewModel.loadForRestore(uri) }

    Column(Modifier.verticalScroll(rememberScrollState())) {
        Row(Modifier.padding(Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { navigator.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali") }
            Text("Backup & Restore", style = MaterialTheme.typography.titleLarge)
        }
        Column(Modifier.padding(start = Spacing.md, end = Spacing.md, bottom = endPad), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(Spacing.sm)) {
            Text(
                "Simpan playlist, favorit, riwayat, statistik, bookmark video, dan pengaturan ke satu berkas JSON. " +
                    "Lirik, subtitle, Folder Rules, tema, wallpaper, file media, dan model AI tidak disertakan.",
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                "Berkas tidak dienkripsi dan memuat nama playlist serta lokasi media. Simpan di tempat yang Anda percaya.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                "Backup terakhir: " + (state.lastBackupAt?.let { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(it)) } ?: "belum ada"),
                style = MaterialTheme.typography.bodyMedium
            )
            Button(
                onClick = { createLauncher.launch("localify-backup-" + SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date()) + ".json") },
                enabled = !state.busy, modifier = Modifier.fillMaxWidth()
            ) { Text("Create Backup") }
            OutlinedButton(onClick = { openLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) {
                Text("Restore Backup")
            }
            Text(
                "Restore menggabungkan: hanya menambah yang belum ada dan tidak menghapus data apa pun. Item yang lagu atau videonya belum ditemukan di perangkat ini dilewati " +
                    "(tetap aman di berkas backup; bookmark video tetap dipulihkan).",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (state.busy) Text("Memproses…", style = MaterialTheme.typography.bodyMedium)
            state.message?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary) }
            state.summary?.let { SummaryText(it) }
        }
    }

    state.preview?.let { data ->
        com.localify.app.core.window.ImmersiveAlertDialog(
            onDismissRequest = viewModel::cancelPreview,
            title = { Text("Restore backup ini?") },
            text = { Text(previewText(data)) },
            confirmButton = { TextButton(onClick = viewModel::confirmRestore) { Text("Restore (gabung)") } },
            dismissButton = { TextButton(onClick = viewModel::cancelPreview) { Text("Batal") } }
        )
    }
}

@Composable
private fun SummaryText(s: RestoreSummary) {
    val lines = buildList {
        add("Ditambahkan: ${s.songFavorites + s.videoFavorites} favorit, ${s.playlists + s.videoPlaylists} playlist baru, ${s.playlistItems + s.videoPlaylistItems} isi playlist, " +
            "${s.songHistory + s.videoHistory} riwayat, ${s.watchHistory} History, ${s.videoStats} statistik video, ${s.bookmarks} bookmark, ${s.settings} pengaturan.")
        if (s.duplicates > 0) add("${s.duplicates} entri sudah ada (dilewati).")
        if (s.missingMedia > 0) add("${s.missingMedia} entri dilewati karena lagu/videonya tidak ditemukan di perangkat ini.")
        if (s.unavailableBookmarks > 0) add("${s.unavailableBookmarks} bookmark dipulihkan tetapi videonya belum ditemukan (tidak tersedia sampai videonya ada).")
    }
    Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(Spacing.xs)) {
        Text("Restore selesai.", style = MaterialTheme.typography.titleSmall)
        lines.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
    }
}

private fun previewText(d: BackupData): String =
    "Dibuat: " + DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(d.createdAt)) + "\n" +
        "${d.songFavorites.size + d.videoFavorites.size} favorit, ${d.playlists.size + d.videoPlaylists.size} playlist, " +
        "${d.songHistory.size + d.videoHistory.size} riwayat, ${d.watchHistory.size} History, ${d.videoStats.size} statistik video, ${d.bookmarks.size} bookmark, ${d.settings.size} pengaturan.\n\n" +
        "Data digabung dengan yang ada sekarang; tidak ada yang dihapus."
