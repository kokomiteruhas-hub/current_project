package com.localify.app.feature.common

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import com.localify.app.domain.model.Track

/** Berbagi berkas media lewat pemilih bagikan sistem (tanpa permission baru). Gagal (mis. izin SAF tidak mencakup berkas) ditampilkan sebagai pesan, bukan crash. */
object MediaShare {
    fun share(context: Context, uri: String, mime: String) {
        runCatching {
            val send = Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, Uri.parse(uri))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(send, "Bagikan").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure { Toast.makeText(context, "Berkas ini tidak bisa dibagikan", Toast.LENGTH_SHORT).show() }
    }
}

/** Ukuran berkas dalam KB/MB/GB (satu angka desimal); 0 = tidak diketahui. */
fun formatFileSize(bytes: Long): String = when {
    bytes <= 0L -> "—"
    bytes < 1024L * 1024L -> "${bytes / 1024} KB"
    bytes < 1024L * 1024L * 1024L -> "%.1f MB".format(java.util.Locale.US, bytes / 1048576.0)
    else -> "%.2f GB".format(java.util.Locale.US, bytes / 1073741824.0)
}

fun formatDurationMs(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val h = total / 3600; val m = (total % 3600) / 60; val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

/** Dialog rincian lagu (judul, artis, album, tahun, durasi, ukuran, format, lokasi); hanya membaca data yang sudah ada. */
@Composable
fun TrackPropertiesDialog(track: Track, onDismiss: () -> Unit) {
    val navigator = com.localify.app.navigation.LocalAppNavigator.current
    val rows = listOfNotNull(
        "Judul" to track.title,
        track.artist?.let { "Artis" to it },
        track.album?.let { "Album" to it },
        track.year?.let { "Tahun" to it.toString() },
        "Durasi" to formatDurationMs(track.durationMs),
        "Ukuran" to formatFileSize(track.sizeBytes),
        track.mimeType?.let { "Format" to it },
        track.relativePath?.takeIf { it.isNotBlank() }?.let { "Folder" to it }
    )
    com.localify.app.core.window.ImmersiveAlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Tutup") } },
        dismissButton = { TextButton(onClick = { onDismiss(); navigator.openTagEditor(track.id) }) { Text("Edit Tags") } },
        title = { Text("Detail lagu") },
        text = { Column { rows.forEach { (k, v) -> Text("$k: $v") } } }
    )
}
