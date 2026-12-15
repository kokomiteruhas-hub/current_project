package com.localify.app.domain.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VisualizerRedesignTest {
    private val M = VisualizerPlayer.MUSIC
    private val V = VisualizerPlayer.VIDEO

    // ---- palet dan warna ----
    @Test fun defaults_musicFromCover_videoPalette() {
        assertEquals(ColorMode.COVER, ColorMode.defaultFor(M))
        assertEquals(ColorMode.PALETTE, ColorMode.defaultFor(V))
        assertEquals(VisualizerPalette.CYAN_TEAL, VisualizerPalette.fromStored(null))
        assertEquals(BarsDesign.AURORA, BarsDesign.fromStored(null))
    }

    @Test fun video_doesNotOfferCoverColor_andStoredCoverFallsBack() {
        assertFalse(ColorMode.COVER in ColorMode.options(V))
        assertEquals(ColorMode.PALETTE, ColorMode.resolve(V, "cover"))
        assertEquals(ColorMode.COVER, ColorMode.resolve(M, "cover"))
        assertEquals(ColorMode.MANUAL, ColorMode.resolve(V, "manual"))
    }

    @Test fun coverMode_withoutUsableColor_fallsBackToCyanTeal() {
        val c = AuroraPalette.resolve(M, ColorMode.COVER, VisualizerPalette.SUNSET, 0, null)
        val expect = AuroraPalette.resolve(M, ColorMode.PALETTE, VisualizerPalette.CYAN_TEAL, 0, null)
        assertEquals(expect, c)
    }

    @Test fun coverMode_inVideo_ignoresCover() {
        val cover = CoverTint(220, 30, 30)
        val v = AuroraPalette.resolve(V, ColorMode.COVER, VisualizerPalette.CYAN_TEAL, 0, cover)
        assertEquals(AuroraPalette.resolve(V, ColorMode.PALETTE, VisualizerPalette.CYAN_TEAL, 0, null), v)
    }

    @Test fun coverMode_usesCoverHue() {
        val c = AuroraPalette.resolve(M, ColorMode.COVER, VisualizerPalette.CYAN_TEAL, 0, CoverTint(220, 30, 30))
        assertTrue("merah dominan: ${c.low}", c.low.r > c.low.b && c.low.r > c.low.g)
    }

    @Test fun manualHue_isWrapped_andChangesColor() {
        assertEquals(10, AuroraPalette.normalizeHue(370))
        assertEquals(350, AuroraPalette.normalizeHue(-10))
        assertEquals(VisualizerSettings.DEFAULT_HUE, VisualizerSettings.parseHue("abc"))
        val a = AuroraPalette.resolve(M, ColorMode.MANUAL, VisualizerPalette.CYAN_TEAL, 0, null)
        val b = AuroraPalette.resolve(M, ColorMode.MANUAL, VisualizerPalette.CYAN_TEAL, 120, null)
        assertTrue(a.low != b.low)
        assertEquals(a, AuroraPalette.resolve(M, ColorMode.MANUAL, VisualizerPalette.CYAN_TEAL, 360, null))
    }

    @Test fun everyColorStaysReadableOnDarkBackground() {
        val covers = listOf(null, CoverTint(10, 10, 60), CoverTint(60, 0, 0), CoverTint(0, 40, 0), CoverTint(120, 20, 200), CoverTint(255, 255, 0))
        val all = mutableListOf<AuroraColors>()
        for (p in VisualizerPalette.entries) all += AuroraPalette.resolve(V, ColorMode.PALETTE, p, 0, null)
        for (h in 0 until 360 step 5) all += AuroraPalette.resolve(M, ColorMode.MANUAL, VisualizerPalette.CYAN_TEAL, h, null)
        for (c in covers) all += AuroraPalette.resolve(M, ColorMode.COVER, VisualizerPalette.CYAN_TEAL, 0, c)
        for (a in all) for (t in listOf(a.low, a.high, a.glow)) {
            assertTrue("kontras $t = ${AuroraPalette.contrast(t)}", AuroraPalette.contrast(t) >= 4.5)
            assertTrue(t.r in 0..255 && t.g in 0..255 && t.b in 0..255)
        }
    }

    @Test fun ensureVisible_leavesBrightColorsAlone_andLightensDarkOnes() {
        val bright = CoverTint(200, 255, 220)
        assertEquals(bright, AuroraPalette.ensureVisible(bright))
        val dark = CoverTint(10, 10, 40)
        assertTrue(AuroraPalette.luminance(AuroraPalette.ensureVisible(dark)) >= AuroraPalette.MIN_LUMINANCE)
    }
    // ---- mode hemat ----
    @Test fun lowPower_autoFollowsBatterySaver_manualIgnoresIt() {
        assertTrue(effectiveLowPower(PowerSource.AUTO, false, true))
        assertFalse(effectiveLowPower(PowerSource.AUTO, true, false)) // pilihan manual tidak dipakai saat Otomatis
        assertTrue(effectiveLowPower(PowerSource.MANUAL, true, false))
        assertFalse(effectiveLowPower(PowerSource.MANUAL, false, true)) // Battery Saver tidak menimpa pilihan manual
    }

    @Test fun lowPower_manualChoiceSurvivesAutoAndBatterySaverToggles() {
        for (manual in listOf(true, false)) {
            val seen = listOf(false, true, false, true).map { effectiveLowPower(PowerSource.MANUAL, manual, it) }
            assertEquals(List(4) { manual }, seen)
        }
        assertEquals(PowerSource.AUTO, PowerSource.fromStored("zzz"))
        assertEquals(PowerSource.MANUAL, PowerSource.fromStored("manual"))
    }

    @Test fun powerStatusText_explainsActiveStateAndReason() {
        assertTrue(powerStatusText(PowerSource.AUTO, false, true).contains("Battery Saver menyala"))
        assertTrue(powerStatusText(PowerSource.AUTO, true, false).contains("Battery Saver mati"))
        assertTrue(powerStatusText(PowerSource.MANUAL, true, false).contains("aktif") && powerStatusText(PowerSource.MANUAL, true, false).contains("pilihanmu"))
        assertTrue(powerStatusText(PowerSource.MANUAL, false, true).contains("mati"))
    }

    @Test fun renderProfile_lowPowerKeepsSmoothRate_butDropsExtras() {
        val n = renderProfile(false); val l = renderProfile(true)
        assertEquals(33L, n.frameMs); assertEquals("laju sama agar gerak tidak patah", n.frameMs, l.frameMs)
        assertTrue(n.glow && n.reflection); assertFalse(l.glow); assertFalse(l.reflection)
        assertEquals(VisualizerLayout.BASE_BARS, l.maxVideoBars); assertEquals(VisualizerLayout.MAX_BARS, n.maxVideoBars)
        assertTrue("tidak boleh di bawah ~24 fps", l.frameMs <= 42L)
    }

    @Test fun lowPower_capsBarCountOnlyInVideo_andNeverBelowBase() {
        for (w in listOf(360f, 800f, 1280f)) {
            val low = minOf(VisualizerLayout.barCount(V, w), renderProfile(true).maxVideoBars)
            assertEquals(VisualizerLayout.BASE_BARS, low)
            assertEquals(VisualizerLayout.BASE_BARS, VisualizerLayout.barCount(M, w))
        }
    }


    // ---- layout ----
    private val none = LInsets()

    @Test fun safeArea_unionOfSystemBarsAndCutout_takesLargestPerSide() {
        val r = VisualizerLayout.safeArea(LRect(0f, 0f, 800f, 400f), LInsets(top = 24f, bottom = 48f), LInsets(left = 40f, top = 30f))
        assertEquals(LRect(40f, 30f, 800f, 352f), r)
    }

    @Test fun music_fitsSlot_thenShrinks_thenHidesBelowMinimum() {
        val container = LRect(0f, 0f, 360f, 800f)
        val slot = LRect(0f, 100f, 360f, 460f)
        val full = VisualizerLayout.music(slot, container, none, none, 120f, false, null)
        assertEquals(AuroraPlacement.MUSIC_SLOT, full.placement); assertEquals(120f, full.bars!!.height, 0.01f)
        val small = VisualizerLayout.music(LRect(0f, 100f, 360f, 150f), container, none, none, 120f, false, null)
        assertEquals(50f, small.bars!!.height, 0.01f)
        val tiny = VisualizerLayout.music(LRect(0f, 100f, 360f, 120f), container, none, none, 120f, false, null)
        assertEquals(AuroraPlacement.HIDDEN, tiny.placement); assertNull(tiny.bars)
    }

    @Test fun music_cutoutAndSystemBarsShrinkTheBars() {
        val container = LRect(0f, 0f, 800f, 360f) // lanskap
        val slot = LRect(0f, 200f, 800f, 360f)
        val l = VisualizerLayout.music(slot, container, LInsets(bottom = 20f), LInsets(left = 44f, right = 44f), 160f, false, null)
        assertEquals(44f, l.bars!!.left, 0.01f); assertEquals(756f, l.bars!!.right, 0.01f); assertEquals(340f, l.bars!!.bottom, 0.01f)
    }

    @Test fun music_reflectionNeverOverlapsNextElement() {
        val container = LRect(0f, 0f, 360f, 800f)
        val slot = LRect(0f, 100f, 360f, 400f)
        val roomy = VisualizerLayout.music(slot, container, none, none, 100f, true, 480f)
        assertEquals(35f, roomy.reflection!!.height, 0.01f)
        assertTrue(roomy.reflection!!.bottom <= 480f)
        val tight = VisualizerLayout.music(slot, container, none, none, 100f, true, 410f) // celah 10 dp
        assertEquals(10f, tight.reflection!!.height, 0.01f)
        assertTrue(tight.reflection!!.bottom <= 410f)
        val none2 = VisualizerLayout.music(slot, container, none, none, 100f, true, 404f) // celah 4 dp < minimum
        assertNull(none2.reflection); assertNotNull(none2.bars)
        assertNull(VisualizerLayout.music(slot, container, none, none, 100f, false, 700f).reflection)
    }

    @Test fun music_reflectionStaysInsideSafeArea() {
        val container = LRect(0f, 0f, 360f, 800f)
        val l = VisualizerLayout.music(LRect(0f, 400f, 360f, 740f), container, LInsets(bottom = 48f), none, 100f, true, null)
        assertTrue(l.reflection == null || l.reflection!!.bottom <= 752f)
    }

    private val land = LRect(0f, 0f, 800f, 360f)

    @Test fun video_prefersBlackBandOutsidePicture() {
        val pic = LRect(0f, 0f, 800f, 300f) // pita hitam bawah 60 dp
        val l = VisualizerLayout.video(land, pic, none, none, 100f, 56f, 0f, false)
        assertEquals(AuroraPlacement.VIDEO_BLACK_BAND, l.placement)
        assertEquals(60f, l.bars!!.height, 0.01f); assertEquals(360f, l.bars!!.bottom, 0.01f)
        assertNull(l.reflection)
    }

    @Test fun video_nearlyEqualBands_staysAtBottom_notFlippingWithZoom() {
        // Gambar dizoom ke bawah 70%: pita atas sedikit lebih besar daripada bawah; batang tetap di bawah.
        for (shrink in listOf(0f, 4f, 10f, 20f)) {
            val pic = LRect(0f, 100f + shrink, 800f, 260f - shrink + 2f)
            val l = VisualizerLayout.video(land, pic, none, none, 40f, 56f, 0f, false)
            assertEquals(AuroraPlacement.VIDEO_BLACK_BAND, l.placement)
            assertEquals(360f, l.bars!!.bottom, 0.01f)
        }
    }

    @Test fun video_clearlyLargerTopBand_stillUsed() {
        val pic = LRect(0f, 240f, 800f, 330f) // atas 240, bawah 30 (>= batas minimum)
        val l = VisualizerLayout.video(land, pic, none, none, 100f, 56f, 0f, false)
        assertEquals(AuroraPlacement.VIDEO_BLACK_BAND, l.placement)
        assertEquals(0f, l.bars!!.top, 0.01f)
    }

    @Test fun video_bandBelowSystemBars_isReduced() {
        val l = VisualizerLayout.video(land, LRect(0f, 0f, 800f, 300f), LInsets(bottom = 20f), none, 100f, 56f, 0f, false)
        assertEquals(40f, l.bars!!.height, 0.01f) // 60 - 20
        assertTrue(l.bars!!.bottom <= 340f)
    }

    @Test fun video_bandWinsEvenWhileHudIsVisible() {
        val l = VisualizerLayout.video(land, LRect(0f, 0f, 800f, 300f), none, none, 100f, 56f, 0f, true)
        assertEquals(AuroraPlacement.VIDEO_BLACK_BAND, l.placement)
    }

    @Test fun video_noBand_docksSlimAtPictureBottom_andLiftsSubtitles() {
        val pic = LRect(0f, 0f, 800f, 360f)
        val l = VisualizerLayout.video(land, pic, none, none, 80f, 56f, 0f, false)
        assertEquals(AuroraPlacement.VIDEO_BOTTOM_DOCK, l.placement)
        assertEquals(VisualizerLayout.DOCK_MAX_DP, l.bars!!.height, 0.01f) // tipis meski Ukuran Besar
        assertEquals(360f, l.bars!!.bottom, 0.01f)
        assertEquals(360f - l.bars!!.top + VisualizerLayout.DOCK_GAP_DP, l.subtitleLift, 0.01f)
    }

    @Test fun video_dockHiddenWhileFullscreenHudVisible_soItNeverCoversControls() {
        val l = VisualizerLayout.video(land, LRect(0f, 0f, 800f, 360f), none, none, 56f, 56f, 0f, true)
        assertEquals(AuroraPlacement.HIDDEN, l.placement); assertNull(l.bars); assertEquals(0f, l.subtitleLift, 0f)
    }

    @Test fun video_inlineBox_dockSitsAboveItsControlsBar() {
        val box = LRect(0f, 0f, 360f, 202f)
        val l = VisualizerLayout.video(box, box, none, none, 56f, 0f, 44f, false)
        assertEquals(AuroraPlacement.VIDEO_BOTTOM_DOCK, l.placement)
        assertEquals(202f - 44f, l.bars!!.bottom, 0.01f)
    }

    @Test fun video_barsNeverEnterSystemBarsOrCutout() {
        val pic = LRect(0f, 0f, 800f, 360f)
        val l = VisualizerLayout.video(land, pic, LInsets(bottom = 16f), LInsets(left = 50f, right = 50f), 56f, 56f, 0f, false)
        assertTrue(l.bars!!.left >= 50f && l.bars!!.right <= 750f && l.bars!!.bottom <= 344f)
    }

    @Test fun video_notEnoughRoom_hidesInsteadOfCoveringPicture() {
        val small = LRect(0f, 0f, 640f, 70f)
        val l = VisualizerLayout.video(small, small, none, none, 56f, 56f, 0f, false) // 70 - 56 = 14 < 24
        assertEquals(AuroraPlacement.HIDDEN, l.placement); assertNull(l.bars)
    }

    // ---- halaman Lirik ----
    private val portrait = LRect(0f, 0f, 360f, 800f)

    private fun overlaps(a: LRect, b: LRect) = a.left < b.right && b.left < a.right && a.top < b.bottom && b.top < a.bottom

    @Test fun lyricsPortrait_stripSitsBetweenLyricsAndInfo_neverOverlapsLyrics() {
        val lyrics = LRect(0f, 100f, 360f, 560f)
        val l = VisualizerLayout.lyricsPortrait(lyrics, portrait, none, none, 80f)
        assertEquals(AuroraPlacement.LYRICS_STRIP, l.placement)
        assertEquals(80f, l.bars!!.height, 0.01f)
        assertEquals(560f, l.bars!!.bottom, 0.01f) // tepat di atas informasi lagu
        assertFalse("strip menimpa lirik", overlaps(l.bars!!, l.contentArea!!))
        assertEquals(lyrics.top, l.contentArea!!.top, 0.01f)
        assertTrue(l.contentArea!!.height >= VisualizerLayout.MIN_LYRICS_PORTRAIT_DP)
        assertNull(l.reflection)
    }

    @Test fun lyricsPortrait_shrinksStrip_beforeLyricsGetBelowMinimum() {
        val lyrics = LRect(0f, 100f, 360f, 100f + VisualizerLayout.MIN_LYRICS_PORTRAIT_DP + VisualizerLayout.STRIP_GAP_DP + 40f)
        val l = VisualizerLayout.lyricsPortrait(lyrics, portrait, none, none, 120f)
        assertEquals(40f, l.bars!!.height, 0.01f)
        assertEquals(VisualizerLayout.MIN_LYRICS_PORTRAIT_DP, l.contentArea!!.height, 0.01f)
    }

    @Test fun lyricsPortrait_hidesWhenSpaceInsufficient_andLeavesLyricsUntouched() {
        val lyrics = LRect(0f, 100f, 360f, 100f + VisualizerLayout.MIN_LYRICS_PORTRAIT_DP + VisualizerLayout.STRIP_GAP_DP + 10f)
        val l = VisualizerLayout.lyricsPortrait(lyrics, portrait, none, none, 120f)
        assertEquals(AuroraPlacement.HIDDEN, l.placement); assertNull(l.bars); assertNull(l.contentArea) // null = lirik utuh
    }

    @Test fun lyricsPortrait_respectsSystemBarsAndCutout() {
        val lyrics = LRect(0f, 60f, 360f, 760f)
        val l = VisualizerLayout.lyricsPortrait(lyrics, portrait, LInsets(bottom = 40f), LInsets(left = 12f, right = 12f), 80f)
        assertTrue(l.bars!!.left >= 12f && l.bars!!.right <= 348f && l.bars!!.bottom <= 760f)
        assertFalse(overlaps(l.bars!!, l.contentArea!!))
    }

    @Test fun lyricsLayouts_areIdenticalForNormalAndKaraoke_andPure() {
        // Layout hanya bergantung pada ukuran; mode lirik (Normal/Karaoke) tidak masuk perhitungan sehingga data lirik tak tersentuh.
        val a = VisualizerLayout.lyricsPortrait(LRect(0f, 100f, 360f, 560f), portrait, none, none, 80f)
        val b = VisualizerLayout.lyricsPortrait(LRect(0f, 100f, 360f, 560f), portrait, none, none, 80f)
        assertEquals(a, b)
    }

    // ---- Acceptance test Tahap 4: screenshot video lanskap fullscreen (batang melintang di atas isi gambar) ----
    @Test fun videoLandscapeFullscreen_screenshotCase_dockedAtBottom_notAcrossPicture() {
        val container = LRect(0f, 0f, 800f, 360f)
        val pic = LRect(101f, 0f, 734f, 360f) // pita hitam hanya kiri-kanan
        for (size in listOf(40f, 56f, 80f)) {
            val l = VisualizerLayout.video(container, pic, none, LInsets(left = 24f), size, 56f, 0f, false)
            assertEquals(AuroraPlacement.VIDEO_BOTTOM_DOCK, l.placement)
            val b = l.bars!!
            assertTrue("di dalam gambar", b.left >= pic.left && b.right <= pic.right)
            assertTrue("menempel di dasar, bukan di tengah", b.top >= 360f - VisualizerLayout.DOCK_MAX_DP - 0.01f)
            assertTrue("tipis", b.height <= VisualizerLayout.DOCK_MAX_DP)
            assertTrue(b.left >= 24f)
            assertEquals("HUD tampil -> disembunyikan", AuroraPlacement.HIDDEN, VisualizerLayout.video(container, pic, none, none, size, 56f, 0f, true).placement)
        }
    }

    // ---- Jumlah batang adaptif (hanya lapisan gambar) ----
    @Test fun barCount_musicAlwaysBase_videoAdaptsToWidth() {
        for (w in listOf(200f, 360f, 800f, 1280f)) assertEquals(VisualizerLayout.BASE_BARS, VisualizerLayout.barCount(M, w))
        assertEquals(40, VisualizerLayout.barCount(V, 200f))   // layar kecil: tidak kurang dari 40, tidak padat
        assertEquals(40, VisualizerLayout.barCount(V, 360f))   // potret / kotak: tetap 40
        assertEquals(66, VisualizerLayout.barCount(V, 600f))
        assertEquals(VisualizerLayout.MAX_BARS, VisualizerLayout.barCount(V, 800f))
        assertEquals(VisualizerLayout.MAX_BARS, VisualizerLayout.barCount(V, 3000f))
    }

    @Test fun barCount_keepsPitchAtLeastTargetOnAnyWidth() {
        for (w in 360..1400 step 20) {
            val n = VisualizerLayout.barCount(V, w.toFloat())
            assertTrue("w=$w n=$n", n in VisualizerLayout.BASE_BARS..VisualizerLayout.MAX_BARS)
            if (n > VisualizerLayout.BASE_BARS && n < VisualizerLayout.MAX_BARS) assertTrue("pitch ${w.toFloat() / n}", w.toFloat() / n >= VisualizerLayout.BAR_PITCH_DP * 0.9f)
        }
    }

    @Test fun resample_keepsEndsAndRange_andIsIdentityForSameSize() {
        val src = FloatArray(40) { (it % 7) / 7f }
        val same = FloatArray(40); VisualizerLayout.resample(src, same)
        for (i in 0 until 40) assertEquals(src[i], same[i], 1e-6f)
        val up = FloatArray(72); VisualizerLayout.resample(src, up)
        assertEquals(src[0], up[0], 1e-6f); assertEquals(src[39], up[71], 1e-6f)
        assertTrue(up.all { it in 0f..1f })
        // monoton antara dua pita: nilai tengah berada di antara tetangganya
        val ramp = FloatArray(40) { it / 39f }; val r = FloatArray(72); VisualizerLayout.resample(ramp, r)
        for (i in 1 until 72) assertTrue(r[i] >= r[i - 1])
    }

    @Test fun resample_silenceStaysSilence_andDoesNotAllocateOrCrashOnTinyArrays() {
        val z = FloatArray(72) { 1f }; VisualizerLayout.resample(FloatArray(40), z)
        assertTrue(z.all { it == 0f })
        VisualizerLayout.resample(FloatArray(0), FloatArray(5)); VisualizerLayout.resample(floatArrayOf(0.5f), FloatArray(3))
    }

    // ---- Matriks keamanan Video: rasio video x ukuran layar x orientasi x mode ----
    private fun fit(w: Float, h: Float, ratio: Float): LRect {
        val pw = if (w / h > ratio) h * ratio else w
        val ph = pw / ratio
        return LRect((w - pw) / 2f, (h - ph) / 2f, (w + pw) / 2f, (h + ph) / 2f)
    }

    @Test fun videoMatrix_neverCoversCenterIndicatorHudSystemBarsOrCutout() {
        val screens = listOf(360f to 800f, 800f to 360f, 320f to 568f, 568f to 320f, 1280f to 800f, 412f to 915f, 915f to 412f)
        val ratios = listOf(16f / 9f, 4f / 3f, 21f / 9f, 9f / 16f, 1f)
        val sys = LInsets(top = 24f, bottom = 16f); val cut = LInsets(left = 24f, top = 30f)
        var shown = 0; var hidden = 0
        for ((sw, sh) in screens) for (ratio in ratios) for (size in listOf(40f, 56f, 80f)) for (hud in listOf(false, true)) {
            val c = LRect(0f, 0f, sw, sh); val pic = fit(sw, sh, ratio)
            val l = VisualizerLayout.video(c, pic, sys, cut, size, 56f, 0f, hud)
            val b = l.bars
            if (b == null) { hidden++; assertEquals(AuroraPlacement.HIDDEN, l.placement); continue }
            shown++
            val tag = "layar ${sw}x$sh rasio $ratio ukuran $size hud $hud"
            val safe = VisualizerLayout.safeArea(c, sys, cut)
            assertTrue("$tag: di luar zona aman", b.left >= safe.left - 0.01f && b.right <= safe.right + 0.01f && b.top >= safe.top - 0.01f && b.bottom <= safe.bottom + 0.01f)
            assertTrue("$tag: tinggi < 24", b.height >= VisualizerLayout.MIN_BARS_DP - 0.01f)
            val indicator = LRect(sw / 2f - 60f, sh / 2f - 24f, sw / 2f + 60f, sh / 2f + 24f) // pil "100%" di tengah layar
            assertFalse("$tag: menimpa indikator volume/kecerahan", overlaps(b, indicator))
            if (l.placement == AuroraPlacement.VIDEO_BOTTOM_DOCK) {
                assertFalse("$tag: dok tampil saat HUD tampil", hud)
                assertTrue("$tag: dok terlalu tinggi", b.height <= VisualizerLayout.DOCK_MAX_DP + 0.01f)
                assertTrue("$tag: dok di luar gambar", b.left >= pic.left - 0.01f && b.right <= pic.right + 0.01f && b.bottom <= pic.bottom + 0.01f)
                assertTrue("$tag: subtitle tidak naik", l.subtitleLift >= sh - b.top)
            } else assertEquals("$tag", 0f, l.subtitleLift, 0f)
            // Pita hitam: tidak menyentuh gambar.
            if (l.placement == AuroraPlacement.VIDEO_BLACK_BAND) assertFalse("$tag: pita menimpa gambar", overlaps(b, pic))
        }
        assertTrue("sebagian kasus harus tampil", shown > 0); assertTrue("sebagian kasus harus tersembunyi (HUD tampil)", hidden > 0)
    }

    @Test fun videoInlineBoxMatrix_dockStaysAboveItsControlsBar() {
        for (ratio in listOf(16f / 9f, 4f / 3f, 21f / 9f, 9f / 16f)) for (w in listOf(320f, 360f, 412f)) {
            val box = LRect(0f, 0f, w, w * 9f / 16f); val pic = fit(box.width, box.height, ratio)
            val l = VisualizerLayout.video(box, pic, none, none, 56f, 0f, 44f, false)
            val b = l.bars ?: continue
            if (l.placement == AuroraPlacement.VIDEO_BOTTOM_DOCK) assertTrue("rasio $ratio lebar $w", b.bottom <= box.bottom - 44f + 0.01f)
            assertTrue(b.left >= 0f && b.right <= w + 0.01f && b.top >= 0f)
        }
    }

    // ---- "Dari sampul" hanya di atas sampul ----
    @Test fun coverColor_onlyOnCover_elsewhereFollowsPalette() {
        assertEquals(ColorMode.COVER, ColorMode.effective(ColorMode.COVER, true))
        assertEquals(ColorMode.PALETTE, ColorMode.effective(ColorMode.COVER, false))
        assertEquals(ColorMode.PALETTE, ColorMode.effective(ColorMode.PALETTE, false)); assertEquals(ColorMode.MANUAL, ColorMode.effective(ColorMode.MANUAL, false))
        val cover = CoverTint(220, 30, 30)
        val off = AuroraPalette.resolve(M, ColorMode.effective(ColorMode.COVER, false), VisualizerPalette.VIOLET, 0, cover)
        assertEquals(AuroraPalette.resolve(M, ColorMode.PALETTE, VisualizerPalette.VIOLET, 0, null), off) // palet terpilih, bukan warna sampul
    }

    // ---- Bentuk (Kapsul + empat Klasik dalam satu pilihan) ----
    @Test fun barForm_mapsDesignAndVariantBothWays_withoutLosingStoredValues() {
        val base = VisualizerSettings(style = VisualizerStyle.BARS, design = BarsDesign.CLASSIC, variant = BarsVariant.ORGANIC, background = VisualizerBackground.DIM, manualHue = 77)
        assertEquals(BarForm.ORGANIC, BarForm.of(base))
        val capsule = BarForm.CAPSULE.applyTo(base)
        assertEquals(BarsDesign.AURORA, capsule.design); assertEquals(BarsDesign.AURORA.let { BarForm.CAPSULE }, BarForm.of(capsule))
        assertEquals("varian Klasik tersimpan tidak hilang", BarsVariant.ORGANIC, capsule.variant)
        assertEquals(VisualizerBackground.DIM, capsule.background); assertEquals(77, capsule.manualHue)
        val back = BarForm.GLOW.applyTo(capsule)
        assertEquals(BarsDesign.CLASSIC, back.design); assertEquals(BarsVariant.GLOW, back.variant); assertEquals(BarForm.GLOW, BarForm.of(back))
    }

    @Test fun barForm_coversEveryDesignAndVariantCombination() {
        for (d in BarsDesign.entries) for (v in BarsVariant.entries) {
            val f = BarForm.of(VisualizerSettings(design = d, variant = v))
            val applied = f.applyTo(VisualizerSettings(design = d, variant = v))
            assertEquals(f, BarForm.of(applied))
            if (d == BarsDesign.CLASSIC) assertEquals(v, applied.variant)
        }
        assertEquals(6, BarForm.entries.size) // Kapsul + empat Klasik + Cahaya puncak simetris
    }
}
