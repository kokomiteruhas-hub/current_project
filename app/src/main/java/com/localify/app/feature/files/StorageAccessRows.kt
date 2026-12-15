package com.localify.app.feature.files

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import com.localify.app.core.design.ListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.localify.app.data.files.StorageAccess

/**
 * Baris Pengaturan untuk izin penyimpanan. Akses semua berkas membuat ganti nama dan pemindahan berkas berjalan langsung tanpa dialog persetujuan
 * sistem per berkas; izin baca musik/video membuat aplikasi bisa membaca MediaStore. Status diperbarui saat kembali dari layar sistem.
 */
@Composable
fun StorageAccessRows() {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var allFiles by remember { mutableStateOf(StorageAccess.hasAllFiles()) }
    var media by remember { mutableStateOf(StorageAccess.hasMediaRead(context)) }
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_RESUME) { allFiles = StorageAccess.hasAllFiles(); media = StorageAccess.hasMediaRead(context) }
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    val mediaLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { media = StorageAccess.hasMediaRead(context) }

    ListItem(
        modifier = Modifier.clickable {
            if (allFiles) Toast.makeText(context, "Izin sudah aktif. Cabut lewat layar sistem bila perlu.", Toast.LENGTH_SHORT).show()
            runCatching { context.startActivity(StorageAccess.allFilesIntent(context).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                .onFailure { Toast.makeText(context, "Layar izin tidak bisa dibuka.", Toast.LENGTH_LONG).show() }
        },
        headlineContent = { Text("Akses semua berkas") },
        supportingContent = { Text(if (allFiles) "Aktif: ganti nama dan kelola berkas langsung, tanpa dialog per berkas" else "Belum aktif: ketuk untuk memberi izin di layar sistem (ganti nama tetap bisa lewat dialog persetujuan)") }
    )
    ListItem(
        modifier = Modifier.clickable {
            if (media) Toast.makeText(context, "Izin sudah aktif.", Toast.LENGTH_SHORT).show() else mediaLauncher.launch(StorageAccess.mediaPermissions())
        },
        headlineContent = { Text("Izin baca musik dan video") },
        supportingContent = { Text(if (media) "Aktif" else "Belum aktif: ketuk untuk memberi izin") }
    )
}
