package com.localify.app.domain.theme

import com.localify.app.navigation.Routes
import com.localify.app.navigation.pageKeyOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PageWallpaperTest {
    private fun meta(id: String, luma: Float = 0.4f) = WallpaperMeta(id, id, 10, 10, 1, luma, 1L)
    private val index = listOf(meta("w_g", 0.1f), meta("w_h", 0.5f), meta("w_s", 0.9f))
    private fun preset(global: String? = null, vararg pages: Pair<PageKey, String?>) = ThemePreset(
        "u", "K", global = BackgroundSpec(wallpaperId = global), pages = pages.associate { (k, id) -> k to BackgroundSpec(wallpaperId = id) }
    )

    @Test fun pageKey_fromRoutes_stable_detailsShareOneKey_othersFollowGlobal() {
        assertEquals(PageKey.HOME, pageKeyOf(Routes.HOME)); assertEquals(PageKey.SEARCH, pageKeyOf(Routes.SEARCH))
        assertEquals(PageKey.LIBRARY, pageKeyOf(Routes.LIBRARY)); assertEquals(PageKey.SETTINGS, pageKeyOf(Routes.SETTINGS))
        for (r in listOf(Routes.ALBUM, Routes.ARTIST, Routes.PLAYLIST, Routes.GENRE, Routes.FOLDER, Routes.SMART, Routes.VPLAYLIST)) assertEquals(r, PageKey.DETAIL, pageKeyOf(r))
        for (r in listOf(Routes.EQUALIZER, Routes.STATISTICS, Routes.TRASH, Routes.THEME_STUDIO, null, "route_baru")) assertNull(r, pageKeyOf(r))
    }

    @Test fun priority_page_beats_global_beats_none() {
        val r = ResolvedWallpapers.of(preset("w_g", PageKey.HOME to "w_h"), index)
        assertEquals("w_h", r.forPage(PageKey.HOME)!!.id) // halaman menang
        assertEquals("w_g", r.forPage(PageKey.SEARCH)!!.id) // tanpa entri -> global
        assertEquals("w_g", r.forPage(null)!!.id) // route tanpa kunci (Equalizer dll.) -> global
        assertNull(ResolvedWallpapers.of(preset(null), index).forPage(PageKey.HOME)) // tidak ada apa pun -> tema
        assertEquals("w_h", ResolvedWallpapers.of(preset(null, PageKey.HOME to "w_h"), index).forPage(PageKey.HOME)!!.id) // halaman tanpa global
        assertNull(ResolvedWallpapers.of(preset(null, PageKey.HOME to "w_h"), index).forPage(PageKey.SEARCH))
    }

    @Test fun invalidPageWallpaper_unknownId_orUnusableFile_fallsBackToGlobal_thenToTheme() {
        val p = preset("w_g", PageKey.HOME to "w_tidak_ada", PageKey.SEARCH to "w_s", PageKey.LIBRARY to "w_h")
        val r = ResolvedWallpapers.of(p, index) { it != "w_s" } // berkas w_s rusak/hilang
        assertEquals("w_g", r.forPage(PageKey.HOME)!!.id) // id tak dikenal
        assertEquals("w_g", r.forPage(PageKey.SEARCH)!!.id) // berkas tak bisa dipakai
        assertEquals("w_h", r.forPage(PageKey.LIBRARY)!!.id) // yang valid tetap
        val none = ResolvedWallpapers.of(p, index) { false } // semua berkas rusak -> tema
        assertNull(none.forPage(PageKey.HOME)); assertNull(none.forPage(null))
        assertNull(ResolvedWallpapers.of(preset("w_hilang", PageKey.HOME to "w_hilang2"), index).forPage(PageKey.HOME))
    }

    @Test fun deletingPageWallpaper_restoresGlobal_deletingGlobal_keepsPages() {
        val p = preset("w_g", PageKey.HOME to "w_h")
        val afterPageDelete = WallpaperLogic.clearReference(p, "w_h")
        val r1 = ResolvedWallpapers.of(afterPageDelete, index.filterNot { it.id == "w_h" })
        assertEquals("w_g", r1.forPage(PageKey.HOME)!!.id); assertEquals("w_g", r1.forPage(PageKey.SEARCH)!!.id)
        val afterGlobalDelete = WallpaperLogic.clearReference(p, "w_g")
        val r2 = ResolvedWallpapers.of(afterGlobalDelete, index.filterNot { it.id == "w_g" })
        assertEquals("w_h", r2.forPage(PageKey.HOME)!!.id) // wallpaper halaman utuh
        assertNull(r2.forPage(PageKey.SEARCH)) // halaman lain: tema
    }

    @Test fun oldPresets_withoutPages_lookExactlyLikeGlobalOnly() {
        val old = ThemePreset("u", "Lama", global = BackgroundSpec(wallpaperId = "w_g"))
        assertTrue(old.pages.isEmpty())
        val r = ResolvedWallpapers.of(old, index)
        for (k in PageKey.entries) assertEquals("w_g", r.forPage(k)!!.id)
        assertNull(ResolvedWallpapers.of(BuiltInPresets.DEFAULT, index).forPage(PageKey.HOME))
    }

    @Test fun studio_setPageWallpaper_followGlobalRemovesEntry_andIsDirtyAndKeptOnApply() {
        val def = BuiltInPresets.DEFAULT
        val d1 = ThemeStudioLogic.setPageWallpaper(def, PageKey.HOME, "w_h")
        assertEquals("w_h", d1.pages[PageKey.HOME]!!.wallpaperId); assertTrue(ThemeStudioLogic.isDirty(d1, def))
        val applied = ThemeStudioLogic.toApply(d1)
        assertEquals(ThemeStudioLogic.CUSTOM_ID, applied.id); assertEquals("w_h", applied.pages[PageKey.HOME]!!.wallpaperId)
        assertFalse(ThemeStudioLogic.isDirty(d1, applied))
        val d2 = ThemeStudioLogic.setPageWallpaper(d1, PageKey.HOME, null) // Ikuti global
        assertTrue(d2.pages.isEmpty()); assertFalse(ThemeStudioLogic.isDirty(d2, def)) // sama dengan bawaan lagi
        val d3 = ThemeStudioLogic.setPageWallpaper(d1, PageKey.DETAIL, "w_s")
        assertTrue(ThemeStudioLogic.isDirty(d3, applied)) // mengganti halaman lain membuat kotor
    }

    @Test fun apply_dropsPageEntriesWithoutWallpaper_andJsonRoundTripKeepsPages() {
        val d = preset("w_g", PageKey.HOME to "w_h", PageKey.SEARCH to null)
        val applied = ThemeStudioLogic.toApply(d)
        assertEquals(setOf(PageKey.HOME), applied.pages.keys)
        val back = ThemeJson.decodePresets(ThemeJson.encodePresets(listOf(applied))).single()
        assertEquals("w_h", back.pages[PageKey.HOME]!!.wallpaperId)
    }

    @Test fun usages_listPageNames_forDeleteDialog() {
        val cfg = ThemeConfig("u", listOf(preset("w_g", PageKey.DETAIL to "w_g")))
        assertEquals(listOf("K", "K (detail)"), WallpaperLogic.usages(cfg, "w_g"))
    }
}

