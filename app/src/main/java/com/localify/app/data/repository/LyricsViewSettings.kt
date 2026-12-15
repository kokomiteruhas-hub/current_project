package com.localify.app.data.repository

import com.localify.app.data.local.SettingKeys
import com.localify.app.data.local.dao.SettingsDao
import com.localify.app.data.local.entity.AppSetting
import com.localify.app.domain.lyrics.KaraokeRenderer
import com.localify.app.domain.lyrics.LyricsAlign
import com.localify.app.domain.lyrics.LyricsMode
import com.localify.app.domain.lyrics.LyricsTiming
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject

/** Pengaturan tampilan lirik di tabel app_settings (tanpa perubahan skema). */
class LyricsViewSettings @Inject constructor(private val dao: SettingsDao) {
    fun observeAlign(): Flow<LyricsAlign> =
        dao.observe(SettingKeys.LYRICS_ALIGN).map { LyricsAlign.fromStored(it) }

    suspend fun setAlign(align: LyricsAlign) {
        dao.put(AppSetting(SettingKeys.LYRICS_ALIGN, align.stored))
    }

    fun observeMode(): Flow<LyricsMode> =
        dao.observe(SettingKeys.LYRICS_MODE).map { LyricsMode.fromStored(it) }

    suspend fun setMode(mode: LyricsMode) {
        dao.put(AppSetting(SettingKeys.LYRICS_MODE, mode.stored))
    }

    fun observeKaraokeRenderer(): Flow<KaraokeRenderer> =
        dao.observe(SettingKeys.KARAOKE_RENDERER).map { KaraokeRenderer.fromStored(it) }

    suspend fun setKaraokeRenderer(renderer: KaraokeRenderer) {
        dao.put(AppSetting(SettingKeys.KARAOKE_RENDERER, renderer.stored))
    }

    fun observeRomanize(): Flow<Boolean> =
        dao.observe(SettingKeys.LYRICS_ROMANIZE).map { it == "1" }

    suspend fun setRomanize(enabled: Boolean) {
        dao.put(AppSetting(SettingKeys.LYRICS_ROMANIZE, if (enabled) "1" else "0"))
    }

    fun observeOffsetMs(songId: String): Flow<Long> =
        dao.observe(SettingKeys.lyricsOffset(songId)).map { LyricsTiming.parseOffset(it) }

    suspend fun setOffsetMs(songId: String, ms: Long) {
        dao.put(AppSetting(SettingKeys.lyricsOffset(songId), LyricsTiming.clampOffset(ms).toString()))
    }

    suspend fun adjustOffsetMs(songId: String, deltaMs: Long) {
        val current = LyricsTiming.parseOffset(dao.observe(SettingKeys.lyricsOffset(songId)).first())
        setOffsetMs(songId, current + deltaMs)
    }
}