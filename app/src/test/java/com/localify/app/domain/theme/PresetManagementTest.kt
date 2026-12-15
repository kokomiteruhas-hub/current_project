package com.localify.app.domain.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PresetManagementTest {
    private val existing = BuiltInPresets.ALL + ThemePreset("u_1", "Malam Hijau")

    @Test fun normalize_trimsCollapsesAndStripsControl() {
        assertEquals("A B C", PresetManagement.normalize("  A \t B\nC  "))
        assertEquals("", PresetManagement.normalize("   "))
        assertEquals("", PresetManagement.normalize(null))
    }

    @Test fun validateName_rules() {
        assertEquals(PresetError.EMPTY, PresetManagement.validateName("   ", existing))
        assertEquals(PresetError.TOO_LONG, PresetManagement.validateName("x".repeat(PresetManagement.MAX_NAME + 1), existing))
        assertNull(PresetManagement.validateName("x".repeat(PresetManagement.MAX_NAME), existing))
        assertEquals(PresetError.DUPLICATE, PresetManagement.validateName("malam   HIJAU", existing)) // tanpa membedakan huruf & spasi
        assertEquals(PresetError.DUPLICATE, PresetManagement.validateName("ungu", existing)) // bentrok dengan bawaan
        assertNull(PresetManagement.validateName("Malam Hijau", existing, exceptId = "u_1")) // ganti nama ke dirinya sendiri sah
        assertNull(PresetManagement.validateName("Baru", existing))
    }

    @Test fun duplicateName_isUniqueAndBounded() {
        val a = PresetManagement.duplicateName("Malam Hijau", existing)
        assertEquals("Malam Hijau (salinan)", a)
        val b = PresetManagement.duplicateName("Malam Hijau", existing + ThemePreset("u_2", a))
        assertEquals("Malam Hijau (salinan 2)", b)
        val long = PresetManagement.duplicateName("y".repeat(PresetManagement.MAX_NAME), emptyList())
        assertTrue(long.length <= PresetManagement.MAX_NAME && long.endsWith("(salinan)"))
    }

    @Test fun freshId_avoidsCollisions() {
        val id1 = PresetManagement.newId(1000, 5)
        val id2 = PresetManagement.freshId(listOf(ThemePreset(id1, "A")), 1000, 5)
        assertFalse(id1 == id2)
        assertTrue(id1.startsWith("u_") && BuiltInPresets.byId(id1) == null)
    }

    @Test fun fromDraft_keepsWholeConfig_dropsUnknownWallpapers() {
        val draft = ThemePreset("localify_blue", "x", ThemeMode.LIGHT, accent = 0xFFFF0000.toInt(), colors = ThemeColors(background = 0xFF112233.toInt()),
            global = BackgroundSpec(wallpaperId = "w_a"), pages = mapOf(PageKey.HOME to BackgroundSpec(wallpaperId = "w_b"), PageKey.FEED to BackgroundSpec(wallpaperId = "w_gone")), builtIn = true)
        val p = PresetManagement.fromDraft(draft, "u_9", "  Punyaku ", setOf("w_a", "w_b"))
        assertEquals("u_9", p.id); assertEquals("Punyaku", p.name); assertFalse(p.builtIn)
        assertEquals(ThemeMode.LIGHT, p.mode); assertEquals(draft.accent, p.accent); assertEquals(draft.colors, p.colors)
        assertEquals("w_a", p.global.wallpaperId); assertEquals("w_b", p.pages[PageKey.HOME]!!.wallpaperId); assertFalse(PageKey.FEED in p.pages)
    }

    @Test fun copyOf_isFullCopy_notBuiltIn() {
        val src = BuiltInPresets.BLUE
        val c = PresetManagement.copyOf(src, "u_2", "Biru (salinan)")
        assertFalse(c.builtIn); assertEquals(src.accent, c.accent); assertEquals(src.mode, c.mode)
    }

    @Test fun toApplyIn_updatesUserPresetInPlace_evenIfLooksLikeBuiltIn() {
        val mine = ThemePreset("u_1", "Punyaku", ThemeMode.DARK, accent = 0xFFFF0000.toInt(), global = BackgroundSpec(wallpaperId = "w_a"))
        val draft = mine.copy(accent = ThemeDefaults.GREEN, global = mine.global.copy(wallpaperId = null)) // kini sama dengan bawaan DEFAULT
        val r = ThemeStudioLogic.toApplyIn(draft, listOf(mine))
        assertEquals("u_1", r.id); assertEquals("Punyaku", r.name); assertFalse(r.builtIn); assertEquals(ThemeDefaults.GREEN, r.accent)
    }

    @Test fun toApplyIn_fallsBackToLegacyRules() {
        assertEquals("localify_light", ThemeStudioLogic.toApplyIn(BuiltInPresets.LIGHT, emptyList()).id)
        val edited = BuiltInPresets.DEFAULT.copy(accent = 0xFF123456.toInt())
        assertEquals(ThemeStudioLogic.CUSTOM_ID, ThemeStudioLogic.toApplyIn(edited, emptyList()).id)
        val custom = ThemePreset(ThemeStudioLogic.CUSTOM_ID, "Kustom", accent = 1)
        assertEquals(ThemeStudioLogic.CUSTOM_ID, ThemeStudioLogic.toApplyIn(custom.copy(accent = 0xFF222222.toInt()), listOf(custom)).id) // preset "custom" lama tetap bekerja
    }

    @Test fun isDirty_trueWhenDifferentPresetEvenIfSameLook() {
        val a = ThemePreset("u_1", "A"); val b = ThemePreset("u_2", "B")
        val ids = setOf("u_1", "u_2")
        assertTrue(ThemeStudioLogic.isDirtyIn(b, a, ids)); assertFalse(ThemeStudioLogic.isDirtyIn(a, a, ids))
        assertTrue(ThemeStudioLogic.isDirtyIn(BuiltInPresets.DEFAULT, a, ids)) // memilih bawaan bertampilan sama saat preset pengguna aktif
        assertFalse(ThemeStudioLogic.isDirtyIn(BuiltInPresets.DEFAULT, BuiltInPresets.DEFAULT, ids))
    }
}
