package com.localify.app.feature.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import com.localify.app.core.design.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localify.app.core.design.Spacing
import com.localify.app.domain.ai.AiModelSpec
import com.localify.app.domain.ai.ModelCatalog
import com.localify.app.domain.ai.RamAdvice

private val LANGUAGES = listOf(
    "auto" to "Otomatis",
    "id" to "Indonesia",
    "en" to "Inggris",
    "ms" to "Melayu",
    "ja" to "Jepang",
    "ko" to "Korea"
)

@Composable
fun AiLyricsSection(viewModel: AiLyricsSettingsViewModel = hiltViewModel()) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val installed by viewModel.installedIds.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    var pendingSpec by remember { mutableStateOf<AiModelSpec?>(null) }
    var deleteSpec by remember { mutableStateOf<AiModelSpec?>(null) }

    // Pemilih dalam aplikasi: hanya menampilkan berkas model dengan ekstensi yang benar (mis. .bin), tidak tercampur berkas lain.
    var pickSpec by remember { mutableStateOf<AiModelSpec?>(null) }
    pickSpec?.let { spec ->
        com.localify.app.feature.files.FilePickerDialog(
            title = "Pilih berkas " + spec.fileName,
            extensions = listOf(spec.fileName.substringAfterLast('.')),
            rememberKey = "ai_model",
            onResult = { uris -> pendingSpec = null; pickSpec = null; uris.firstOrNull()?.let { viewModel.importModel(spec, it) } },
            onDismiss = { pickSpec = null; pendingSpec = null }
        )
    }

    Column(Modifier.fillMaxWidth()) {
        ListItem(
            headlineContent = { Text("Buat lirik dengan AI") },
            supportingContent = {
                Text(
                    "Mati secara bawaan. Prosesnya berjalan di perangkat, tanpa internet. " +
                        "Model dipasang dengan mengimpor berkas dari penyimpanan."
                )
            },
            trailingContent = { Switch(checked = settings.enabled, onCheckedChange = viewModel::setEnabled) }
        )

        ModelCatalog.all.forEach { spec ->
            val isInstalled = spec.id in installed
            val sizeMb = Math.round(spec.sizeBytes / 1_048_576.0)
            ListItem(
                headlineContent = { Text(spec.displayName + " (" + spec.tier + ")") },
                supportingContent = {
                    Column {
                        Text(
                            if (isInstalled) "Terpasang, " + sizeMb + " MB"
                            else "Belum terpasang, " + sizeMb + " MB. Pilih file " + spec.fileName + " dari penyimpanan."
                        )
                        if (RamAdvice.smallModelWarning(spec, viewModel.totalRamBytes)) {
                            Text(
                                "RAM perangkat ini kurang dari 4 GB. Model ini memakai sekitar 0,8 GB saat dipakai " +
                                    "dan bisa membuat aplikasi dimatikan sistem. Model base lebih aman.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                },
                trailingContent = {
                    if (isInstalled) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (spec.id == settings.activeModelId) {
                                Text("Aktif", style = MaterialTheme.typography.labelLarge)
                            } else {
                                TextButton(onClick = { viewModel.useModel(spec) }, enabled = !busy) { Text("Gunakan") }
                            }
                            TextButton(onClick = { deleteSpec = spec }, enabled = !busy) { Text("Hapus") }
                        }
                    } else {
                        Button(
                            onClick = {
                                pendingSpec = spec
                                pickSpec = pendingSpec
                            },
                            enabled = !busy
                        ) { Text("Impor") }
                    }
                }
            )
        }

        ListItem(
            headlineContent = { Text("Hanya saat mengisi daya") },
            supportingContent = {
                Text(
                    "Lirik AI hanya dibuat saat ponsel sedang dicas. Bila tidak, pekerjaan menunggu dan " +
                        "dilanjutkan otomatis."
                )
            },
            trailingContent = { Switch(checked = settings.chargingOnly, onCheckedChange = viewModel::setChargingOnly) }
        )
        ListItem(
            headlineContent = { Text("Jeda saat ponsel panas") },
            supportingContent = {
                Text(
                    "Pekerjaan berhenti sementara bila ponsel terlalu panas dan dilanjutkan setelah dingin. " +
                        "Mematikannya bisa membuat ponsel sangat panas."
                )
            },
            trailingContent = { Switch(checked = settings.pauseOnThermal, onCheckedChange = viewModel::setPauseOnThermal) }
        )

        LanguageSetting(settings.defaultLanguage, viewModel::setLanguage)

        if (busy) {
            Text(
                "Memasang model, mohon tunggu...",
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
            TextButton(
                onClick = viewModel::clearMessage,
                modifier = Modifier.padding(horizontal = Spacing.sm)
            ) { Text("Tutup pesan") }
        }
    }

    deleteSpec?.let { spec ->
        com.localify.app.core.window.ImmersiveAlertDialog(
            onDismissRequest = { deleteSpec = null },
            title = { Text("Hapus model?") },
            text = { Text("File model " + spec.displayName + " akan dihapus dari perangkat. Lirik yang sudah ada tidak ikut terhapus. Untuk memakainya lagi, model harus diimpor ulang.") },
            confirmButton = {
                TextButton(onClick = {
                    deleteSpec = null
                    viewModel.deleteModel(spec)
                }) { Text("Hapus") }
            },
            dismissButton = { TextButton(onClick = { deleteSpec = null }) { Text("Batal") } }
        )
    }
}

@Composable
private fun LanguageSetting(code: String, onSelect: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val label = LANGUAGES.firstOrNull { it.first == code }?.second ?: code
    ListItem(
        headlineContent = { Text("Bahasa lirik bawaan") },
        supportingContent = { Text("Bahasa yang dipakai saat membuat lirik. Otomatis = ditebak dari suara.") },
        trailingContent = {
            Box {
                TextButton(onClick = { expanded = true }) { Text(label) }
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) { com.localify.app.core.window.ImmersivePopupEffect()
                    LANGUAGES.forEach { (value, name) ->
                        DropdownMenuItem(
                            text = { Text(name) },
                            onClick = {
                                expanded = false
                                onSelect(value)
                            }
                        )
                    }
                }
            }
        }
    )
}