class FeedWallpaperTest {
    private val index = listOf(WallpaperMeta("w_g", "g", 10, 10, 1, 0.3f, 1L), WallpaperMeta("w_f", "f", 10, 10, 1, 0.8f, 1L))

    @Test fun feed_isNotARoute_andResolvesLikeAnyPage() {
        for (r in listOf(null, "feed", "media_feed", "home", "now_playing")) assertTrue(com.localify.app.navigation.pageKeyOf(r).let { it != PageKey.FEED && it != PageKey.NOW_PLAYING })
        val p = ThemePreset("u", "K", global = BackgroundSpec(wallpaperId = "w_g"), pages = mapOf(PageKey.FEED to BackgroundSpec(wallpaperId = "w_f")))
        val r = ResolvedWallpapers.of(p, index)
        assertEquals("w_f", r.forPage(PageKey.FEED)!!.id); assertEquals("w_g", r.forPage(PageKey.HOME)!!.id)
        assertEquals("w_g", ResolvedWallpapers.of(p.copy(pages = emptyMap()), index).forPage(PageKey.FEED)!!.id) // tanpa pilihan Feed -> global
        assertNull(ResolvedWallpapers.of(BuiltInPresets.DEFAULT, index).forPage(PageKey.FEED)) // tanpa wallpaper -> permukaan polos lama
    }

    @Test fun oldStoredPresets_withoutFeed_decodeAndFollowGlobal() {
        val json = """[{"id":"u","name":"Lama","global":{"wallpaperId":"w_g"},"pages":{"HOME":{"wallpaperId":"w_f"},"BUKAN_HALAMAN":{"wallpaperId":"w_f"}}}]"""
        val p = ThemeJson.decodePresets(json).single()
        assertEquals(setOf(PageKey.HOME), p.pages.keys)
        assertEquals("w_g", ResolvedWallpapers.of(p, index).forPage(PageKey.FEED)!!.id)
    }

    @Test fun deletingFeedWallpaper_restoresGlobal_forFeed() {
        val p = ThemePreset("u", "K", global = BackgroundSpec(wallpaperId = "w_g"), pages = mapOf(PageKey.FEED to BackgroundSpec(wallpaperId = "w_f")))
        val after = WallpaperLogic.clearReference(p, "w_f")
        assertEquals("w_g", ResolvedWallpapers.of(after, index.filterNot { it.id == "w_f" }).forPage(PageKey.FEED)!!.id)
        assertEquals(listOf("K (feed)"), WallpaperLogic.usages(ThemeConfig("u", listOf(p)), "w_f"))
    }
}
