package com.localify.app.feature.video

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localify.app.core.util.formatDuration
import com.localify.app.data.subtitle.SubStatus
import com.localify.app.domain.subtitle.SubtitleReasons
import com.localify.app.domain.video.VideoMediaIds

private val LANGUAGES = listOf("auto" to "Otomatis", "id" to "Indonesia", "en" to "English", "ja" to "日本語", "ko" to "한국어")

/** Lembar "Buat subtitle AI" (mode kotak video): mulai, progres, jeda/lanjut/batal, lalu pratinjau + sunting sebelum disimpan. */
@Composable
fun AiSubtitleSheet(onDismiss: () -> Unit, viewModel: AiSubtitleViewModel = hiltViewModel()) {
    val job by viewModel.job.collectAsStateWithLifecycle()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val preview by viewModel.preview.collectAsStateWithLifecycle()
    val defLang by viewModel.defaultLanguage.collectAsStateWithLifecycle()
    var language by remember(defLang) { mutableStateOf(defLang) }
    LaunchedEffect(Unit) { viewModel.onOpen() }
    LaunchedEffect(job?.status) { if (job?.status == SubStatus.READY) viewModel.onOpen() }
    val currentVideoId = state.current?.takeIf { it.id.let(VideoMediaIds::isVideo) }?.let { VideoMediaIds.videoIdOf(it.id) }
    val m = job?.takeIf { !it.status.terminal || it.status == SubStatus.FAILED }
    val other = m != null && m.videoId != currentVideoId
    com.localify.app.core.window.ImmersiveAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Subtitle AI", style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when {
                    m == null -> {
                        Text("Membuat subtitle dari suara video (offline, di perangkat). Hasilnya bisa ditinjau dan disunting sebelum disimpan. Video lama butuh waktu dan baterai; disarankan sambil mengisi daya.", style = MaterialTheme.typography.bodySmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            LANGUAGES.take(3).forEach { (k, l) -> FilterChip(language == k, { language = k }, { Text(l, maxLines = 1) }) }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            LANGUAGES.drop(3).forEach { (k, l) -> FilterChip(language == k, { language = k }, { Text(l, maxLines = 1) }) }
                        }
                        Text("Selama proses berjalan dan tidak mengisi daya, pemutaran video ditahan agar proses tidak lambat.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    other -> Text("Pekerjaan subtitle AI untuk \"" + m!!.title + "\" masih ada (" + statusText(m.status, m.reason) + ").", style = MaterialTheme.typography.bodyMedium)
                    m.status == SubStatus.READY -> {
                        Text("Siap: " + preview.size + " baris. Ketuk teks untuk menyunting; baris yang disunting kehilangan waktu per kata.", style = MaterialTheme.typography.bodySmall)
                        LazyColumn(Modifier.heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            itemsIndexed(preview) { i, c ->
                                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                    Text(formatDuration(c.startMs), style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(end = 6.dp))
                                    OutlinedTextField(c.text, { viewModel.editCue(i, it) }, Modifier.weight(1f), textStyle = MaterialTheme.typography.bodySmall)
                                    TextButton({ viewModel.deleteCue(i) }) { Text("Hapus") }
                                }
                            }
                        }
                    }
                    else -> {
                        Text(m.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                        LinearProgressIndicator(progress = { m.percent / 100f }, Modifier.fillMaxWidth())
                        Text(statusText(m.status, m.reason) + " - " + m.percent + "% (" + m.nextChunk + "/" + m.totalChunks + " bagian)", style = MaterialTheme.typography.labelMedium)
                        if (m.status == SubStatus.RUNNING && m.userInitiated) Text("Pemutaran video ditahan selama proses (kecuali sedang mengisi daya).", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                message?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            when {
                m == null -> TextButton({ viewModel.start(language) }) { Text("Mulai") }
                m.status == SubStatus.READY && !other -> TextButton({ viewModel.save(); onDismiss() }) { Text("Simpan") }
                m.status == SubStatus.PAUSED || m.status == SubStatus.BLOCKED || m.status == SubStatus.FAILED -> TextButton({ viewModel.resume() }) { Text("Lanjutkan") }
                else -> TextButton(onDismiss) { Text("Tutup") }
            }
        },
        dismissButton = {
            if (m != null) TextButton({ if (m.status == SubStatus.READY || m.status == SubStatus.FAILED) viewModel.discard() else viewModel.cancel() }) {
                Text(if (m.status == SubStatus.READY) "Buang" else if (m.status == SubStatus.FAILED) "Hapus" else "Batal")
            } else TextButton(onDismiss) { Text("Tutup") }
        }
    )
}

private fun statusText(s: SubStatus, reason: String): String = when (s) {
    SubStatus.QUEUED -> "Menunggu"
    SubStatus.RUNNING -> "Berjalan"
    SubStatus.PAUSED -> "Ditunda" + SubtitleReasons.text(reason).let { if (it.isEmpty()) "" else ": $it" }
    SubStatus.BLOCKED -> "Dihentikan: " + SubtitleReasons.text(reason)
    SubStatus.FAILED -> "Gagal: " + SubtitleReasons.text(reason)
    SubStatus.READY -> "Siap"
    SubStatus.SAVED -> "Tersimpan"
    SubStatus.CANCELLED -> "Dibatalkan"
}
