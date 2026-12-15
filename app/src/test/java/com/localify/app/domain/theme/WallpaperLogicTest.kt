package com.localify.app.domain.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WallpaperLogicTest {
    private fun meta(id: String) = WallpaperMeta(id, "N $id", 100, 50, 1000, 0.4f, 1L)

    @Test fun limit_isTen_boundary() {
        assertTrue(WallpaperLogic.canAdd(0)); assertTrue(WallpaperLogic.canAdd(9)); assertFalse(WallpaperLogic.canAdd(10)); assertFalse(WallpaperLogic.canAdd(11))
    }

    @Test fun scaledSize_capsLongestSideAt2048_keepsAspect_neverUpscales() {
        assertEquals(2048 to 1536, WallpaperLogic.scaledSize(4000, 3000))
        assertEquals(1536 to 2048, WallpaperLogic.scaledSize(3000, 4000))
        assertEquals(2048 to 2048, WallpaperLogic.scaledSize(5000, 5000))
        assertEquals(2048 to 1, WallpaperLogic.scaledSize(100_000, 40)) // minimal 1 px
        assertEquals(2048 to 1000, WallpaperLogic.scaledSize(2048, 1000)) // tepat batas: tidak diubah
        assertEquals(800 to 600, WallpaperLogic.scaledSize(800, 600)) // kecil: tidak diperbesar
        assertEquals(0 to 0, WallpaperLogic.scaledSize(0, 100))
    }

    @Test fun sampleSize_powerOfTwo_keepsAtLeastTarget() {
        assertEquals(1, WallpaperLogic.sampleSize(2000, 1000, 2048))
        assertEquals(1, WallpaperLogic.sampleSize(3000, 2000, 2048)) // 3000/2 = 1500 < 2048
        assertEquals(2, WallpaperLogic.sampleSize(4096, 3000, 2048))
        assertEquals(4, WallpaperLogic.sampleSize(8192, 6000, 2048))
        assertEquals(8, WallpaperLogic.sampleSize(8192, 6000, 1024))
        for ((w, h) in listOf(12000 to 9000, 4032 to 3024, 640 to 480)) assertTrue(maxOf(w, h) / WallpaperLogic.sampleSize(w, h, 2048) >= minOf(2048, maxOf(w, h)))
    }

    @Test fun displayName_fromSourceFile() {
        assertEquals("pantai senja", WallpaperLogic.displayName("pantai senja.jpg", 1))
        assertEquals("a.b", WallpaperLogic.displayName("a.b.png", 1))
        assertEquals("Wallpaper 3", WallpaperLogic.displayName(null, 3))
        assertEquals("Wallpaper 2", WallpaperLogic.displayName("   .png", 2))
        assertEquals(40, WallpaperLogic.displayName("x".repeat(100) + ".jpg", 1).length)
        assertEquals("a b", WallpaperLogic.displayName("a\n\n  b.jpg", 1))
    }

    @Test fun newId_isSafeForFileNames_andUnique() {
        val a = WallpaperLogic.newId(1_700_000_000_000, 7); val b = WallpaperLogic.newId(1_700_000_000_000, 8)
        assertTrue(a.matches(Regex("w_[0-9a-z]+_[0-9a-z]+"))); assertTrue(a != b)
    }

    @Test fun index_roundTrip_andCorruptTolerance() {
        val list = listOf(meta("w_a"), meta("w_b"))
        assertEquals(list, WallpaperLogic.decodeIndex(WallpaperLogic.encodeIndex(list)))
        assertTrue(WallpaperLogic.decodeIndex("rusak{").isEmpty()); assertTrue(WallpaperLogic.decodeIndex(null).isEmpty())
        val messy = """[{"id":"w_a","w":10,"h":10},{"id":"w_a","w":10,"h":10},{"id":"../x","w":10,"h":10},{"id":"w_c","w":0,"h":5},"x",{"w":1,"h":1}]"""
        assertEquals(listOf("w_a"), WallpaperLogic.decodeIndex(messy).map { it.id })
    }

    @Test fun index_cappedAtTen_onDecode() {
        val many = (1..15).map { meta("w_$it") }
        assertEquals(10, WallpaperLogic.decodeIndex(WallpaperLogic.encodeIndex(many)).size)
    }

    @Test fun usages_findGlobalAndPageReferences_ofUserPresetsOnly() {
        val p = ThemePreset("u", "Kustom", global = BackgroundSpec(wallpaperId = "w_a"), pages = mapOf(PageKey.HOME to BackgroundSpec(wallpaperId = "w_a"), PageKey.SEARCH to BackgroundSpec(wallpaperId = "w_b")))
        val cfg = ThemeConfig("u", listOf(p))
        assertEquals(listOf("Kustom", "Kustom (home)"), WallpaperLogic.usages(cfg, "w_a"))
        assertEquals(listOf("Kustom (search)"), WallpaperLogic.usages(cfg, "w_b"))
        assertTrue(WallpaperLogic.usages(cfg, "w_zzz").isEmpty()); assertTrue(WallpaperLogic.usages(ThemeConfig(), "w_a").isEmpty())
    }

    @Test fun clearReference_removesOnlyThatWallpaper_keepsRest() {
        val p = ThemePreset("u", "K", accent = 0xFF123456.toInt(), global = BackgroundSpec(color = 0xFF111111.toInt(), wallpaperId = "w_a", blur = 5),
            pages = mapOf(PageKey.HOME to BackgroundSpec(wallpaperId = "w_a"), PageKey.SEARCH to BackgroundSpec(wallpaperId = "w_b")))
        val c = WallpaperLogic.clearReference(p, "w_a")
        assertNull(c.global.wallpaperId); assertEquals(5, c.global.blur); assertEquals(0xFF111111.toInt(), c.global.color)
        assertNull(c.pages[PageKey.HOME]!!.wallpaperId); assertEquals("w_b", c.pages[PageKey.SEARCH]!!.wallpaperId)
        assertEquals(p.accent, c.accent)
        assertFalse(WallpaperLogic.isUsed(ThemeConfig("u", listOf(c)), "w_a"))
    }

    @Test fun orphans_areFilesNotInIndex_onlyOurFiles() {
        val files = listOf("w_a.webp", "w_a.t.webp", "w_a.b.webp", "w_b.webp", "w_b.t.webp", "w_x_b.webp", "notes.txt", "other.webp")
        assertEquals(listOf("w_b.webp", "w_b.t.webp", "w_x_b.webp"), WallpaperLogic.orphans(files, setOf("w_a")))
        assertEquals(listOf("w_x_b.webp"), WallpaperLogic.orphans(files, setOf("w_a", "w_b")))
    }

    @Test fun studio_selectingWallpaper_makesDraftDirty_andIsKeptOnApply() {
        val def = BuiltInPresets.DEFAULT
        val sel = ThemeStudioLogic.setWallpaper(def, "w_a")
        assertTrue(ThemeStudioLogic.isDirty(sel, def))
        val applied = ThemeStudioLogic.toApply(sel)
        assertEquals(ThemeStudioLogic.CUSTOM_ID, applied.id); assertEquals("w_a", applied.global.wallpaperId)
        assertFalse(ThemeStudioLogic.isDirty(sel, applied))
        assertFalse(ThemeStudioLogic.isDirty(ThemeStudioLogic.setWallpaper(sel, null), def)) // dilepas -> sama dengan bawaan lagi
    }
}
