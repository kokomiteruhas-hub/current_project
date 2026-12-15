package com.localify.app.data.repository

import com.localify.app.data.local.dao.SettingsDao
import com.localify.app.data.local.entity.AppSetting
import com.localify.app.domain.playback.BarsVariant
import com.localify.app.domain.playback.BassResolution
import com.localify.app.domain.playback.VisualizerBackground
import com.localify.app.domain.playback.VisualizerIntensity
import com.localify.app.domain.playback.VisualizerPlayer
import com.localify.app.domain.playback.VisualizerPosition
import com.localify.app.domain.playback.VisualizerSettings
import com.localify.app.domain.playback.VisualizerSize
import com.localify.app.domain.playback.VisualizerStyle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Tes regresi penyimpanan pengaturan visualizer: setiap nilai yang disimpan lewat [LocalSettingsRepository.setVisualizer] harus terbaca
 * kembali sama. Menangkap bug saat baris penulisan `visualizer_thump` (Kepekaan dentuman) hilang ketika kunci baru ditambahkan.
 */
class VisualizerSettingsPersistenceTest {
    /** DAO pengaturan di memori (menggantikan tabel app_settings). */
    private class FakeSettingsDao : SettingsDao {
        private val flows = HashMap<String, MutableStateFlow<String?>>()
        private fun flow(key: String) = flows.getOrPut(key) { MutableStateFlow(null) }
        override fun observe(key: String): Flow<String?> = flow(key)
        override suspend fun get(key: String): String? = flow(key).value
        override suspend fun put(item: AppSetting) { flow(item.key).value = item.value }
        override suspend fun delete(key: String) { flow(key).value = null }
    }

    private fun repo() = LocalSettingsRepository(FakeSettingsDao())

    @Test fun thump_isSavedAndReadBack_forEveryLevel() = runBlocking {
        val r = repo()
        for (level in VisualizerIntensity.entries) {
            r.setVisualizer(VisualizerPlayer.MUSIC, VisualizerSettings(style = VisualizerStyle.BARS, thump = level))
            assertEquals("thump $level", level, r.observeVisualizer(VisualizerPlayer.MUSIC).first().thump)
        }
    }

    @Test fun thump_isSharedBetweenMusicAndVideo() = runBlocking {
        val r = repo()
        r.setVisualizer(VisualizerPlayer.MUSIC, VisualizerSettings(style = VisualizerStyle.BARS, thump = VisualizerIntensity.HIGH))
        assertEquals(VisualizerIntensity.HIGH, r.observeVisualizer(VisualizerPlayer.VIDEO).first().thump)
    }

    @Test fun savingThump_doesNotChangeOtherSettings_andViceVersa() = runBlocking {
        val r = repo()
        val full = VisualizerSettings(
            style = VisualizerStyle.CIRCULAR, intensity = VisualizerIntensity.HIGH, delayMs = 300, thump = VisualizerIntensity.LOW,
            variant = BarsVariant.ORGANIC, position = VisualizerPosition.AROUND, size = VisualizerSize.LARGE,
            background = VisualizerBackground.DIM, opacityPct = 60, bassRes = BassResolution.COMBINED
        )
        r.setVisualizer(VisualizerPlayer.MUSIC, full)
        assertEquals(full, r.observeVisualizer(VisualizerPlayer.MUSIC).first())
        // Mengubah hanya kepekaan dentuman: semua nilai lain tetap.
        r.setVisualizer(VisualizerPlayer.MUSIC, full.copy(thump = VisualizerIntensity.HIGH))
        assertEquals(full.copy(thump = VisualizerIntensity.HIGH), r.observeVisualizer(VisualizerPlayer.MUSIC).first())
        // Mengubah hanya Resolusi bass: kepekaan dentuman tidak ikut hilang atau berubah.
        r.setVisualizer(VisualizerPlayer.MUSIC, full.copy(thump = VisualizerIntensity.HIGH, bassRes = BassResolution.FFT_4096))
        val after = r.observeVisualizer(VisualizerPlayer.MUSIC).first()
        assertEquals(VisualizerIntensity.HIGH, after.thump)
        assertEquals(BassResolution.FFT_4096, after.bassRes)
    }

    @Test fun everyBassResolutionMode_isSavedAndReadBack_andDefaultsTo1024() = runBlocking {
        val r = repo()
        assertEquals(BassResolution.FFT_1024, r.observeVisualizer(VisualizerPlayer.MUSIC).first().bassRes)
        for (m in BassResolution.entries) {
            r.setVisualizer(VisualizerPlayer.MUSIC, VisualizerSettings(style = VisualizerStyle.BARS, bassRes = m))
            assertEquals(m, r.observeVisualizer(VisualizerPlayer.MUSIC).first().bassRes)
            assertEquals("dipakai bersama oleh Video", m, r.observeVisualizer(VisualizerPlayer.VIDEO).first().bassRes)
        }
        r.setVisualizer(VisualizerPlayer.MUSIC, VisualizerSettings(style = VisualizerStyle.BARS, bassRes = BassResolution.DEFAULT))
        assertEquals(BassResolution.FFT_1024, r.observeVisualizer(VisualizerPlayer.MUSIC).first().bassRes)
    }

    @Test fun musicAndVideoSettings_doNotOverwriteEachOther() = runBlocking {
        val r = repo()
        r.setVisualizer(VisualizerPlayer.MUSIC, VisualizerSettings(style = VisualizerStyle.BARS, variant = BarsVariant.GLOW, opacityPct = 80))
        r.setVisualizer(VisualizerPlayer.VIDEO, VisualizerSettings(style = VisualizerStyle.AMBIENT, opacityPct = 40))
        val m = r.observeVisualizer(VisualizerPlayer.MUSIC).first()
        val v = r.observeVisualizer(VisualizerPlayer.VIDEO).first()
        assertEquals(VisualizerStyle.BARS, m.style); assertEquals(BarsVariant.GLOW, m.variant); assertEquals(80, m.opacityPct)
        assertEquals(VisualizerStyle.AMBIENT, v.style); assertEquals(40, v.opacityPct)
    }
}
