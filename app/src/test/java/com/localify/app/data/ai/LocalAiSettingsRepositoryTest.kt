package com.localify.app.data.ai

import com.localify.app.data.local.dao.SettingsDao
import com.localify.app.data.local.entity.AppSetting
import com.localify.app.domain.ai.AiSettings
import com.localify.app.domain.ai.ModelCatalog
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalAiSettingsRepositoryTest {

    private class FakeSettingsDao : SettingsDao {
        val state = MutableStateFlow<Map<String, String>>(emptyMap())
        override fun observe(key: String): Flow<String?> = state.map { it[key] }
        override suspend fun get(key: String): String? = state.value[key]
        override suspend fun put(item: AppSetting) {
            state.value = state.value + (item.key to item.value)
        }
        override suspend fun delete(key: String) {
            state.value = state.value - key
        }
    }

    private val dao = FakeSettingsDao()
    private val repo = LocalAiSettingsRepository(dao)

    @Test fun defaults_aiIsOff_baseModel_autoLanguage() = runBlocking {
        val s = repo.observe().first()
        assertFalse(s.enabled)
        assertEquals(ModelCatalog.BASE.id, s.activeModelId)
        assertEquals("auto", s.defaultLanguage)
    }

    @Test fun setEnabled_isSavedAndCanBeTurnedOffAgain() = runBlocking {
        repo.setEnabled(true)
        assertTrue(repo.observe().first().enabled)
        repo.setEnabled(false)
        assertFalse(repo.observe().first().enabled)
    }

    @Test fun setActiveModel_acceptsKnownAndIgnoresUnknown() = runBlocking {
        repo.setActiveModel(ModelCatalog.BASE.id)
        repo.setActiveModel("model-tidak-ada")
        assertEquals(ModelCatalog.BASE.id, repo.observe().first().activeModelId)
        assertEquals(ModelCatalog.BASE.id, dao.get("ai_active_model"))
    }

    @Test fun unknownModelAlreadyStored_fallsBackToBase() = runBlocking {
        dao.put(AppSetting("ai_active_model", "model-lama-dihapus"))
        assertEquals(ModelCatalog.BASE.id, repo.observe().first().activeModelId)
    }

    @Test fun setDefaultLanguage_trimsAndBlankBecomesAuto() = runBlocking {
        repo.setDefaultLanguage("  id ")
        assertEquals("id", repo.observe().first().defaultLanguage)
        repo.setDefaultLanguage("   ")
        assertEquals(AiSettings.DEFAULT_LANGUAGE, repo.observe().first().defaultLanguage)
    }

    @Test fun protectionDefaults_chargingOffThermalPauseOn() = runBlocking {
        val s = repo.observe().first()
        assertFalse(s.chargingOnly)
        assertTrue(s.pauseOnThermal)
    }

    @Test fun setChargingOnly_isSavedAndCanBeTurnedOff() = runBlocking {
        repo.setChargingOnly(true)
        assertTrue(repo.observe().first().chargingOnly)
        repo.setChargingOnly(false)
        assertFalse(repo.observe().first().chargingOnly)
    }

    @Test fun setPauseOnThermal_offIsRemembered_andOtherValuesMeanOn() = runBlocking {
        repo.setPauseOnThermal(false)
        assertFalse(repo.observe().first().pauseOnThermal)
        repo.setPauseOnThermal(true)
        assertTrue(repo.observe().first().pauseOnThermal)
        dao.put(AppSetting("ai_pause_on_thermal", "nilai-aneh"))
        assertTrue(repo.observe().first().pauseOnThermal)
    }
}
