package com.localify.app.data.ai

import com.localify.app.data.local.dao.SettingsDao
import com.localify.app.data.local.entity.AppSetting
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReplaceFlagStoreTest {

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
    private val store = ReplaceFlagStore(dao)

    @Test fun default_isNotConfirmed() = runBlocking {
        assertFalse(store.isConfirmed("a"))
    }

    @Test fun setTrue_thenReadable() = runBlocking {
        store.set("a", true)
        assertTrue(store.isConfirmed("a"))
    }

    @Test fun setFalse_removesEarlierPermission() = runBlocking {
        store.set("a", true)
        store.set("a", false)
        assertFalse(store.isConfirmed("a"))
        assertTrue(dao.state.value.isEmpty())
    }

    @Test fun keysAreIndependentPerSong() = runBlocking {
        store.set("a", true)
        assertFalse(store.isConfirmed("b"))
    }

    @Test fun clear_removesPermission() = runBlocking {
        store.set("a", true)
        store.clear("a")
        assertFalse(store.isConfirmed("a"))
    }

    @Test fun key_format() {
        assertEquals("ai_replace_ok:abc", ReplaceFlagStore.key("abc"))
    }
}
