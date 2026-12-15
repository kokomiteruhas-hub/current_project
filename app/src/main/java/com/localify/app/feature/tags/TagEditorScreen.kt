package com.localify.app.feature.tags

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localify.app.core.design.Spacing
import com.localify.app.core.window.imeAvoid
import com.localify.app.domain.tags.CoverEdit
import com.localify.app.domain.tags.TagField
import com.localify.app.feature.files.LocalFileActions
import com.localify.app.navigation.LocalAppNavigator

/** Tag Editor (Phase 10.7): halaman penuh dari menu lagu (⋮ → Edit Tags) atau Detail lagu. Simpan ke File menulis tag ke berkas asli lewat jalur aman; Simpan Lokal hanya mengubah database Localify. */
@Composable
fun TagEditorScreen(viewModel: TagEditorViewModel = hiltViewModel()) {
    val navigator = LocalAppNavigator.current
    val actions = LocalFileActions.current
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    com.localify.app.core.window.ImmersivePageEffect(com.localify.app.domain.ui.ImmersivePage.VIDEO_LIBRARY) // mengikuti saklar immersive Library
    val endPad = if (com.localify.app.core.window.rememberImmersiveHidden()) com.localify.app.core.window.ImmersiveBackSpace else 0.dp
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> if (uri != null) viewModel.pickCover(uri) }

    LaunchedEffect(ui.pendingGrant) {
        val sender = ui.pendingGrant ?: return@LaunchedEffect
        viewModel.consumeGrant()
        actions.launch(sender) { ok -> viewModel.onGrantResult(ok) }
    }

    Column(Modifier.fillMaxSize().imeAvoid().verticalScroll(rememberScrollState())) { // imeAvoid (bukan imePadding): bar bawah aplikasi sudah memakai ruang di bawah halaman ini
        Row(Modifier.padding(horizontal = Spacing.sm, vertical = Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { navigator.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali") }
            Text("Edit Tags", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            if (ui.dirty) Text("● Belum disimpan", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.tertiary)
        }
        val song = ui.song
        when {
            ui.loading -> Text("Memuat…", Modifier.padding(Spacing.md))
            song == null -> Text("Lagu tidak ditemukan.", Modifier.padding(Spacing.md))
            else -> Column(Modifier.padding(start = Spacing.md, end = Spacing.md, bottom = Spacing.md + endPad), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Text(
                    ui.fileBlocked?.let { "Simpan ke File tidak tersedia: $it" } ?: "${song.fileFormat} • tag dapat ditulis langsung ke file",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                CoverRow(ui, onPick = { picker.launch("image/*") }, onRemove = viewModel::removeCover, onReset = viewModel::resetCover)
                Field(TagField.TITLE, "Judul", ui, viewModel)
                Field(TagField.ARTIST, "Artis", ui, viewModel)
                Field(TagField.ALBUM, "Album", ui, viewModel)
                Field(TagField.ALBUM_ARTIST, "Album artist", ui, viewModel)
                Field(TagField.GENRE, "Genre", ui, viewModel)
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    Field(TagField.YEAR, "Tahun", ui, viewModel, Modifier.weight(1f), number = true)
                    Field(TagField.TRACK, "Nomor trek", ui, viewModel, Modifier.weight(1f), number = true)
                }
                ui.status?.let { st ->
                    Surface(shape = RoundedCornerShape(8.dp), color = if (st.ok) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer) {
                        Text(
                            (if (st.ok) "Berhasil: " else "Gagal: ") + st.message, Modifier.padding(Spacing.sm).fillMaxWidth(), style = MaterialTheme.typography.bodySmall,
                            color = if (st.ok) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), modifier = Modifier.fillMaxWidth()) {
                    Button(onClick = viewModel::askSaveFile, enabled = ui.canSaveFile, modifier = Modifier.weight(1f)) { Text(if (ui.busy) "Memproses…" else "Simpan ke File") }
                    OutlinedButton(onClick = viewModel::saveLocal, enabled = ui.canSaveLocal, modifier = Modifier.weight(1f)) { Text("Simpan Lokal") }
                }
                Text(
                    "Simpan ke File mengubah berkas musik asli (audio tidak disentuh; dicadangkan otomatis). Simpan Lokal hanya mengubah tampilan di Localify" +
                        (if (ui.cover.edit is CoverEdit.Replace) "; sampul disimpan sebagai sampul seluruh album." else if (ui.cover.edit is CoverEdit.Remove) "; hapus sampul hanya lewat Simpan ke File." else "."),
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    if (ui.confirmFile) {
        com.localify.app.core.window.ImmersiveAlertDialog(
            onDismissRequest = viewModel::cancelConfirm,
            title = { Text("Tulis tag ke file asli?") },
            text = { Text("Berkas musik akan diubah permanen. Audio tidak diubah; salinan cadangan dibuat otomatis dan berkas dipulihkan bila penulisan gagal.") },
            confirmButton = { TextButton(onClick = viewModel::saveFile) { Text("Simpan ke File") } },
            dismissButton = { TextButton(onClick = viewModel::cancelConfirm) { Text("Batal") } }
        )
    }
}

@Composable
private fun Field(f: TagField, label: String, ui: TagEditorUi, vm: TagEditorViewModel, modifier: Modifier = Modifier, number: Boolean = false) {
    val err = ui.errors[f]
    OutlinedTextField(
        value = ui.form.raw(f), onValueChange = { vm.onField(f, it) }, modifier = modifier.fillMaxWidth(), singleLine = true,
        label = { Text(label) }, isError = err != null, supportingText = err?.let { { Text(it) } },
        textStyle = MaterialTheme.typography.bodyMedium, enabled = !ui.busy,
        keyboardOptions = if (number) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default
    )
}

@Composable
private fun CoverRow(ui: TagEditorUi, onPick: () -> Unit, onRemove: () -> Unit, onReset: () -> Unit) {
    val shown: ByteArray? = when (ui.cover.edit) { is CoverEdit.Replace -> ui.cover.preview; CoverEdit.Remove -> null; CoverEdit.Keep -> ui.currentCover }
    val bitmap = remember(shown) { shown?.let { decodeSmall(it) } }
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(88.dp).clip(RoundedCornerShape(8.dp)).let { it }, contentAlignment = Alignment.Center) {
            Surface(Modifier.size(88.dp), color = MaterialTheme.colorScheme.surfaceVariant) {}
            if (bitmap != null) Image(bitmap, "Sampul", Modifier.size(88.dp), contentScale = ContentScale.Crop)
            else Icon(Icons.Default.MusicNote, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                OutlinedButton(onClick = onPick, enabled = !ui.busy) { Text("Ganti") }
                if (ui.coverChanged) TextButton(onClick = onReset, enabled = !ui.busy) { Text("Batal") }
                else TextButton(onClick = onRemove, enabled = !ui.busy && shown != null) { Text("Hapus") }
            }
            Text(
                when (ui.cover.edit) { is CoverEdit.Replace -> (ui.cover.info ?: "Sampul baru") + "\nBerlaku untuk seluruh album, bukan hanya lagu ini."; CoverEdit.Remove -> "Sampul akan dihapus"; CoverEdit.Keep -> if (shown != null) "Sampul saat ini" else "Tanpa sampul" },
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** Decode kecil untuk pratinjau (maks ~400 px) supaya sampul besar tidak memboroskan memori. */
private fun decodeSmall(bytes: ByteArray): androidx.compose.ui.graphics.ImageBitmap? {
    val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, b)
    if (b.outWidth <= 0) return null
    var sample = 1
    while (maxOf(b.outWidth, b.outHeight) / (sample * 2) >= 400) sample *= 2
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
}
