package com.localify.app.domain.theme

import com.localify.app.domain.theme.ThemeStudioLogic.Field
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeStudioLogicTest {
    private val def = BuiltInPresets.DEFAULT

    @Test fun untouchedDraft_isNotDirty_andEditsMakeItDirty() {
        assertFalse(ThemeStudioLogic.isDirty(ThemeStudioLogic.start(ThemeConfig()), def))
        assertTrue(ThemeStudioLogic.isDirty(ThemeStudioLogic.setMode(def, ThemeMode.LIGHT), def))
        assertTrue(ThemeStudioLogic.isDirty(ThemeStudioLogic.setAccent(def, 0xFF336699.toInt()), def))
        assertTrue(ThemeStudioLogic.isDirty(ThemeStudioLogic.setColor(def, Field.SURFACE, 0xFF303030.toInt()), def))
    }

    @Test fun editThenRevert_isNotDirty() {
        val edited = ThemeStudioLogic.setColor(def, Field.BACKGROUND, 0xFF000000.toInt())
        assertFalse(ThemeStudioLogic.isDirty(ThemeStudioLogic.setColor(edited, Field.BACKGROUND, null), def))
    }

    @Test fun dynamic_ignoresAccentInComparison() {
        val a = BuiltInPresets.DYNAMIC; val b = a.copy(accent = 0xFF000000.toInt())
        assertTrue(ThemeStudioLogic.sameLook(a, b))
    }

    @Test fun apply_matchingBuiltIn_activatesBuiltIn_noCopy() {
        assertEquals("localify_light", ThemeStudioLogic.toApply(ThemeStudioLogic.select(BuiltInPresets.LIGHT)).id)
        val blueByHand = ThemeStudioLogic.setAccent(def, BuiltInPresets.BLUE.accent)
        assertEquals("localify_blue", ThemeStudioLogic.toApply(blueByHand).id)
    }

    @Test fun apply_custom_savesAsCustomPreset_keepingOtherParts() {
        val existing = ThemePreset(ThemeStudioLogic.CUSTOM_ID, "Kustom", global = BackgroundSpec(color = 0xFF111111.toInt()))
        val draft = ThemeStudioLogic.setColor(ThemeStudioLogic.setAccent(def, 0xFF123456.toInt()), Field.BACKGROUND, 0xFF0A0A0A.toInt())
        val p = ThemeStudioLogic.toApply(draft, existing)
        assertEquals(ThemeStudioLogic.CUSTOM_ID, p.id); assertFalse(p.builtIn)
        assertEquals(0xFF123456.toInt(), p.accent); assertEquals(0xFF0A0A0A.toInt(), p.colors.background)
        assertEquals(existing.global, p.global)
        assertFalse(ThemeStudioLogic.isDirty(draft, p))
    }

    @Test fun colors_areForcedOpaque_andNullResets() {
        val d = ThemeStudioLogic.setColor(def, Field.TEXT_SECONDARY, 0x00AABBCC)
        assertEquals(0xFFAABBCC.toInt(), ThemeStudioLogic.valueOf(d.colors, Field.TEXT_SECONDARY))
        assertNull(ThemeStudioLogic.valueOf(ThemeStudioLogic.setColor(d, Field.TEXT_SECONDARY, null).colors, Field.TEXT_SECONDARY))
        assertEquals(0xFF010203.toInt(), ThemeStudioLogic.setAccent(def, 0x00010203).accent)
    }

    @Test fun palettes_areOpaqueAndDistinct() {
        for (list in listOf(ThemeStudioLogic.ACCENT_PALETTE, ThemeStudioLogic.NEUTRAL_PALETTE)) {
            assertEquals(list.size, list.map { it.second }.distinct().size)
            assertTrue(list.all { (it.second ushr 24) == 0xFF })
        }
    }

    @Test fun everyAccentInPalette_staysUsableOnBothModes() {
        for ((_, c) in ThemeStudioLogic.ACCENT_PALETTE) for (dark in listOf(true, false)) {
            val r = ThemeResolver.resolve(ThemePreset("t", "T", accent = c), dark)
            assertTrue(ThemeColorLogic.contrast(r.primary, r.background) >= 3.0)
            assertTrue("$c/$dark", ThemeColorLogic.contrast(r.onPrimary, r.primary) >= 4.0) // aksen tengah-terang: yang terbaik dari putih/hampir-hitam bisa sedikit di bawah 4,5
        }
    }
}
