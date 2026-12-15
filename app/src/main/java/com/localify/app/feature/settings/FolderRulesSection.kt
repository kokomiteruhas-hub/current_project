package com.localify.app.feature.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import com.localify.app.core.design.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localify.app.core.design.Spacing
import com.localify.app.domain.scanner.FolderRulePresets
import com.localify.app.domain.scanner.RuleScope

private fun scopeLabel(scope: Int): String = when (scope) {
    RuleScope.AUDIO -> "Audio"
    RuleScope.VIDEO -> "Video"
    RuleScope.IMAGE -> "Foto"
    else -> "Audio dan video"
}

/** Aturan folder (blacklist): media di folder ini tidak masuk daftar, tanpa menghapus data apa pun. Hanya token tema. */
@Composable
fun FolderRulesSection(
    viewModel: FolderRulesViewModel = hiltViewModel(),
    /** Saklar global pemindaian SAF "Sertakan Folder Tersembunyi dan .nomedia"; ditampilkan paling atas bagian aturan/izin folder. null = tidak ditampilkan. */
    includeHidden: Boolean = false,
    onIncludeHiddenChange: ((Boolean) -> Unit)? = null,
    /** Membuka penjelajah "Tambah folder tersembunyi"; tombolnya tepat di bawah saklar. null = tidak ditampilkan. */
    onAddHiddenFolder: (() -> Unit)? = null,
    toggleEnabled: Boolean = true
) {
    val rules by viewModel.rules.collectAsStateWithLifecycle()
    val impact by viewModel.presetImpact.collectAsStateWithLifecycle()
    var showAdd by remember { mutableStateOf(false) }
    var showPermissions by remember { mutableStateOf(false) }

    Column {
        if (onIncludeHiddenChange != null) ListItem(
            headlineContent = { Text("Sertakan Folder Tersembunyi dan .nomedia") },
            supportingContent = { Text("Izinkan Localify memindai media dari folder tersembunyi dan folder yang memiliki file .nomedia. Berlaku untuk semua folder pilihanmu (termasuk kartu SD); folder dipindai ulang saat diubah.") },
            trailingContent = { Switch(checked = includeHidden, enabled = toggleEnabled, onCheckedChange = onIncludeHiddenChange) }
        )
        if (onAddHiddenFolder != null) androidx.compose.material3.OutlinedButton(onClick = onAddHiddenFolder, enabled = toggleEnabled, modifier = Modifier.padding(horizontal = Spacing.md)) { Text("Tambah folder tersembunyi") }
        Text(
            "Media di folder yang dikecualikan tidak muncul di perpustakaan. Lagu di playlist dan favorit tidak dihapus: " +
                "tampil sebagai \"tidak tersedia\" dan kembali normal bila aturan dicabut. Daftar kosong secara bawaan.",
            Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        ListItem(
            headlineContent = { Text("Izin folder Audio dan Video") },
            supportingContent = { Text("Pilih folder yang diindeks dan direkomendasikan dengan File Manager Localify: dari akar penyimpanan internal dan eksternal; subfolder bisa diatur sendiri, tidak terkunci oleh induknya.") },
            trailingContent = { OutlinedButton(onClick = { showPermissions = true }) { Text("Kelola") } }
        )
        rules.filter { it.presetKey == null && it.rule.scope != RuleScope.IMAGE }.forEach { item ->
            ListItem(
                headlineContent = { Text((if (item.rule.allow) "Izinkan /" else "/") + item.rule.path) },
                supportingContent = { Text(scopeLabel(item.rule.scope)) },
                trailingContent = { TextButton(onClick = { viewModel.remove(item.id) }) { Text("Hapus") } }
            )
        }
        FolderRulePresets.ALL.forEach { preset ->
            val enabled = rules.any { it.presetKey == preset.key }
            ListItem(
                headlineContent = { Text(preset.title) },
                supportingContent = {
                    val n = impact[preset.key] ?: 0
                    Text(
                        preset.description + " (" + scopeLabel(preset.scope) + ")" +
                            if (!enabled && n > 0) " Akan menyembunyikan $n lagu." else ""
                    )
                },
                trailingContent = { Switch(checked = enabled, onCheckedChange = { viewModel.setPreset(preset.key, it) }) }
            )
        }
        OutlinedButton(onClick = { showAdd = true }, modifier = Modifier.padding(horizontal = Spacing.md)) {
            Text("Tambah aturan folder")
        }
    }
    if (showAdd) AddRuleDialog(viewModel) { showAdd = false }
    if (showPermissions) FolderPermissionDialog(photo = false, onDismiss = { showPermissions = false })
}

@Composable
private fun AddRuleDialog(viewModel: FolderRulesViewModel, onDismiss: () -> Unit) {
    var path by remember { mutableStateOf("") }
    var scope by remember { mutableIntStateOf(RuleScope.ALL) }
    var menu by remember { mutableStateOf(false) }
    val preview by viewModel.preview.collectAsStateWithLifecycle()
    val dirs by viewModel.knownDirs.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.loadDirs(); viewModel.clearMessage() }
    LaunchedEffect(path, scope) { viewModel.updatePreview(path, scope) }

    com.localify.app.core.window.ImmersiveAlertDialog(
        onDismissRequest = { viewModel.clearMessage(); onDismiss() },
        title = { Text("Tambah aturan folder") },
        text = {
            Column {
                OutlinedTextField(
                    value = path,
                    onValueChange = { path = it },
                    label = { Text("Folder (mis. Download atau Music/Rekaman)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (dirs.isNotEmpty()) {
                    TextButton(onClick = { menu = true }) { Text("Pilih dari folder yang dikenal") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) { com.localify.app.core.window.ImmersivePopupEffect()
                        dirs.take(60).forEach { d ->
                            DropdownMenuItem(
                                text = { Text("/${d.path} (${d.trackCount})") },
                                onClick = { path = d.path; menu = false }
                            )
                        }
                    }
                }
                listOf(RuleScope.ALL, RuleScope.AUDIO, RuleScope.VIDEO).forEach { s ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = scope == s, onClick = { scope = s })
                        Text(scopeLabel(s))
                    }
                }
                Text(
                    when {
                        message != null -> message!!
                        preview == null -> "Isi folder yang valid. Subfolder ikut tercakup."
                        else -> "Akan menyembunyikan $preview lagu dari daftar (tidak dihapus)."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (message != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = { Button(onClick = { viewModel.add(path, scope) { onDismiss() } }, enabled = preview != null) { Text("Simpan") } },
        dismissButton = { TextButton(onClick = { viewModel.clearMessage(); onDismiss() }) { Text("Batal") } }
    )
}
