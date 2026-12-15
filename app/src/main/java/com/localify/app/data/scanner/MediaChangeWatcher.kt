package com.localify.app.data.scanner

import android.content.Context
import android.database.ContentObserver
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import com.localify.app.data.local.SettingKeys
import com.localify.app.data.local.dao.FolderRuleDao
import com.localify.app.data.local.dao.SettingsDao
import com.localify.app.data.local.entity.AppSetting
import com.localify.app.data.local.entity.toRule
import com.localify.app.domain.model.ScanState
import com.localify.app.domain.repository.LibraryScanner
import com.localify.app.domain.scanner.FolderRuleMatcher
import com.localify.app.domain.scanner.MediaStoreScanPolicy
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Pembaruan otomatis audio perangkat (SCANNER_DESIGN 4.3) tanpa dependensi baru:
 * - saat aplikasi dibuka dan saklar "Temukan media otomatis" menyala: pindai bila versi/generasi MediaStore atau aturan
 *   folder berubah (Android 11+); di bawahnya selalu pindai (pindai incremental);
 * - selama proses hidup: `ContentObserver` pada MediaStore, ditunda (debounce) beberapa detik, hanya mengantre satu pindai
 *   dan tidak pernah memindai paralel (koordinator menolak bila sedang memindai).
 * Tanda tangan disimpan saat pindai diminta; bila pindai itu gagal, pindai manual tetap tersedia.
 */
@Singleton
class MediaChangeWatcher @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsDao: SettingsDao,
    private val ruleDao: FolderRuleDao,
    private val scanner: LibraryScanner
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val handler = Handler(Looper.getMainLooper())
    private var observer: ContentObserver? = null
    private var debounce: Job? = null
    private var started = false

    @Synchronized
    fun start() {
        if (started) return
        started = true
        scope.launch {
            combine(
                settingsDao.observe(SettingKeys.MEDIASTORE_ENABLED),
                settingsDao.observe(SettingKeys.MEDIASTORE_VIDEO_ENABLED)
            ) { a, v ->
                (a == "1" && MediaStoreAccess.hasPermission(context)) to (v == "1" && MediaStoreAccess.hasAnyVideoPermission(context))
            }.distinctUntilChanged().collect { (audioOn, videoOn) ->
                unregister()
                if (audioOn || videoOn) {
                    register(audioOn, videoOn)
                    scanIfChanged(videoOn)
                    // Entri MediaStore basi tidak mengubah generasi MediaStore: validasi keberadaan fisik (anggaran kecil) tiap aplikasi dibuka.
                    scanner.validateVideoAvailability()
                }
            }
        }
    }

    private fun register(audio: Boolean, video: Boolean) = synchronized(this) {
        if (observer != null) return@synchronized
        val o = object : ContentObserver(handler) {
            override fun onChange(selfChange: Boolean) = schedule()
        }
        if (audio) context.contentResolver.registerContentObserver(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, true, o)
        if (video) context.contentResolver.registerContentObserver(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true, o)
        observer = o
    }

    private fun unregister() = synchronized(this) {
        observer?.let { context.contentResolver.unregisterContentObserver(it) }
        observer = null
        debounce?.cancel()
    }

    private fun schedule() {
        debounce?.cancel()
        debounce = scope.launch {
            // Tunggu perubahan beruntun mereda; bila sedang memindai, coba lagi nanti (tidak pernah paralel).
            repeat(MAX_RETRIES) {
                delay(DEBOUNCE_MS)
                if (scanner.state.value !is ScanState.Scanning) {
                    scanner.scanDeviceMedia()
                    return@launch
                }
            }
        }
    }

    private suspend fun scanIfChanged(video: Boolean) {
        val current = currentSignature(video)
        val stored = settingsDao.get(KEY_SIGNATURE)
        if (!MediaStoreScanPolicy.shouldScan(stored, current)) return
        if (current != null) settingsDao.put(AppSetting(KEY_SIGNATURE, current))
        scanner.scanDeviceMedia()
    }

    private suspend fun currentSignature(video: Boolean): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        return try {
            val generations = MediaStore.getExternalVolumeNames(context).associateWith { MediaStore.getGeneration(context, it) }
            val fingerprint = FolderRuleMatcher.fingerprint(ruleDao.getAll().map { it.toRule() }) + if (video) "+v" else ""
            MediaStoreScanPolicy.signature(MediaStore.getVersion(context), generations, fingerprint)
        } catch (e: Exception) {
            null
        }
    }

    private companion object {
        const val KEY_SIGNATURE = "mediastore_signature"
        const val DEBOUNCE_MS = 6_000L
        const val MAX_RETRIES = 20
    }
}
