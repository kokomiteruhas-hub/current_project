package com.localify.app.data.scanner

import com.localify.app.data.local.dao.SettingsDao
import com.localify.app.data.local.dao.SubtitleDao
import com.localify.app.data.local.dao.VideoBookmarkDao
import com.localify.app.data.local.dao.VideoSongLinkDao
import com.localify.app.data.local.entity.AppSetting
import javax.inject.Inject

/**
 * Memindahkan data pengguna yang berkunci lokasi (subtitle, pilihan subtitle, bookmark, tautan video-lagu, pilihan subtitle kedua) dari kunci kanonik lama
 * ke yang baru ketika lokasi/nama video berubah (rename, pindah). Satu implementasi dipakai rename aplikasi dan rekonsiliasi pemindaian; panggil di dalam transaksi.
 */
class VideoKeyMigrator @Inject constructor(
    private val subtitleDao: SubtitleDao,
    private val bookmarkDao: VideoBookmarkDao,
    private val linkDao: VideoSongLinkDao,
    private val settingsDao: SettingsDao
) {
    suspend fun rekey(oldKey: String, newKey: String) {
        if (oldKey == newKey) return
        subtitleDao.rekeySubtitles(oldKey, newKey); subtitleDao.rekeyPrefs(oldKey, newKey)
        bookmarkDao.rekey(oldKey, newKey); linkDao.rekeyVideo(oldKey, newKey)
        val old2 = com.localify.app.domain.video.SecondarySubtitle.settingKey(oldKey)
        settingsDao.get(old2)?.let { v -> settingsDao.put(AppSetting(com.localify.app.domain.video.SecondarySubtitle.settingKey(newKey), v)); settingsDao.delete(old2) }
    }
}
