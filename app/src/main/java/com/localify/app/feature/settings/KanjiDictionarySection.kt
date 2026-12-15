package com.localify.app.feature.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import com.localify.app.core.design.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localify.app.core.design.Spacing
import com.localify.app.domain.lyrics.KanjiDictionaryCatalog

private const val DOWNLOAD_HINT = "repo1.maven.org/maven2/com/atilika/kuromoji/kuromoji-ipadic/0.9.0/"

/** Kamus kanji lengkap opsional untuk Romaji (FU-37). Hanya memakai token tema. */
@Composable
fun KanjiDictionarySection(viewModel: KanjiDictionarySettingsViewModel = hiltViewModel()) {
    val installed by viewModel.installed.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    var confirmDelete by remember { mutableStateOf(false) }
    val spec = KanjiDictionaryCatalog.IPADIC
    val sizeMb = Math.round(spec.sizeBytes / 1_048_576.0)

    // Pemilih dalam aplikasi: hanya berkas kamus (ekstensi sesuai), tidak tercampur berkas lain.
    var showPicker by remember { mutableStateOf(false) }
    if (showPicker) {
        com.localify.app.feature.files.FilePickerDialog(
            title = "Pilih berkas " + spec.fileName,
            extensions = listOf(spec.fileName.substringAfterLast('.')),
            rememberKey = "kuromoji",
            onResult = { uris -> showPicker = false; uris.firstOrNull()?.let { viewModel.import(it) } },
            onDismiss = { showPicker = false }
        )
    }

    Column(Modifier.fillMaxWidth()) {
        ListItem(
            headlineContent = { Text(spec.displayName) },
            supportingContent = {
                Text(
                    if (installed) "Terpasang, " + sizeMb + " MB. Romaji memakai kamus ini untuk bacaan kanji dan pemisah kata."
                    else "Opsional, belum terpasang. Tanpa ini Romaji memakai kamus kecil bawaan. Unduh " +
                        spec.fileName + " (sekitar " + sizeMb + " MB) dari " + DOWNLOAD_HINT + " lalu impor di sini."
                )
            },
            trailingContent = {
                if (installed) {
                    TextButton(onClick = { confirmDelete = true }, enabled = !busy) { Text("Hapus") }
                } else {
                    Button(onClick = { showPicker = true }, enabled = !busy) { Text("Impor") }
                }
            }
        )
        if (busy) {
            Text(
                "Memasang kamus, mohon tunggu...",
                Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm),
                style = MaterialTheme.typography.bodyMedium
            )
            LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = Spacing.md))
        }
        message?.let { text ->
            Text(
                text,
                Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm),
                style = MaterialTheme.typography.bodyMedium
            )
            TextButton(onClick = viewModel::clearMessage, modifier = Modifier.padding(horizontal = Spacing.sm)) {
                Text("Tutup pesan")
            }
        }
    }

    if (confirmDelete) {
        com.localify.app.core.window.ImmersiveAlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Hapus kamus kanji lengkap?") },
            text = { Text("File kamus dihapus dari perangkat. Romaji kembali memakai kamus kecil bawaan. Untuk memakainya lagi, impor ulang.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    viewModel.delete()
                }) { Text("Hapus") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Batal") } }
        )
    }
}
