package com.localify.app.feature.video

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localify.app.domain.video.toPlainText

/** Informasi video lengkap ala MX Player: berkas, wadah, tiap trek, metadata, dan dukungan dekoder. Teks bisa disalin. */
@Composable
fun VideoInfoDialog(videoId: String, videoTitle: String, onDismiss: () -> Unit, viewModel: VideoLibraryViewModel = hiltViewModel(), allowTrash: Boolean = true) {
    val fileActions = com.localify.app.feature.files.LocalFileActions.current
    val info by viewModel.info.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(videoId) { viewModel.loadInfo(videoId) }
    val sections = info?.takeIf { it.first == videoId }?.second
    com.localify.app.core.window.ImmersiveAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(videoTitle, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) },
        text = {
            if (sections == null) {
                Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.Center) { CircularProgressIndicator() }
            } else {
                SelectionContainer {
                    Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        sections.forEach { s ->
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(s.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                                s.rows.forEach { r ->
                                    Row {
                                        Text(r.label, Modifier.width(120.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(r.value, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Tutup") } },
        dismissButton = {
            Row {
                if (allowTrash) TextButton(onClick = { onDismiss(); fileActions.rename(com.localify.app.domain.files.MediaFileKind.VIDEO, videoId) }) { Text("Ganti nama") }
                if (allowTrash) TextButton(onClick = { onDismiss(); fileActions.trash(com.localify.app.domain.files.MediaFileKind.VIDEO, listOf(videoId)) }) { Text("Hapus ke Sampah") }
                if (sections != null) TextButton(onClick = {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("Informasi video", sections.toPlainText()))
                Toast.makeText(context, "Informasi disalin", Toast.LENGTH_SHORT).show()
                }) { Text("Salin") }
            }
        }
    )
}
