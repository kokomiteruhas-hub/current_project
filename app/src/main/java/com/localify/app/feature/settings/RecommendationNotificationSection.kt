package com.localify.app.feature.settings

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import com.localify.app.core.design.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.localify.app.data.reco.RecommendationNotifier
import com.localify.app.data.reco.RecommendationScheduler
import com.localify.app.data.reco.RecommendationStore
import com.localify.app.domain.reco.RecommendationNotificationSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Setiap perubahan langsung disimpan dan jadwal WorkManager disinkronkan (tanpa restart): master mati = jadwal dibatalkan, hidup = dijadwalkan (60 menit). Riwayat anti-ulang tidak disentuh. */
@HiltViewModel
class RecommendationNotificationViewModel @Inject constructor(
    private val store: RecommendationStore, private val scheduler: RecommendationScheduler
) : ViewModel() {
    val settings: StateFlow<RecommendationNotificationSettings> =
        store.observeSettings().stateIn(viewModelScope, SharingStarted.Eagerly, RecommendationNotificationSettings())

    fun setEnabled(on: Boolean) { viewModelScope.launch { store.setEnabled(on); scheduler.sync() } }
    fun setSongs(on: Boolean) { viewModelScope.launch { store.setSongs(on); scheduler.sync() } }
    fun setVideos(on: Boolean) { viewModelScope.launch { store.setVideos(on); scheduler.sync() } }
}

private const val PREFS = "localify_ui"
private const val ASKED_KEY = "reco_notification_permission_asked"

/** Kelompok "Rekomendasi notifikasi" di Pengaturan: master, lagu, video. Hanya aktif di Android 13+; izin diminta SATU kali dari fitur ini, selanjutnya hanya jalan pintas ke pengaturan sistem. */
@Composable
fun RecommendationNotificationSection(vm: RecommendationNotificationViewModel = hiltViewModel()) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    if (!s.supported(Build.VERSION.SDK_INT)) {
        ListItem(
            headlineContent = { Text("Rekomendasi notifikasi") },
            supportingContent = { Text("Hanya tersedia di Android 13 ke atas. Fitur Localify lainnya tidak terpengaruh.") }
        )
        return
    }
    // Status notifikasi disegarkan saat kembali dari pengaturan sistem atau dialog izin.
    var tick by remember { mutableIntStateOf(0) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) tick++ }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    val canNotify = remember(tick, s.enabled) { RecommendationNotifier.canNotify(ctx) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { tick++ }
    Column {
        ListItem(
            headlineContent = { Text("Aktifkan rekomendasi notifikasi") },
            supportingContent = { Text("Satu notifikasi senyap berisi lagu atau video lokal acak. Muncul di waktu acak (tidak tiap jam), maksimal 10 per hari, tidak pada pukul 00.00-05.00, dan tidak dikirim saat Localify terbuka di layar.") },
            trailingContent = {
                Switch(s.enabled, { on ->
                    vm.setEnabled(on)
                    // Izin diminta satu kali saja dari fitur ini (flag tersendiri); setelah itu pengguna diarahkan ke pengaturan sistem lewat tombol.
                    if (on && !canNotify && Build.VERSION.SDK_INT >= 33) {
                        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                        if (!prefs.getBoolean(ASKED_KEY, false)) { prefs.edit().putBoolean(ASKED_KEY, true).apply(); launcher.launch(Manifest.permission.POST_NOTIFICATIONS) }
                    }
                })
            }
        )
        if (!s.enabled) return@Column
        ListItem(
            headlineContent = { Text("Rekomendasi musik") },
            supportingContent = { Text("Lagu acak dari koleksi lokal, dengan artwork bila ada.") },
            trailingContent = { Switch(s.songs, { vm.setSongs(it) }) }
        )
        ListItem(
            headlineContent = { Text("Rekomendasi video") },
            supportingContent = { Text("Video acak dari koleksi lokal, dengan thumbnail dan durasi.") },
            trailingContent = { Switch(s.videos, { vm.setVideos(it) }) }
        )
        if (!s.songs && !s.videos) Text("Pilih sedikitnya satu jenis media; selama keduanya mati, tidak ada rekomendasi yang dikirim.", Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodySmall)
        if (!canNotify) {
            Text("Notifikasi diblokir atau izin belum diberikan, jadi rekomendasi tidak akan dikirim.", Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            TextButton(
                onClick = { ctx.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) },
                Modifier.padding(horizontal = 8.dp)
            ) { Text("Buka pengaturan notifikasi") }
        }
    }
}
