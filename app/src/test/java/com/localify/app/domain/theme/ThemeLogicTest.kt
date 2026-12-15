package com.localify.app.domain.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeLogicTest {
    private val green = 0xFF1DB954.toInt()

    // ---------- MiniJson ----------
    @Test fun miniJson_roundTrip_andRejectsGarbage() {
        val v = mapOf("a" to listOf(1, 2.5, "x\"y\n"), "b" to null, "c" to true)
        val parsed = MiniJson.parse(MiniJson.write(v)) as Map<*, *>
        assertEquals(listOf(1.0, 2.5, "x\"y\n"), parsed["a"]); assertNull(parsed["b"]); assertEquals(true, parsed["c"])
        assertNull(MiniJson.parse("{bad")); assertNull(MiniJson.parse("")); assertNull(MiniJson.parse("[1,2] tail"))
    }

    // ---------- model ----------
    @Test fun activePreset_unknownFallsBackToDefault() {
        assertEquals(ThemeDefaults.DEFAULT_ID, ThemeConfig("tidak-ada").active().id)
        assertEquals("localify_light", ThemeConfig("localify_light").active().id)
        val user = ThemePreset("u1", "Punyaku", ThemeMode.LIGHT)
        assertEquals("u1", ThemeConfig("u1", listOf(user)).active().id)
    }

    @Test fun defaultPreset_isLegacyDarkGreen() {
        assertTrue(ThemeResolver.isLegacyDark(BuiltInPresets.DEFAULT, true))
        assertFalse(ThemeResolver.isLegacyDark(BuiltInPresets.DEFAULT, false))
        assertFalse(ThemeResolver.isLegacyDark(BuiltInPresets.BLUE, true))
        assertFalse(ThemeResolver.isLegacyDark(BuiltInPresets.DEFAULT.copy(dynamic = true), true))
    }

    @Test fun backgroundSpec_clampsEverything() {
        val b = BackgroundSpec(zoom = 99f, offsetX = -5f, blur = 100, brightness = -999, opacity = 500, saturation = -3).clamped()
        assertEquals(4f, b.zoom, 0f); assertEquals(-1f, b.offsetX, 0f); assertEquals(25, b.blur)
        assertEquals(-50, b.brightness); assertEquals(100, b.opacity); assertEquals(0, b.saturation)
    }

    // ---------- JSON ----------
    @Test fun presets_roundTrip() {
        val p = ThemePreset(
            "u1", "Malam Biru", ThemeMode.SYSTEM, dynamic = false, accent = 0xFF336699.toInt(),
            colors = ThemeColors(background = 0xFF101010.toInt(), textSecondary = 0xFFAAAAAA.toInt()),
            global = BackgroundSpec(color = 0xFF202020.toInt(), blur = 7, fit = WallpaperFit.FIT),
            pages = mapOf(PageKey.HOME to BackgroundSpec(wallpaperId = "w1", zoom = 2f))
        )
        val back = ThemeJson.decodePresets(ThemeJson.encodePresets(listOf(p))).single()
        assertEquals(p, back)
    }

    @Test fun decode_dropsInvalidDuplicateAndBuiltInCollisions() {
        val json = """[{"id":"a","name":"A"},{"id":"a","name":"dobel"},{"id":"localify_light","name":"tabrak"},{"id":"","name":"kosong"},{"name":"tanpa id"},"bukan objek",{"id":"b","name":"  "}]"""
        assertEquals(listOf("a"), ThemeJson.decodePresets(json).map { it.id })
        assertTrue(ThemeJson.decodePresets("rusak{").isEmpty())
        assertTrue(ThemeJson.decodePresets(null).isEmpty())
    }

    @Test fun decode_clampsValuesAndIgnoresBadColors() {
        val p = ThemeJson.decodePresets("""[{"id":"x","name":"X","mode":"NGAWUR","accent":"merah","colors":{"background":"#12"},"global":{"blur":999,"zoom":-4,"opacity":-1}}]""").single()
        assertEquals(ThemeMode.DARK, p.mode); assertEquals(green, p.accent); assertNull(p.colors.background)
        assertEquals(25, p.global.blur); assertEquals(1f, p.global.zoom, 0f); assertEquals(0, p.global.opacity)
    }

    @Test fun color_parsing() {
        assertEquals(0xFF1DB954.toInt(), ThemeJson.parseColor("#1DB954")); assertEquals(0xFF1DB954.toInt(), ThemeJson.parseColor("#001DB954"))
        assertNull(ThemeJson.parseColor("1DB954")); assertNull(ThemeJson.parseColor("#12345")); assertNull(ThemeJson.parseColor(5.0))
        assertEquals("#1DB954", ThemeJson.colorToHex(green))
    }

    @Test fun userPresets_cappedAt50() {
        val many = (1..80).map { ThemePreset("p$it", "P$it") }
        assertEquals(ThemeJson.MAX_USER_PRESETS, ThemeJson.decodePresets(ThemeJson.encodePresets(many)).size)
    }

    @Test fun document_versionAndStructure() {
        val doc = ThemeJson.encodeDocument(listOf(ThemePreset("u1", "A")), "u1")
        val cfg = ThemeJson.decodeDocument(doc)!!
        assertEquals("u1", cfg.activePresetId); assertEquals(1, cfg.userPresets.size)
        assertNull(ThemeJson.decodeDocument("""{"schemaVersion":99,"presets":[]}"""))
        assertNull(ThemeJson.decodeDocument("""{"presets":[]}"""))
        assertNull(ThemeJson.decodeDocument("bukan json"))
    }

    @Test fun decodeStored_corruptGivesDefault() {
        val c = ThemeJson.decodeStored("  ", "{{{")
        assertEquals(ThemeDefaults.DEFAULT_ID, c.activePresetId); assertTrue(c.userPresets.isEmpty())
    }

    // ---------- warna ----------
    @Test fun contrast_knownValues() {
        assertEquals(21.0, ThemeColorLogic.contrast(ThemeColorLogic.WHITE, 0xFF000000.toInt()), 0.01)
        assertEquals(1.0, ThemeColorLogic.contrast(green, green), 0.0001)
    }

    @Test fun onColor_picksReadableForeground() {
        assertEquals(ThemeColorLogic.WHITE, ThemeColorLogic.onColor(0xFF121212.toInt()))
        assertEquals(ThemeColorLogic.DARK_TEXT, ThemeColorLogic.onColor(0xFFFFFFFF.toInt()))
        assertEquals(ThemeColorLogic.DARK_TEXT, ThemeColorLogic.onColor(green)) // sama dengan onPrimary lama (hampir hitam)
        for (bg in listOf(0xFF336699.toInt(), 0xFFFFD54F.toInt(), 0xFF800000.toInt(), 0xFF777777.toInt()))
            assertTrue(ThemeColorLogic.contrast(ThemeColorLogic.onColor(bg), bg) >= 4.0)
    }

    @Test fun ensureContrast_darkensForLightBackground_andKeepsGoodColors() {
        val light = 0xFFFFFFFF.toInt()
        assertTrue(ThemeColorLogic.contrast(green, light) < 3.0)
        assertTrue(ThemeColorLogic.contrast(ThemeColorLogic.ensureContrast(green, light, 3.0), light) >= 3.0)
        assertEquals(green, ThemeColorLogic.ensureContrast(green, 0xFF121212.toInt(), 3.0))
    }

    // ---------- turunan ----------
    @Test fun resolvedDefaultDark_matchesLegacyTokens() {
        val r = ThemeResolver.resolve(BuiltInPresets.DEFAULT, true)
        assertEquals(green, r.primary); assertEquals(0xFF121212.toInt(), r.onPrimary); assertEquals(0xFF121212.toInt(), r.background)
        assertEquals(ThemeColorLogic.WHITE, r.onBackground); assertEquals(0xFF1E1E1E.toInt(), r.surface); assertEquals(0xFF2A2A2A.toInt(), r.surfaceVariant)
        assertEquals(0xFFB3B3B3.toInt(), r.onSurfaceVariant); assertEquals(0xFFCF6679.toInt(), r.error)
    }

    @Test fun everyBuiltInPreset_isReadableInBothModes() {
        for (p in BuiltInPresets.ALL) for (dark in listOf(true, false)) {
            val r = ThemeResolver.resolve(p, dark)
            assertTrue("${p.id}/$dark body", ThemeColorLogic.contrast(r.onBackground, r.background) >= 7.0)
            assertTrue("${p.id}/$dark surface", ThemeColorLogic.contrast(r.onSurface, r.surface) >= 7.0)
            assertTrue("${p.id}/$dark secondary", ThemeColorLogic.contrast(r.onSurfaceVariant, r.surfaceVariant) >= 4.5)
            assertTrue("${p.id}/$dark primary", ThemeColorLogic.contrast(r.primary, r.background) >= 3.0)
            assertTrue("${p.id}/$dark onPrimary", ThemeColorLogic.contrast(r.onPrimary, r.primary) >= 4.5)
            assertTrue("${p.id}/$dark container", ThemeColorLogic.contrast(r.onPrimaryContainer, r.primaryContainer) >= 4.5)
        }
    }

    @Test fun customColors_overrideAndStayReadable() {
        val p = ThemePreset("c", "C", ThemeMode.DARK, accent = 0xFF111111.toInt(), colors = ThemeColors(background = 0xFF202020.toInt()))
        val r = ThemeResolver.resolve(p, true)
        assertEquals(0xFF202020.toInt(), r.background)
        assertTrue(ThemeColorLogic.contrast(r.primary, r.background) >= 3.0) // aksen gelap di latar gelap dinaikkan
        assertNotNull(r)
    }
}
