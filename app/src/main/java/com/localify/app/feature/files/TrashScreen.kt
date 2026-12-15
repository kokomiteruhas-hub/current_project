package com.localify.app.feature.files

import android.text.format.Formatter
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import com.localify.app.core.design.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import com.localify.app.core.design.Spacing
import com.localify.app.data.files.TrashedFile
import com.localify.app.domain.files.MediaFileKind
import com.localify.app.navigation.LocalAppNavigator
import kotlinx.coroutines.launch

/** Layar Sampah: berkas lagu dan video yang dibuang lewat aplikasi (Sampah sistem); pulihkan atau hapus permanen. */
@Composable
fun TrashScreen(viewModel: FileActionsViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val navigator = LocalAppNavigator.current
    val actions = LocalFileActions.current
    val scope = rememberCoroutineScope()
    var reload by remember { mutableIntStateOf(0) }
    var items by remember { mutableStateOf<List<TrashedFile>?>(null) }
    var confirmDelete by remember { mutableStateOf<TrashedFile?>(null) }
    com.localify.app.core.window.ImmersivePageEffect(com.localify.app.domain.ui.ImmersivePage.SETTINGS) // sub-halaman Pengaturan ikut saklar immersive Pengaturan
    val endPad = if (com.localify.app.core.window.rememberImmersiveHidden()) com.localify.app.core.window.ImmersiveBackSpace else androidx.compose.ui.unit.Dp.Hairline // ruang untuk tombol Kembali immersive

    LaunchedEffect(reload) {
        val system = viewModel.trash.listTrashed(MediaFileKind.AUDIO) + viewModel.trash.listTrashed(MediaFileKind.VIDEO)
        val seen = system.mapTo(HashSet()) { it.kind to it.mediaStoreId }
        // Catatan aplikasi melengkapi daftar sistem (sistem tidak memperlihatkan berkas folder SAF tanpa izin baca media).
        val own = viewModel.records().filter { (it.kind to it.mediaStoreId) !in seen }
            .map { TrashedFile(it.kind, it.mediaStoreId, it.name, it.sizeBytes, it.expiresAtSec, viewModel.trash.uriOf(it.kind, it.mediaStoreId)) }
        items = (system + own).sortedBy { it.name.lowercase() }
    }

    fun apply(file: TrashedFile, delete: Boolean) {
        scope.launch {
            // Catatan Sampah bisa basi (berkas sudah hilang dari sistem, mis. dibuang permanen di luar aplikasi): permintaan sistem untuk id yang tidak ada ditolak. Cukup buang catatannya.
            if (!viewModel.trash.exists(file.kind, file.mediaStoreId, includeTrashed = true)) {
                viewModel.onTrashChanged(file, deleted = true); reload++
                Toast.makeText(context, "Berkas sudah tidak ada di sistem; catatan dibuang.", Toast.LENGTH_LONG).show()
                return@launch
            }
            val sender = if (delete) viewModel.trash.deleteRequest(file.kind, listOf(file.mediaStoreId))
            else viewModel.trash.trashRequest(file.kind, listOf(file.mediaStoreId), false)
            if (sender == null) {
                Toast.makeText(context, "Tidak bisa memproses berkas ini.", Toast.LENGTH_LONG).show()
                return@launch
            }
            actions.launch(sender) { ok ->
                if (ok) {
                    scope.launch { viewModel.onTrashChanged(file, delete); reload++ }
                    Toast.makeText(context, if (delete) "Dihapus permanen." else "Dipulihkan.", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    androidx.compose.foundation.layout.Column {
        Row(Modifier.padding(Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { navigator.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali") }
            Text("Sampah", style = MaterialTheme.typography.titleLarge)
        }
        val list = items
        when {
            list == null -> Text("Memuat…", Modifier.padding(Spacing.md))
            list.isEmpty() -> Text(
                if (viewModel.trash.supported) "Sampah kosong. Berkas yang dibuang dari aplikasi muncul di sini." else "Sampah butuh Android 11 atau lebih baru.",
                Modifier.padding(Spacing.md), color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            else -> LazyColumn(contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = endPad)) {
                items(list, key = { "${it.kind}:${it.mediaStoreId}" }) { f ->
                    ListItem(
                        headlineContent = { Text(f.name, maxLines = 2) },
                        supportingContent = {
                            val kind = if (f.kind == MediaFileKind.AUDIO) "Lagu" else "Video"
                            val left = daysLeft(f.expiresAtSec)
                            Text(listOfNotNull(kind, Formatter.formatShortFileSize(context, f.sizeBytes), left).joinToString(" • "))
                        },
                        trailingContent = {
                            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                                TextButton(onClick = { apply(f, delete = false) }) { Text("Pulihkan") }
                                TextButton(onClick = { confirmDelete = f }) { Text("Hapus") }
                            }
                        }
                    )
                }
            }
        }
    }

    confirmDelete?.let { f ->
        com.localify.app.core.window.ImmersiveAlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Hapus permanen?") },
            text = { Text("\"${f.name}\" dihapus dari penyimpanan dan tidak bisa dipulihkan.") },
            confirmButton = { TextButton(onClick = { confirmDelete = null; apply(f, delete = true) }) { Text("Hapus permanen") } },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Batal") } }
        )
    }
}

private fun daysLeft(expiresAtSec: Long): String? {
    if (expiresAtSec <= 0L) return null
    val days = ((expiresAtSec * 1000L - System.currentTimeMillis()) / 86_400_000L).toInt()
    return if (days < 0) "segera dihapus sistem" else "sisa $days hari"
}
