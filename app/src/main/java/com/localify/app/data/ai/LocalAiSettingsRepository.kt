package com.localify.app.data.ai

import com.localify.app.data.local.SettingKeys
import com.localify.app.data.local.dao.SettingsDao
import com.localify.app.data.local.entity.AppSetting
import com.localify.app.domain.ai.AiSettings
import com.localify.app.domain.ai.AiSettingsRepository
import com.localify.app.domain.ai.ModelCatalog
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import javax.inject.Inject

class LocalAiSettingsRepository @Inject constructor(
    private val dao: SettingsDao
) : AiSettingsRepository {

    override fun observe(): Flow<AiSettings> = combine(
        dao.observe(SettingKeys.AI_ENABLED),
        dao.observe(SettingKeys.AI_ACTIVE_MODEL),
        dao.observe(SettingKeys.AI_DEFAULT_LANGUAGE),
        dao.observe(SettingKeys.AI_CHARGING_ONLY),
        dao.observe(SettingKeys.AI_PAUSE_ON_THERMAL)
    ) { enabled, model, language, chargingOnly, pauseOnThermal ->
        AiSettings(
            enabled = enabled == "1",
            activeModelId = model?.takeIf { id -> ModelCatalog.all.any { it.id == id } }
                ?: ModelCatalog.BASE.id,
            defaultLanguage = language?.takeIf { it.isNotBlank() } ?: AiSettings.DEFAULT_LANGUAGE,
            chargingOnly = chargingOnly == "1",
            // Hanya nilai "0" yang mematikan jeda saat panas; kosong atau selain itu = hidup (bawaan aman).
            pauseOnThermal = pauseOnThermal != "0"
        )
    }

    override suspend fun setEnabled(enabled: Boolean) {
        dao.put(AppSetting(SettingKeys.AI_ENABLED, if (enabled) "1" else "0"))
    }

    override suspend fun setActiveModel(modelId: String) {
        if (ModelCatalog.all.none { it.id == modelId }) return
        dao.put(AppSetting(SettingKeys.AI_ACTIVE_MODEL, modelId))
    }

    override suspend fun setDefaultLanguage(language: String) {
        val value = language.trim().ifEmpty { AiSettings.DEFAULT_LANGUAGE }
        dao.put(AppSetting(SettingKeys.AI_DEFAULT_LANGUAGE, value))
    }

    override suspend fun setChargingOnly(enabled: Boolean) {
        dao.put(AppSetting(SettingKeys.AI_CHARGING_ONLY, if (enabled) "1" else "0"))
    }

    override suspend fun setPauseOnThermal(enabled: Boolean) {
        dao.put(AppSetting(SettingKeys.AI_PAUSE_ON_THERMAL, if (enabled) "1" else "0"))
    }
}
