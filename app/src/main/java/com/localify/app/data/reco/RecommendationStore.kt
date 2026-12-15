package com.localify.app.data.reco

import com.localify.app.data.local.SettingKeys
import com.localify.app.data.local.dao.SettingsDao
import com.localify.app.data.local.entity.AppSetting
import com.localify.app.domain.reco.QuotaState
import com.localify.app.domain.reco.RecoKind
import com.localify.app.domain.reco.RecommendationCodec
import com.localify.app.domain.reco.RecommendationQuota
import com.localify.app.domain.reco.RecommendationNotificationSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import javax.inject.Inject
import javax.inject.Singleton

/** Keadaan tersimpan notifikasi rekomendasi: kuota harian, jenis terakhir, dan riwayat anti-ulang lagu dan video (terpisah). Semua di `app_settings`: tanpa tabel atau migrasi baru. */
data class RecommendationHistory(val quota: QuotaState, val usedSongs: List<String>, val usedVideos: List<String>)

@Singleton
class RecommendationStore @Inject constructor(private val dao: SettingsDao) {
    fun observeSettings(): Flow<RecommendationNotificationSettings> = combine(
        dao.observe(SettingKeys.RECO_NOTIF_ENABLED), dao.observe(SettingKeys.RECO_NOTIF_SONGS), dao.observe(SettingKeys.RECO_NOTIF_VIDEOS)
    ) { e, s, v -> RecommendationNotificationSettings.fromStored(e, s, v) }

    suspend fun settings(): RecommendationNotificationSettings = RecommendationNotificationSettings.fromStored(
        dao.get(SettingKeys.RECO_NOTIF_ENABLED), dao.get(SettingKeys.RECO_NOTIF_SONGS), dao.get(SettingKeys.RECO_NOTIF_VIDEOS)
    )

    suspend fun setEnabled(on: Boolean) = dao.put(AppSetting(SettingKeys.RECO_NOTIF_ENABLED, if (on) "1" else "0"))
    suspend fun setSongs(on: Boolean) = dao.put(AppSetting(SettingKeys.RECO_NOTIF_SONGS, if (on) "1" else "0"))
    suspend fun setVideos(on: Boolean) = dao.put(AppSetting(SettingKeys.RECO_NOTIF_VIDEOS, if (on) "1" else "0"))

    suspend fun loadHistory(): RecommendationHistory = RecommendationHistory(
        quota = RecommendationQuota.parse(dao.get(SettingKeys.RECO_NOTIF_QUOTA)),
        usedSongs = RecommendationCodec.decodeIds(dao.get(SettingKeys.RECO_NOTIF_USED_SONGS)),
        usedVideos = RecommendationCodec.decodeIds(dao.get(SettingKeys.RECO_NOTIF_USED_VIDEOS))
    )

    /** Menyimpan kuota (dicadangkan sebelum kirim; dikembalikan bila gagal) dengan SATU penulisan: tanggal, jumlah, waktu terakhir, dan jenis terakhir tidak pernah tersimpan setengah-setengah. */
    suspend fun saveQuota(q: QuotaState) = dao.put(AppSetting(SettingKeys.RECO_NOTIF_QUOTA, RecommendationQuota.encode(q)))

    suspend fun saveUsed(kind: RecoKind, ids: List<String>) {
        val key = if (kind == RecoKind.SONG) SettingKeys.RECO_NOTIF_USED_SONGS else SettingKeys.RECO_NOTIF_USED_VIDEOS
        dao.put(AppSetting(key, RecommendationCodec.encodeIds(ids)))
    }
}
