package com.localify.app.domain.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NowPlayingArtworkTest {
    private val blur20 = BackgroundSpec(blur = 20, brightness = -10, opacity = 80, saturation = 120)

    @Test fun effectSpec_pagePreferredWhenItHasWallpaper_elseGlobal() {
        val p = ThemePreset("x", "x", global = BackgroundSpec(blur = 5), pages = mapOf(PageKey.NOW_PLAYING to blur20.copy(wallpaperId = "w_a")))
        assertEquals(20, NowPlayingArtwork.effectSpec(p).blur)
        val noWp = p.copy(pages = mapOf(PageKey.NOW_PLAYING to blur20)) // spec halaman tanpa wallpaper: global yang berlaku
        assertEquals(5, NowPlayingArtwork.effectSpec(noWp).blur)
        assertEquals(0, NowPlayingArtwork.effectSpec(ThemePreset("y", "y")).blur)
    }

    @Test fun layer_usesThemeStudioSpecExactly_andClamps() {
        val l = NowPlayingArtwork.layer("/a/1.img", 10L, 0.4f, 800, 800, blur20.copy(blur = 99))
        assertEquals(25, l.spec.blur)                   // dijepit seperti spec Theme Studio
        assertEquals(80, l.spec.opacity); assertEquals(120, l.spec.saturation); assertEquals(-10, l.spec.brightness)
        assertEquals("/a/1.img", l.sourcePath)
        assertEquals(0.4f, l.luma, 0f)
    }

    @Test fun layerId_changesWhenFileChangesOrTrackChanges_butNotOnReplay() {
        assertEquals(NowPlayingArtwork.layerId("/a/1.img", 5L), NowPlayingArtwork.layerId("/a/1.img", 5L)) // putar ulang/seek: sama
        assertNotEquals(NowPlayingArtwork.layerId("/a/1.img", 5L), NowPlayingArtwork.layerId("/a/1.img", 6L)) // artwork diganti pada lagu yang sama
        assertNotEquals(NowPlayingArtwork.layerId("/a/1.img", 5L), NowPlayingArtwork.layerId("/a/2.img", 5L))
    }

    @Test fun storedWallpaperLayer_unchanged() {
        assertNull(WallpaperLayer("w_x", 0.5f, WallpaperFit.FILL).sourcePath)
    }
}
