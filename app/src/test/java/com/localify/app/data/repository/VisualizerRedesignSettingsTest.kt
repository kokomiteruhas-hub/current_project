package com.localify.app.data.repository

import com.localify.app.data.local.dao.SettingsDao
import com.localify.app.data.local.entity.AppSetting
import com.localify.app.domain.playback.BarsDesign
import com.localify.app.domain.playback.ColorMode
import com.localify.app.domain.playback.PowerSource
import com.localify.app.domain.playback.VisualizerBackground
import com.localify.app.domain.playback.VisualizerPalette
import com.localify.app.domain.playback.VisualizerPlayer
import com.localify.app.domain.playback.VisualizerSettings
import com.localify.app.domain.playback.VisualizerStyle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Persistensi pengaturan redesain Kapsul Aurora: bawaan, pulih setelah "rotasi", terpisah per pemutar, nilai lama tak hilang. */
class VisualizerRedesignSettingsTest {
    private class FakeSettingsDao : SettingsDao {
        val flows = HashMap<String, MutableStateFlow<String?>>()
        private fun flow(key: String) = flows.getOrPut(key) { MutableStateFlow(null) }
        override fun observe(key: String): Flow<String?> = flow(key)
        override suspend fun get(key: String): String? = flow(key).value
        override suspend fun put(item: AppSetting) { flow(item.key).value = item.value }
        override suspend fun delete(key: String) { flow(key).value = null }
    }

    @Test fun freshInstall_defaults() = runBlocking {
        val r = LocalSettingsRepository(FakeSettingsDao())
        val m = r.observeVisualizer(VisualizerPlayer.MUSIC).first()
        val v = r.observeVisualizer(VisualizerPlayer.VIDEO).first()
        assertEquals(BarsDesign.AURORA, m.design); assertEquals(ColorMode.COVER, m.colorMode); assertTrue(m.reflection)
        assertEquals(BarsDesign.AURORA, v.design); assertEquals(ColorMode.PALETTE, v.colorMode); assertFalse(v.reflection)
        assertEquals(VisualizerPalette.CYAN_TEAL, v.palette); assertEquals(PowerSource.AUTO, m.powerSource)
    }

    @Test fun roundTrip_perPlayer_andSurvivesNewRepositoryOnSameStorage() = runBlocking {
        val dao = FakeSettingsDao()
        val r = LocalSettingsRepository(dao)
        val m = VisualizerSettings(style = VisualizerStyle.BARS, design = BarsDesign.CLASSIC, colorMode = ColorMode.MANUAL, palette = VisualizerPalette.VIOLET, manualHue = 275, reflection = false, powerSource = PowerSource.MANUAL, powerManualOn = true)
        val v = VisualizerSettings(style = VisualizerStyle.BARS, design = BarsDesign.AURORA, colorMode = ColorMode.PALETTE, palette = VisualizerPalette.SUNSET, manualHue = 40, powerSource = PowerSource.MANUAL, powerManualOn = true)
        r.setVisualizer(VisualizerPlayer.MUSIC, m); r.setVisualizer(VisualizerPlayer.VIDEO, v)
        val r2 = LocalSettingsRepository(dao) // seperti Activity dibuat ulang saat rotasi: penyimpanan sama, objek baru
        assertEquals(m, r2.observeVisualizer(VisualizerPlayer.MUSIC).first().copy(position = m.position, size = m.size))
        val v2 = r2.observeVisualizer(VisualizerPlayer.VIDEO).first()
        assertEquals(BarsDesign.AURORA, v2.design); assertEquals(VisualizerPalette.SUNSET, v2.palette); assertEquals(40, v2.manualHue)
        assertEquals(ColorMode.PALETTE, v2.colorMode)
    }

    @Test fun videoSave_doesNotOverwriteMusicReflection() = runBlocking {
        val r = LocalSettingsRepository(FakeSettingsDao())
        r.setVisualizer(VisualizerPlayer.MUSIC, VisualizerSettings(style = VisualizerStyle.BARS, reflection = false))
        r.setVisualizer(VisualizerPlayer.VIDEO, VisualizerSettings(style = VisualizerStyle.BARS, reflection = true))
        assertFalse(r.observeVisualizer(VisualizerPlayer.MUSIC).first().reflection)
        assertFalse(r.observeVisualizer(VisualizerPlayer.VIDEO).first().reflection)
    }

    @Test fun storedCoverMode_inVideo_readsAsPalette() = runBlocking {
        val dao = FakeSettingsDao()
        dao.put(AppSetting("vis_video_color_mode", "cover"))
        assertEquals(ColorMode.PALETTE, LocalSettingsRepository(dao).observeVisualizer(VisualizerPlayer.VIDEO).first().colorMode)
    }

    @Test fun oldValues_arePreservedWhenSwitchingDesign_noMigration() = runBlocking {
        val r = LocalSettingsRepository(FakeSettingsDao())
        val old = VisualizerSettings(style = VisualizerStyle.BARS, background = VisualizerBackground.DIM, design = BarsDesign.CLASSIC)
        r.setVisualizer(VisualizerPlayer.MUSIC, old)
        val toAurora = r.observeVisualizer(VisualizerPlayer.MUSIC).first().let { it.copy(design = BarsDesign.AURORA) }
        r.setVisualizer(VisualizerPlayer.MUSIC, toAurora)
        val back = r.observeVisualizer(VisualizerPlayer.MUSIC).first()
        assertEquals(VisualizerBackground.DIM, back.background); assertEquals(old.variant, back.variant)
        r.setVisualizer(VisualizerPlayer.MUSIC, back.copy(design = BarsDesign.CLASSIC))
        assertEquals(BarsDesign.CLASSIC, r.observeVisualizer(VisualizerPlayer.MUSIC).first().design)
    }

