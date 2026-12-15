package com.localify.app.data.repository

import com.localify.app.data.local.dao.SettingsDao
import com.localify.app.data.local.entity.AppSetting
import com.localify.app.domain.video.ReplayHeat
import javax.inject.Inject
import javax.inject.Singleton

/** Menyimpan hitungan "sering diulang" per video di app_settings (kunci video_heat:<id>); tanpa migrasi Room. */
@Singleton
class VideoHeatStore @Inject constructor(private val dao: SettingsDao) {
    suspend fun load(videoId: String): IntArray = ReplayHeat.decode(dao.get(key(videoId)))

    suspend fun save(videoId: String, heat: IntArray) {
        dao.put(AppSetting(key(videoId), ReplayHeat.encode(heat)))
    }

    private fun key(id: String) = "video_heat:$id"
}
