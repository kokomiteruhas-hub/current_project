package com.localify.app.feature.video

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localify.app.domain.repository.VideoBookmark

/** Daftar bookmark video: ketuk untuk melompat, pensil untuk mengganti nama, tempat sampah untuk menghapus. */
@Composable
fun BookmarkDialog(onDismiss: () -> Unit, viewModel: BookmarkViewModel = hiltViewModel()) {
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val chapters by viewModel.chapters.collectAsStateWithLifecycle()
    val positionMs = viewModel.state.collectAsStateWithLifecycle().value.positionMs
    var renaming by remember { mutableStateOf<VideoBookmark?>(null) }
    com.localify.app.core.window.ImmersiveAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (chapters.isEmpty()) "Bookmark" else "Bab dan bookmark") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                OutlinedButton(onClick = viewModel::addHere, Modifier.fillMaxWidth()) { Text("Tambah di posisi ini") }
                if (chapters.isNotEmpty()) {
                    Text("Bab", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleSmall)
                    val current = chapters.indexOfLast { it.startMs <= positionMs }
                    chapters.forEachIndexed { i, c ->
                        Row(Modifier.fillMaxWidth().clickable { viewModel.jumpTo(c.startMs); onDismiss() }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(formatTime(c.startMs), Modifier.padding(end = 12.dp), style = MaterialTheme.typography.bodyLarge, color = if (i == current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                            Text(c.title.ifBlank { "Bab ${i + 1}" }, Modifier.weight(1f), maxLines = 2, style = MaterialTheme.typography.bodyMedium, color = if (i == current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                        }
                    }
                    Text("Bookmark", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleSmall)
                }
                message?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                if (bookmarks.isEmpty()) {
                    Text("Belum ada bookmark untuk video ini.", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                bookmarks.forEach { b ->
                    Row(
                        Modifier.fillMaxWidth().clickable { viewModel.jumpTo(b); onDismiss() },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                            Text(formatTime(b.positionMs), style = MaterialTheme.typography.bodyLarge)
                            if (b.name.isNotBlank()) Text(b.name, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                        }
                        IconButton(onClick = { renaming = b }) { Icon(Icons.Default.Edit, contentDescription = "Ganti nama") }
                        IconButton(onClick = { viewModel.delete(b.id) }) { Icon(Icons.Default.Delete, contentDescription = "Hapus bookmark") }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Selesai") } }
    )
    renaming?.let { b ->
        var text by remember(b.id) { mutableStateOf(b.name) }
        com.localify.app.core.window.ImmersiveAlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text("Nama bookmark ${formatTime(b.positionMs)}") },
            text = { OutlinedTextField(text, { text = it.take(60) }, singleLine = true, label = { Text("Nama (boleh kosong)") }) },
            confirmButton = { TextButton(onClick = { viewModel.rename(b.id, text); renaming = null }) { Text("Simpan") } },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text("Batal") } }
        )
    }
}

private fun formatTime(ms: Long): String {
    val s = ms / 1000
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}
