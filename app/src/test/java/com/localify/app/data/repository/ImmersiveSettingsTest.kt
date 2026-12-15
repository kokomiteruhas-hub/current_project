package com.localify.app.data.repository

import com.localify.app.data.local.entity.AppSetting
import com.localify.app.data.local.dao.SettingsDao
import com.localify.app.domain.ui.ImmersiveSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class ImmersiveSettingsTest {
    private class FakeSettingsDao : SettingsDao {
        val flows = HashMap<String, MutableStateFlow<String?>>()
        private fun flow(key: String) = flows.getOrPut(key) { MutableStateFlow(null) }
        override fun observe(key: String): Flow<String?> = flow(key)
        override suspend fun get(key: String): String? = flow(key).value
        override suspend fun put(item: AppSetting) { flow(item.key).value = item.value }
        override suspend fun delete(key: String) { flow(key).value = null }
    }

    @Test fun freshInstall_musicOnOthersOff() = runBlocking {
        assertEquals(ImmersiveSettings(), LocalSettingsRepository(FakeSettingsDao()).observeImmersive().first())
    }

    @Test fun roundTrip_andSurvivesNewRepositoryOnSameStorage() = runBlocking {
        val dao = FakeSettingsDao()
        LocalSettingsRepository(dao).setImmersive(ImmersiveSettings(music = true, lyrics = false, library = true))
        assertEquals(ImmersiveSettings(music = true, lyrics = false, library = true), LocalSettingsRepository(dao).observeImmersive().first())
    }

    @Test fun independentOfOtherKeys_andOldValuesIgnored() = runBlocking {
        val dao = FakeSettingsDao()
        dao.put(AppSetting("immersive_music", "garbage"))
        assertEquals(true, LocalSettingsRepository(dao).observeImmersive().first().music) // nilai rusak = bawaan (Music hidup)
        dao.put(AppSetting("immersive_music", "0"))
        assertEquals(false, LocalSettingsRepository(dao).observeImmersive().first().music)
    }
}