    @Test fun manualPowerChoice_isKeptWhenSwitchingToAutoAndBack() = runBlocking {
        val r = LocalSettingsRepository(FakeSettingsDao())
        val base = VisualizerSettings(style = VisualizerStyle.BARS, powerSource = PowerSource.MANUAL, powerManualOn = true)
        r.setVisualizer(VisualizerPlayer.MUSIC, base)
        r.setVisualizer(VisualizerPlayer.MUSIC, r.observeVisualizer(VisualizerPlayer.MUSIC).first().copy(powerSource = PowerSource.AUTO))
        val auto = r.observeVisualizer(VisualizerPlayer.MUSIC).first()
        assertEquals(PowerSource.AUTO, auto.powerSource); assertTrue("pilihan manual tidak hilang", auto.powerManualOn)
        r.setVisualizer(VisualizerPlayer.MUSIC, auto.copy(powerSource = PowerSource.MANUAL))
        val back = r.observeVisualizer(VisualizerPlayer.MUSIC).first()
        assertEquals(PowerSource.MANUAL, back.powerSource); assertTrue(back.powerManualOn)
        // dipakai bersama Musik dan Video
        assertTrue(r.observeVisualizer(VisualizerPlayer.VIDEO).first().powerManualOn)
    }

    @Test fun freshInstall_powerIsAutoWithManualOff() = runBlocking {
        val s = LocalSettingsRepository(FakeSettingsDao()).observeVisualizer(VisualizerPlayer.MUSIC).first()
        assertEquals(PowerSource.AUTO, s.powerSource); assertFalse(s.powerManualOn)
    }

    @Test fun changingBackground_doesNotChangeColorSettings_andViceVersa() = runBlocking {
        val r = LocalSettingsRepository(FakeSettingsDao())
        val start = VisualizerSettings(style = VisualizerStyle.BARS, design = BarsDesign.AURORA, colorMode = ColorMode.MANUAL, palette = VisualizerPalette.VIOLET, manualHue = 123, background = VisualizerBackground.DIM)
        r.setVisualizer(VisualizerPlayer.MUSIC, start)
        r.setVisualizer(VisualizerPlayer.MUSIC, r.observeVisualizer(VisualizerPlayer.MUSIC).first().copy(background = VisualizerBackground.GRADIENT))
        val a = r.observeVisualizer(VisualizerPlayer.MUSIC).first()
        assertEquals(VisualizerBackground.GRADIENT, a.background); assertEquals(ColorMode.MANUAL, a.colorMode); assertEquals(123, a.manualHue); assertEquals(VisualizerPalette.VIOLET, a.palette)
        r.setVisualizer(VisualizerPlayer.MUSIC, a.copy(colorMode = ColorMode.PALETTE, manualHue = 10))
        assertEquals(VisualizerBackground.GRADIENT, r.observeVisualizer(VisualizerPlayer.MUSIC).first().background)
    }

    @Test fun legacyBackgroundValues_storedBeforeRedesign_stillRead() = runBlocking {
        val dao = FakeSettingsDao()
        dao.put(AppSetting("vis_music_bg", "dim")); dao.put(AppSetting("vis_video_bg", "none"))
        val r = LocalSettingsRepository(dao)
        assertEquals(VisualizerBackground.DIM, r.observeVisualizer(VisualizerPlayer.MUSIC).first().background)
        assertEquals(VisualizerBackground.NONE, r.observeVisualizer(VisualizerPlayer.VIDEO).first().background)
    }

    @Test fun sizeSlider_valueIsSavedAndReadBack_perPlayer_andLegacyValuesStillRead() = runBlocking {
        val dao = FakeSettingsDao()
        val r = LocalSettingsRepository(dao)
        for (p in listOf(0, 35, 50, 75, 90, 100)) {
            r.setVisualizer(VisualizerPlayer.MUSIC, VisualizerSettings(style = VisualizerStyle.BARS, size = com.localify.app.domain.playback.VisualizerSize(p)))
            assertEquals(p, LocalSettingsRepository(dao).observeVisualizer(VisualizerPlayer.MUSIC).first().size.pct) // seperti membuka ulang aplikasi
        }
        r.setVisualizer(VisualizerPlayer.VIDEO, VisualizerSettings(style = VisualizerStyle.BARS, size = com.localify.app.domain.playback.VisualizerSize(20)))
        assertEquals(100, r.observeVisualizer(VisualizerPlayer.MUSIC).first().size.pct) // Musik dan Video terpisah
        dao.put(AppSetting("vis_music_size", "large")); dao.put(AppSetting("vis_video_size", "small"))
        assertEquals(75, r.observeVisualizer(VisualizerPlayer.MUSIC).first().size.pct); assertEquals(0, r.observeVisualizer(VisualizerPlayer.VIDEO).first().size.pct)
    }
}
