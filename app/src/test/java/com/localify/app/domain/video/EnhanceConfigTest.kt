package com.localify.app.domain.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EnhanceConfigTest {
    @Test fun default_allOff_andInactive() {
        val c = EnhanceConfig()
        assertFalse(c.master); assertFalse(c.sharpen.on); assertFalse(c.denoise.on); assertFalse(c.contrast.on); assertFalse(c.color.on); assertFalse(c.bgOn)
        assertEquals(EnhancePreset.ORIGINAL, c.preset)
        assertFalse(c.isActive); assertEquals(0, c.params().mask)
    }

    @Test fun masterOn_withNoEffects_isNotActive_noGlNeeded() {
        assertFalse(EnhanceConfig(master = true).isActive)
        // Brightness/gamma netral juga tidak mengubah apa pun.
        assertFalse(EnhanceConfig(master = true, bgOn = true).isActive)
    }

    @Test fun masterOff_keepsConfiguration() {
        val c = EnhanceConfig().applyPreset(EnhancePreset.VIVID)
        assertTrue(c.isActive)
        val off = c.withMaster(false)
        assertFalse(off.isActive)
        assertEquals(c.contrast, off.contrast); assertEquals(c.color, off.color)
        assertTrue(off.withMaster(true).isActive)
    }

    @Test fun manualChange_setsCustom() {
        val c = EnhanceConfig().applyPreset(EnhancePreset.NATURAL)
        assertEquals(EnhancePreset.NATURAL, c.preset)
        assertEquals(EnhancePreset.CUSTOM, c.withSharpen(EnhanceEffect(true, 0.6f)).preset)
        assertEquals(EnhancePreset.CUSTOM, c.withDenoise(EnhanceEffect(true, 0.1f)).preset)
        assertEquals(EnhancePreset.CUSTOM, c.withContrast(EnhanceEffect(false, 0.1f)).preset)
        assertEquals(EnhancePreset.CUSTOM, c.withColor(EnhanceEffect(true, 0.9f)).preset)
        assertEquals(EnhancePreset.CUSTOM, c.withBg(on = true, brightness = 0.2f).preset)
    }

    @Test fun original_resetsEffects_keepsMaster() {
        val c = EnhanceConfig().applyPreset(EnhancePreset.SHARP)
        val o = c.applyPreset(EnhancePreset.ORIGINAL)
        assertTrue(o.master)
        assertEquals(EnhancePreset.ORIGINAL, o.preset)
        assertFalse(o.sharpen.on); assertFalse(o.denoise.on); assertEquals(0, o.params().mask)
        assertFalse(o.isActive)
    }

    @Test fun presets_areModerate_andOnlyTouchTheirEffects() {
        for (p in listOf(EnhancePreset.NATURAL, EnhancePreset.VIVID, EnhancePreset.SHARP, EnhancePreset.LOW_LIGHT)) {
            val c = EnhanceConfig().applyPreset(p)
            assertTrue("${p.id} aktif", c.isActive)
            listOf(c.sharpen, c.denoise, c.contrast, c.color).forEach { assertTrue("${p.id} intensitas sedang", !it.on || it.amount <= 0.6f) }
        }
        val sharp = EnhanceConfig().applyPreset(EnhancePreset.SHARP)
        assertTrue(sharp.sharpen.on && sharp.denoise.on); assertFalse(sharp.color.on); assertFalse(sharp.contrast.on)
        val low = EnhanceConfig().applyPreset(EnhancePreset.LOW_LIGHT)
        assertTrue(low.bgOn && low.gamma > 1f && low.brightness > 0f && low.denoise.on)
    }

    @Test fun roundTrip_encodeParse() {
        val c = EnhanceConfig(master = true, preset = EnhancePreset.CUSTOM, sharpen = EnhanceEffect(true, 0.35f), denoise = EnhanceEffect(false, 0.8f),
            contrast = EnhanceEffect(true, 0.5f), color = EnhanceEffect(true, 0.1f), bgOn = true, brightness = -0.4f, gamma = 1.3f)
        assertEquals(c, EnhanceConfig.parse(c.encode()))
    }

    @Test fun parse_invalidOrUnknown_fallsBackToDefault() {
        assertEquals(EnhanceConfig(), EnhanceConfig.parse(null))
        assertEquals(EnhanceConfig(), EnhanceConfig.parse(""))
        assertEquals(EnhanceConfig(), EnhanceConfig.parse("garbage"))
        assertEquals(EnhanceConfig(), EnhanceConfig.parse("v9;m=1"))
    }

    @Test fun parse_clampsOutOfRangeValues() {
        val c = EnhanceConfig.parse("v1;m=1;p=zzz;sh=1,9.5;dn=1,-3;ct=x,y;co=1,nan;bg=1,5,9")
        assertEquals(EnhancePreset.ORIGINAL, c.preset)
        assertEquals(1f, c.sharpen.amount, 0f); assertEquals(0f, c.denoise.amount, 0f)
        assertEquals(1f, c.brightness, 0f); assertEquals(EnhanceConfig.GAMMA_MAX, c.gamma, 0f)
    }

    @Test fun params_zeroForOffEffects_andScaleBrightness() {
        val c = EnhanceConfig(master = true, sharpen = EnhanceEffect(false, 0.9f), contrast = EnhanceEffect(true, 0.5f), bgOn = true, brightness = 1f, gamma = 1.2f)
        val p = c.params()
        assertEquals(0f, p.sharpen, 0f); assertEquals(0.5f, p.contrast, 0f)
        assertEquals(EnhanceConfig.BRIGHT_SCALE, p.brightness, 1e-6f); assertEquals(1.2f, p.gamma, 0f)
        assertEquals(EnhanceParams.CONTRAST or EnhanceParams.BRIGHT_GAMMA, p.mask)
    }

    @Test fun zeroAmount_isNotAnActiveEffect() {
        assertEquals(0, EnhanceConfig(master = true, sharpen = EnhanceEffect(true, 0f)).params().mask)
    }
}
