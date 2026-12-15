package com.localify.app.data.ai

import com.localify.app.data.local.dao.SettingsDao
import com.localify.app.data.local.entity.AppSetting
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Izin sekali pakai untuk mengganti lirik buatan manusia (FILE / MANUAL_IMPORT / USER_EDITED) dengan hasil AI.
 * Disimpan di app_settings (tanpa migrasi). Bawaan aman: tanpa kunci berarti tidak boleh mengganti.
 */
@Singleton
class ReplaceFlagStore @Inject constructor(private val dao: SettingsDao) {

    /** Menulis kunci bila [confirmed], menghapusnya bila tidak, sehingga izin lama tidak pernah tersisa. */
    suspend fun set(songId: String, confirmed: Boolean) {
        if (confirmed) dao.put(AppSetting(key(songId), "1")) else dao.delete(key(songId))
    }

    suspend fun isConfirmed(songId: String): Boolean = dao.get(key(songId)) == "1"

    suspend fun clear(songId: String) = dao.delete(key(songId))

    companion object {
        fun key(songId: String): String = "ai_replace_ok:$songId"
    }
}
