package com.localify.app.feature.settings

import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import com.localify.app.core.design.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localify.app.core.design.Spacing
import com.localify.app.domain.scanner.CanonicalKey

/**
 * Lirik untuk lagu hasil "Temukan media otomatis": `.lrc` hanya terbaca lewat folder SAF, jadi (B) pengguna dipandu
 * memberi akses per folder dan (C) bisa mengimpor banyak `.lrc` sekaligus dengan pratinjau kecocokan.
 */
@Composable
fun LyricsAccessSection(
    onPickFolder: (Uri) -> Unit,
    viewModel: LyricsAccessViewModel = hiltViewModel()
) {
    val folders by viewModel.folders.collectAsStateWithLifecycle()
    val plan by viewModel.plan.collectAsStateWithLifecycle()
    val result by viewModel.result.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.refresh() }

    val treeLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) { onPickFolder(uri); viewModel.refresh() }
    }
    // Pemilih dalam aplikasi: hanya berkas .lrc (banyak sekaligus), tidak tercampur berkas lain.
    var showLrcPicker by remember { mutableStateOf(false) }
    if (showLrcPicker) {
        com.localify.app.feature.files.FilePickerDialog(
            title = "Pilih berkas lirik",
            extensions = listOf("lrc"),
            multiple = true,
            rememberKey = "lyrics_import",
            onResult = { uris -> showLrcPicker = false; viewModel.preview(uris.map { it.toString() }) },
            onDismiss = { showLrcPicker = false }
        )
    }

    Column {
        Text(
            "Lirik .lrc hanya terbaca dari folder yang kamu beri akses. Beri akses ke folder berikut agar lirik otomatis " +
                "dimuat (lagu tidak digandakan), atau impor banyak berkas .lrc sekaligus. Android membatasi folder " +
                "Download dan akar penyimpanan; folder itu tidak bisa diberi akses.",
            Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        folders.forEach { d ->
            ListItem(
                headlineContent = { Text("/" + d.path) },
                supportingContent = { Text("${d.trackCount} lagu tanpa akses lirik") },
                trailingContent = {
                    TextButton(onClick = {
                        treeLauncher.launch(initialTreeUri(d.volume, d.path))
                    }) { Text("Beri akses") }
                }
            )
        }
        OutlinedButton(
            onClick = { showLrcPicker = true },
            enabled = !busy,
            modifier = Modifier.padding(horizontal = Spacing.md)
        ) { Text("Impor banyak .lrc") }
    }

    plan?.let { p ->
        val m = p.match
        com.localify.app.core.window.ImmersiveAlertDialog(
            onDismissRequest = viewModel::dismissPlan,
            title = { Text("Pratinjau impor lirik") },
            text = {
                Text(
                    "${m.matched.size} cocok dengan lagu" +
                        (if (p.alreadyHaveLyrics > 0) " (${p.alreadyHaveLyrics} dilewati: sudah punya lirik)" else "") +
                        ".\n${m.ambiguous.size} ambigu (lebih dari satu lagu cocok): dilewati.\n" +
                        "${m.unmatched.size} tidak ditemukan lagunya.\n\n" +
                        m.matched.take(5).joinToString("\n") { it.first.fileName } +
                        if (m.matched.size > 5) "\n…" else ""
                )
            },
            confirmButton = { Button(onClick = viewModel::confirm, enabled = m.matched.isNotEmpty() && !busy) { Text("Simpan") } },
            dismissButton = { TextButton(onClick = viewModel::dismissPlan) { Text("Batal") } }
        )
    }
    result?.let { r ->
        com.localify.app.core.window.ImmersiveAlertDialog(
            onDismissRequest = viewModel::dismissResult,
            title = { Text("Impor selesai") },
            text = {
                Text("${r.imported} lirik disimpan, ${r.skippedHasLyrics} dilewati (sudah punya lirik)" +
                    (if (r.invalid > 0) ", ${r.invalid} berkas tidak valid." else "."))
            },
            confirmButton = { TextButton(onClick = viewModel::dismissResult) { Text("OK") } }
        )
    }
}

/** Lokasi awal pemilih folder: folder lagu di volume itu (hanya saran; pengguna tetap memilih sendiri). */
private fun initialTreeUri(volume: String, path: String): Uri? = runCatching {
    val docVolume = if (volume == CanonicalKey.PRIMARY) "primary" else volume
    DocumentsContract.buildDocumentUri(CanonicalKey.EXTERNAL_STORAGE_AUTHORITY, "$docVolume:" + path.trimEnd('/'))
}.getOrNull()
