package com.localify.app

import android.app.Application
import com.localify.app.data.scanner.MediaChangeWatcher
import com.localify.app.data.reco.RecommendationScheduler
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class LocalifyApplication : Application() {
    @Inject lateinit var mediaChangeWatcher: MediaChangeWatcher
    @Inject lateinit var recommendationScheduler: RecommendationScheduler
    @Inject lateinit var subtitleScheduler: com.localify.app.data.subtitle.SubtitleScheduler
    @Inject lateinit var themeRepository: com.localify.app.data.theme.ThemeRepository
    @Inject lateinit var shortcutSync: com.localify.app.data.shortcut.ShortcutSync

    override fun onCreate() {
        super.onCreate()
        // Pembaruan otomatis audio perangkat; tidak melakukan apa pun bila saklar "Temukan media otomatis" mati.
        // Tema: konfigurasi (DataStore) dimuat asinkron sejak proses dimulai; MainActivity menahan frame pertama sampai siap.
        themeRepository.start(CoroutineScope(SupervisorJob() + Dispatchers.IO))
        mediaChangeWatcher.start()
        // Pinned shortcut Home Screen: nama mengikuti folder/playlist, tujuan yang dihapus dinonaktifkan.
        com.localify.app.data.shortcut.ShortcutWidgetPrefs.init(this)
        shortcutSync.start(CoroutineScope(SupervisorJob() + Dispatchers.IO))
        // Notifikasi rekomendasi: jadwal unik disinkronkan dengan pengaturan (membatalkan bila mati atau Android 12 ke bawah); tidak menggeser jadwal yang sudah ada.
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch { runCatching { recommendationScheduler.sync() } }
        // Rekonsiliasi ringan pekerjaan AI Subtitle (pekerja hantu, antrean hilang) di latar; tidak melakukan apa pun bila tidak ada pekerjaan.
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch { runCatching { subtitleScheduler.reconcile() } }
    }
}
