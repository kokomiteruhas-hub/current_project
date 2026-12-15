package com.localify.app.playback.enhance

import com.localify.app.data.local.SettingKeys
import com.localify.app.data.local.dao.SettingsDao
import com.localify.app.data.local.entity.AppSetting
import com.localify.app.domain.video.EnhanceConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Satu-satunya pemilik konfigurasi Video Enhancement (global). Dibaca dari `app_settings` (kunci [SettingKeys.VIDEO_ENHANCE_CONFIG]) saat dibuat; perubahan dari UI
 * langsung terlihat di [config] (service meneruskannya ke pipeline GL tanpa memulai ulang video) dan disimpan dengan jeda singkat supaya geser slider tidak menulis
 * database di setiap langkah.
 */
@Singleton
class VideoEnhanceController @Inject constructor(private val settings: SettingsDao) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _config = MutableStateFlow(EnhanceConfig())
    val config: StateFlow<EnhanceConfig> = _config.asStateFlow()
    private val loaded = scope.launch {
        val stored = runCatching { settings.get(SettingKeys.VIDEO_ENHANCE_CONFIG) }.getOrNull()
        // Nilai dari database hanya dipakai bila UI belum mengubah apa pun selama pemuatan.
        _config.compareAndSet(EnhanceConfig(), EnhanceConfig.parse(stored))
    }
    private var saveJob: Job? = null

    fun update(transform: (EnhanceConfig) -> EnhanceConfig) {
        _config.update(transform)
        saveJob?.cancel()
        saveJob = scope.launch {
            loaded.join()
            delay(SAVE_DELAY_MS)
            settings.put(AppSetting(SettingKeys.VIDEO_ENHANCE_CONFIG, _config.value.encode()))
        }
    }

    private companion object { const val SAVE_DELAY_MS = 400L }
}
