package com.localify.app.domain.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WallpaperRenderTest {
    private val d = BackgroundSpec()

    // ---------- default = tampilan lama ----------
    @Test fun default_isIdentity_noFilter() {
        assertTrue(WallpaperRender.transform(d, 1080f, 2460f, 899, 2048).let { it.scale == 1f && it.tx == 0f || !it.identity })
        assertNull(WallpaperRender.colorMatrix(d)); assertFalse(WallpaperRender.hasColorEffect(d))
        assertEquals(1f, WallpaperRender.opacityFactor(d), 0f); assertEquals(0f, WallpaperRender.blurDp(d), 0f)
        assertEquals(0, WallpaperRender.fallbackRadiusPx(0))
        // luma efektif default = luma asli (scrim sama dengan versi lama)
        assertEquals(0.37f, WallpaperRender.effectiveLuma(0.37f, d, 0.05f), 1e-5f)
    }

    @Test fun layer_carriesWholeSpecAndDims_defaultsForOldCtor() {
        val m = WallpaperMeta("w_a", "A", 800, 600, 1, 0.4f, 1L)
        val spec = BackgroundSpec(wallpaperId = "w_a", zoom = 9f, blur = 7, saturation = 150, offsetX = 3f)
        val l = WallpaperLayer.from(m, spec)
        assertEquals(4f, l.spec.zoom, 0f); assertEquals(7, l.spec.blur); assertEquals(1f, l.spec.offsetX, 0f); assertEquals(800, l.width); assertEquals(600, l.height)
        val old = WallpaperLayer("w_a", 0.4f, WallpaperFit.FIT)
        assertEquals(BackgroundSpec(fit = WallpaperFit.FIT), old.spec)
        // resolver: spec halaman dibawa utuh; global tidak ikut
        val p = ThemePreset("u", "K", global = BackgroundSpec(wallpaperId = "w_a", blur = 3), pages = mapOf(PageKey.HOME to BackgroundSpec(wallpaperId = "w_a", blur = 20, zoom = 2f)))
        val r = ResolvedWallpapers.of(p, listOf(m))
        assertEquals(3, r.forPage(null)!!.spec.blur); assertEquals(20, r.forPage(PageKey.HOME)!!.spec.blur); assertEquals(2f, r.forPage(PageKey.HOME)!!.spec.zoom, 0f)
        assertEquals(3, r.forPage(PageKey.SEARCH)!!.spec.blur) // halaman tanpa spec: global
    }

    @Test fun resolver_invalidFileStillFallsBack() {
        val m = WallpaperMeta("w_a", "A", 10, 10, 1, 0.4f, 1L)
        val p = ThemePreset("u", "K", global = BackgroundSpec(wallpaperId = "w_a"), pages = mapOf(PageKey.HOME to BackgroundSpec(wallpaperId = "w_a", blur = 9)))
        val r = ResolvedWallpapers.of(p, listOf(m)) { false }
        assertNull(r.global); assertNull(r.forPage(PageKey.HOME))
    }

    // ---------- zoom + offset ----------
    @Test fun transform_fill_neverLeavesEdges_rangeFromContainer_notFromImage() {
        // FILL: lapisan yang digambar = gambar dipotong tengah seukuran wadah; bentuk gambar (lebar/tinggi/persegi) tidak memengaruhi batas geser
        val cw = 1080f; val ch = 2460f
        for ((iw, ih) in listOf(2000 to 1000, 1024 to 2048, 500 to 500, 0 to 0)) {
            for (z in listOf(1f, 1.5f, 2f, 2.9f, 4f)) for (ox in listOf(-1f, -0.3f, 0f, 1f)) for (oy in listOf(-1f, 0f, 1f)) {
                val x = WallpaperRender.transform(BackgroundSpec(zoom = z, offsetX = ox, offsetY = oy), cw, ch, iw, ih)
                val dw = cw * z; val dh = ch * z // lapisan wadah dikali zoom di sekitar pusat
                assertTrue("kiri/kanan $iw x $ih z=$z ox=$ox", (cw - dw) / 2 + x.tx <= 0.001f && (cw + dw) / 2 + x.tx >= cw - 0.001f)
                assertTrue("atas/bawah $iw x $ih z=$z oy=$oy", (ch - dh) / 2 + x.ty <= 0.001f && (ch + dh) / 2 + x.ty >= ch - 0.001f)
            }
        }
    }

    @Test fun transform_fill_zoom1_noTranslationEvenAtExtremePosition_anyImageShape() {
        for ((iw, ih) in listOf(2000 to 1000, 1024 to 2048, 500 to 500)) for ((ox, oy) in listOf(1f to 1f, -1f to -1f, 1f to -1f, -1f to 1f)) {
            val x = WallpaperRender.transform(BackgroundSpec(offsetX = ox, offsetY = oy), 1030f, 350f, iw, ih) // kartu pratinjau lebar (kasus bug)
            assertEquals("$iw x $ih", 0f, x.tx, 0f); assertEquals("$iw x $ih", 0f, x.ty, 0f); assertTrue(x.identity)
        }
    }

    @Test fun transform_fill_zoomed_extremeOffsets_boundedByContainer_horizontalAndVertical() {
        // wadah 1000x400, zoom 2,9 -> rentang X = 1000*1,9/2 = 950, rentang Y = 400*1,9/2 = 380 (bukan dari ukuran gambar 1024x2048)
        val s = BackgroundSpec(zoom = 2.9f)
        val a = WallpaperRender.transform(s.copy(offsetX = 1f, offsetY = -1f), 1000f, 400f, 1024, 2048)
        assertEquals(-950f, a.tx, 0.01f); assertEquals(380f, a.ty, 0.01f)
        val b = WallpaperRender.transform(s.copy(offsetX = -1f, offsetY = 1f), 1000f, 400f, 1024, 2048)
        assertEquals(950f, b.tx, 0.01f); assertEquals(-380f, b.ty, 0.01f)
        val mid = WallpaperRender.transform(s.copy(offsetX = 0.5f, offsetY = 0.25f), 1000f, 400f, 1024, 2048)
        assertEquals(-475f, mid.tx, 0.01f); assertEquals(-95f, mid.ty, 0.01f)
    }

    @Test fun transform_offsetSign_andMaxRange() {
        val x = WallpaperRender.transform(BackgroundSpec(zoom = 2f, offsetX = 1f, offsetY = -1f), 1000f, 1000f, 1000, 1000)
        assertEquals(-500f, x.tx, 0.01f); assertEquals(500f, x.ty, 0.01f) // (1000*2-1000)/2 = 500; +x = tampilan ke kanan -> gambar bergeser kiri
        assertEquals(2f, x.scale, 0f)
    }


    @Test fun transform_fit_blankBarsAtZoom1_keepsCentered_thenCoversByZoom() {
        // FIT: gambar persegi 1000 di wadah 1000x2000: tampil 1000x1000 (bilah kosong atas/bawah)
        val fit = BackgroundSpec(fit = WallpaperFit.FIT)
        val z1 = WallpaperRender.transform(fit.copy(offsetX = 1f, offsetY = 1f), 1000f, 2000f, 1000, 1000)
        assertEquals(0f, z1.tx, 0f); assertEquals(0f, z1.ty, 0f) // tidak boleh bergeser: tepi gambar akan masuk wadah
        val z3 = WallpaperRender.transform(fit.copy(zoom = 3f, offsetX = 1f, offsetY = 1f), 1000f, 2000f, 1000, 1000)
        assertEquals(-1000f, z3.tx, 0.01f) // (3000-1000)/2
        assertEquals(-500f, z3.ty, 0.01f)  // (3000-2000)/2
    }

    @Test fun transform_unknownImageSize_andBadContainer_areSafe() {
        val x = WallpaperRender.transform(BackgroundSpec(zoom = 2f, offsetX = 1f), 800f, 400f, 0, 0)
        assertEquals(-400f, x.tx, 0.01f)
        assertTrue(WallpaperRender.transform(BackgroundSpec(zoom = 2f), 0f, 0f, 10, 10).identity)
        val wild = WallpaperRender.transform(BackgroundSpec(zoom = 99f, offsetX = 50f), 100f, 100f, 100, 100)
        assertEquals(4f, wild.scale, 0f); assertEquals(-150f, wild.tx, 0.01f) // dijepit: zoom 4, offset 1
    }

    // ---------- color matrix ----------
    private fun apply(m: FloatArray, r: Float, g: Float, b: Float) = floatArrayOf(
        m[0] * r + m[1] * g + m[2] * b + m[4], m[5] * r + m[6] * g + m[7] * b + m[9], m[10] * r + m[11] * g + m[12] * b + m[14]
    )

    @Test fun saturation_zeroGivesGray_oneIsIdentity_twoBoosts() {
        val gray = apply(WallpaperRender.colorMatrix(BackgroundSpec(saturation = 0))!!, 200f, 100f, 50f)
        assertEquals(gray[0], gray[1], 0.01f); assertEquals(gray[1], gray[2], 0.01f)
        assertEquals(0.213f * 200 + 0.715f * 100 + 0.072f * 50, gray[0], 0.01f)
        assertNull(WallpaperRender.colorMatrix(BackgroundSpec(saturation = 100)))
        val boosted = apply(WallpaperRender.colorMatrix(BackgroundSpec(saturation = 200))!!, 200f, 100f, 50f)
        assertTrue(boosted[0] - boosted[2] > 200f - 50f) // selisih kanal membesar
    }

    @Test fun brightness_scalesChannels_blackStaysBlack_alphaUntouched() {
        val m = WallpaperRender.colorMatrix(BackgroundSpec(brightness = 50))!!
        val c = apply(m, 100f, 100f, 100f); assertEquals(150f, c[0], 0.01f); assertEquals(150f, c[2], 0.01f)
        assertEquals(0f, apply(m, 0f, 0f, 0f)[1], 0f)
        assertEquals(50f, apply(WallpaperRender.colorMatrix(BackgroundSpec(brightness = -50))!!, 100f, 100f, 100f)[0], 0.01f)
        assertEquals(1f, m[18], 0f); assertEquals(0f, m[15], 0f); assertEquals(20, m.size)
        assertNotNull(WallpaperRender.colorMatrix(BackgroundSpec(brightness = 1)))
    }

    @Test fun opacity_isClampedFactor() {
        assertEquals(0.4f, WallpaperRender.opacityFactor(BackgroundSpec(opacity = 40)), 1e-6f)
        assertEquals(1f, WallpaperRender.opacityFactor(BackgroundSpec(opacity = 900)), 0f)
        assertEquals(0f, WallpaperRender.opacityFactor(BackgroundSpec(opacity = -5)), 0f)
    }

    // ---------- luma efektif + scrim ----------
    @Test fun effectiveLuma_brightnessAndOpacity() {
        assertTrue(WallpaperRender.effectiveLuma(0.4f, BackgroundSpec(brightness = 50), 0f) > 0.4f)
        assertTrue(WallpaperRender.effectiveLuma(0.4f, BackgroundSpec(brightness = -50), 0f) < 0.4f)
        assertEquals(1f, WallpaperRender.effectiveLuma(0.9f, BackgroundSpec(brightness = 50), 0f), 0f) // dijepit
        // opacity TIDAK memengaruhi luma untuk scrim (dipasang sebagai alpha grup gambar+scrim)
        assertEquals(0.9f, WallpaperRender.effectiveLuma(0.9f, BackgroundSpec(opacity = 0), 0.05f), 1e-5f)
        assertEquals(0.9f, WallpaperRender.effectiveLuma(0.9f, BackgroundSpec(opacity = 50), 0.05f), 1e-5f)
    }

    @Test fun scrim_stillKeepsTextReadable_afterBrightening_darkTheme() {
        val bg = 0xFF121212.toInt(); val on = 0xFFB3B3B3.toInt()
        val bright = WallpaperRender.effectiveLuma(0.8f, BackgroundSpec(brightness = 50), 0.006f)
        val a = WallpaperScrim.alpha(bright, true, bg, on)
        assertTrue(a >= WallpaperScrim.alpha(0.8f, true, bg, on)) // lebih terang -> scrim tidak lebih tipis
        val wall = WallpaperScrim.grayOf(minOf(1.0, bright.toDouble() + WallpaperScrim.PESSIMISM))
        assertTrue(a == WallpaperScrim.MAX_ALPHA || ThemeColorLogic.contrast(on, ThemeColorLogic.blend(wall, bg, a)) >= WallpaperScrim.TARGET_CONTRAST)
    }

    // ---------- blur ----------
    @Test fun blur_nativeDp_andFallbackRadius() {
        assertEquals(25f, WallpaperRender.blurDp(BackgroundSpec(blur = 999)), 0f)
        assertEquals(1, WallpaperRender.fallbackRadiusPx(1)); assertEquals(25, WallpaperRender.fallbackRadiusPx(25)); assertEquals(25, WallpaperRender.fallbackRadiusPx(100))
        assertEquals("wallpaper-boxblur-7", WallpaperRender.fallbackKey(7))
    }

    @Test fun boxBlur_smoothsSpike_preservesFlat_keepsAlphaAndSize() {
        val w = 9; val h = 9
        val flat = IntArray(w * h) { 0xFF336699.toInt() }
        assertTrue(BoxBlur.blur(flat, w, h, 2).all { it == 0xFF336699.toInt() }) // datar tetap (tepi dijepit, tanpa gelap)
        val spike = IntArray(w * h) { 0xFF000000.toInt() }; spike[4 * w + 4] = 0xFFFFFFFF.toInt()
        val out = BoxBlur.blur(spike, w, h, 2)
        assertEquals(w * h, out.size)
        val centre = out[4 * w + 4] and 0xFF; assertTrue(centre in 1..254) // melebar
        assertTrue((out[4 * w + 6] and 0xFF) > 0) // menyebar ke tetangga
        assertTrue(out.all { (it ushr 24) == 0xFF }) // alpha tetap
        assertTrue(BoxBlur.blur(spike, w, h, 0).contentEquals(spike)) // radius 0 = salinan
    }
}
