package com.localify.app.domain.ai

import kotlinx.coroutines.flow.Flow

/** Pengaturan lirik AI. AI mati secara bawaan (opt-in). */
data class AiSettings(
    val enabled: Boolean = false,
    val activeModelId: String = ModelCatalog.BASE.id,
    val defaultLanguage: String = DEFAULT_LANGUAGE,
    /** Hanya buat lirik saat ponsel mengisi daya (bawaan mati). */
    val chargingOnly: Boolean = false,
    /** Jeda pekerjaan saat ponsel panas (bawaan hidup). */
    val pauseOnThermal: Boolean = true
) {
    companion object {
        const val DEFAULT_LANGUAGE = "auto"
    }
}

interface AiSettingsRepository {
    fun observe(): Flow<AiSettings>
    suspend fun setEnabled(enabled: Boolean)

    /** Id yang tidak ada di katalog diabaikan. */
    suspend fun setActiveModel(modelId: String)

    /** Kosong menjadi "auto". */
    suspend fun setDefaultLanguage(language: String)

    suspend fun setChargingOnly(enabled: Boolean)

    suspend fun setPauseOnThermal(enabled: Boolean)
}
