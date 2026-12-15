package com.localify.app.domain.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WallpaperEditorTest {
    private val base = ThemePreset("localify_default", "x", global = BackgroundSpec(wallpaperId = "w_a"))
    private val S = ThemeStudioLogic

    @Test fun everyParameter_changeIsDetectedBySameLook_andDirty() {
        val edits = listOf<(ThemePreset) -> ThemePreset>(
            { S.setZoom(it, 2f) }, { S.setOffsetX(it, 0.5f) }, { S.setOffsetY(it, -0.5f) }, { S.setBlur(it, 5) }, { S.setOpacity(it, 60) },
            { S.setSaturation(it, 150) }, { S.setBrightness(it, -10) }, { S.setFit(it, WallpaperFit.FIT) }
        )
        edits.forEachIndexed { i, e -> val d = e(base); assertFalse("edit $i", S.sameLook(d, base)); assertTrue("dirty $i", S.isDirty(d, base)) }
        assertTrue(S.sameLook(S.setZoom(base, 1f), base)) // nilai sama = tidak kotor
    }

    @Test fun setters_clampAndTouchOnlyGlobalSpec() {
        val d = S.setBlur(S.setZoom(S.setOpacity(base, 999), 99f), -4)
        assertEquals(100, d.global.opacity); assertEquals(4f, d.global.zoom, 0f); assertEquals(0, d.global.blur)
        assertEquals("w_a", d.global.wallpaperId); assertEquals(base.pages, d.pages); assertEquals(base.mode, d.mode)
    }

    @Test fun toApply_carriesWholeSpec_andPagesSpecs() {
        val spec = BackgroundSpec(wallpaperId = "w_a", zoom = 2.5f, offsetX = 0.4f, offsetY = -0.2f, blur = 8, opacity = 70, saturation = 130, brightness = 15, fit = WallpaperFit.FIT)
        val page = BackgroundSpec(wallpaperId = "w_b", blur = 3)
        val applied = S.toApply(base.copy(global = spec, pages = mapOf(PageKey.HOME to page, PageKey.FEED to BackgroundSpec())))
        assertEquals(ThemeStudioLogic.CUSTOM_ID, applied.id); assertEquals(spec, applied.global)
        assertEquals(mapOf(PageKey.HOME to page), applied.pages) // halaman tanpa wallpaper dibuang, spec halaman utuh
    }

    @Test fun toApplyIn_updatesUserPresetWithWholeSpec() {
        val mine = ThemePreset("u_1", "Punyaku", global = BackgroundSpec(wallpaperId = "w_a", blur = 2))
        val draft = mine.copy(global = mine.global.copy(zoom = 3f, saturation = 50, brightness = 20))
        val r = S.toApplyIn(draft, listOf(mine))
        assertEquals("u_1", r.id); assertEquals("Punyaku", r.name); assertEquals(3f, r.global.zoom, 0f); assertEquals(50, r.global.saturation); assertEquals(20, r.global.brightness); assertEquals(2, r.global.blur)
    }

    @Test fun oldPresetWithDefaultSpec_staysIdentical_andBuiltInMatchStillWorks() {
        val old = ThemePreset("custom", "Kustom", ThemeMode.LIGHT, global = BackgroundSpec(wallpaperId = "w_a"))
        assertEquals(BackgroundSpec(wallpaperId = "w_a"), S.toApply(old).global)
        assertTrue(S.sameLook(old, old.copy(global = old.global.copy())))
        assertEquals("localify_light", S.toApply(BuiltInPresets.LIGHT).id)
        assertFalse(S.isAdjusted(old.global))
    }

    @Test fun reset_restoresDefaults_keepsWallpaperChoice_andDisablesWhenDefault() {
        val d = S.setFit(S.setBrightness(S.setBlur(S.setZoom(base, 3f), 9), 30), WallpaperFit.FIT)
        assertTrue(S.isAdjusted(d.global))
        val r = S.resetAdjust(d)
        assertEquals(BackgroundSpec(wallpaperId = "w_a"), r.global); assertFalse(S.isAdjusted(r.global))
        assertTrue(S.sameLook(r, base))
    }

    @Test fun discard_semantics_activeUntouchedByDraftEdits() {
        val active = base; val draft = S.setBlur(active, 12)
        assertEquals(0, active.global.blur) // draf tidak mengubah objek aktif
        assertTrue(S.sameLook(active, active)); assertFalse(S.sameLook(draft, active))
    }

    @Test fun gesture_zoomAndPan_stayWithinBounds_andRoundTrip() {
        val s = BackgroundSpec(wallpaperId = "w_a")
        val z = WallpaperRender.applyGesture(s, 0f, 0f, 2f, 1000f, 1000f, 1000, 1000)
        assertEquals(2f, z.zoom, 0f); assertEquals(0f, z.offsetX, 1e-6f)
        val p = WallpaperRender.applyGesture(z, -250f, 100f, 1f, 1000f, 1000f, 1000, 1000) // jari ke kiri 250 px, ke bawah 100: range = 500
        assertEquals(0.5f, p.offsetX, 1e-4f); assertEquals(-0.2f, p.offsetY, 1e-4f)
        assertEquals(-250f, WallpaperRender.transform(p, 1000f, 1000f, 1000, 1000).tx, 0.01f) // gambar benar-benar bergeser sejauh jari
        val far = WallpaperRender.applyGesture(p, -9999f, 9999f, 1f, 1000f, 1000f, 1000, 1000)
        assertEquals(1f, far.offsetX, 0f); assertEquals(-1f, far.offsetY, 0f) // dijepit di tepi
        assertEquals(4f, WallpaperRender.applyGesture(z, 0f, 0f, 10f, 1000f, 1000f, 1000, 1000).zoom, 0f)
        // zoom 1 pada gambar persegi tanpa rentang: offset kembali 0
        assertEquals(0f, WallpaperRender.applyGesture(s, 80f, 80f, 1f, 1000f, 1000f, 500, 500).offsetX, 0f)
        // zoom keluar menyusutkan rentang: offset ikut dijepit tanpa melewati tepi
        val out = WallpaperRender.applyGesture(far, 0f, 0f, 0.5f, 1000f, 1000f, 1000, 1000)
        assertEquals(1f, out.zoom, 0f); assertEquals(0f, out.offsetX, 0f)
    }

    @Test fun saveAndDuplicate_keepWholeSpec() {
        val spec = BackgroundSpec(wallpaperId = "w_a", zoom = 2f, blur = 6, opacity = 80, saturation = 120, brightness = -5, offsetX = 0.3f, fit = WallpaperFit.FIT)
        val saved = PresetManagement.fromDraft(base.copy(global = spec), "u_9", "Baru", setOf("w_a"))
        assertEquals(spec, saved.global)
        assertEquals(spec, PresetManagement.copyOf(saved, "u_10", "Baru (salinan)").global)
    }

    @Test fun miniCut_cutsListAboveMiniWindow_keepsMinHeight_ignoresNonOverlap() {
        // daftar 300..1000, mini mulai 700, margin 12 -> potong 1000-(700-12)=312
        assertEquals(312f, S.miniCut(300f, 1000f, 700f, 12f, 160f), 0.01f)
        assertEquals(0f, S.miniCut(300f, 1000f, 1000f, 12f, 160f), 0f) // mini di bawah daftar
        assertEquals(0f, S.miniCut(300f, 1000f, 300f, 12f, 160f), 0f)  // mini di atas/di tepi atas daftar (tidak memotong daftar sama sekali)
        assertEquals(540f, S.miniCut(300f, 1000f, 350f, 12f, 160f), 0.01f) // dibatasi: sisa tinggi 160 (700-160)
        assertEquals(0f, S.miniCut(300f, 400f, 350f, 12f, 160f), 0f) // daftar sudah lebih pendek dari minimal
    }
}
