package com.localify.app.domain.shortcut

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShortcutLinksTest {
    private val a = ShortcutLinks.ACTION

    @Test fun parse_idTargets() {
        assertEquals(ShortcutTarget.Folder(7), ShortcutLinks.parse(a, "folder", "7", null, null))
        assertEquals(ShortcutTarget.Playlist(3), ShortcutLinks.parse(a, "playlist", "3", null, null))
        assertEquals(ShortcutTarget.VideoPlaylist(12), ShortcutLinks.parse(a, "vplaylist", "12", null, null))
    }

    @Test fun parse_mediaFolder() {
        assertEquals(ShortcutTarget.MediaFolder("primary", "Music/Jpop/"), ShortcutLinks.parse(a, "mfolder", null, "primary", "Music/Jpop/"))
        assertNull(ShortcutLinks.parse(a, "mfolder", null, "", "x"))
        assertNull(ShortcutLinks.parse(a, "mfolder", null, "primary", null))
    }

    @Test fun parse_rejectsForeignOrInvalid() {
        assertNull(ShortcutLinks.parse("android.intent.action.VIEW", "folder", "7", null, null))
        assertNull(ShortcutLinks.parse(null, "folder", "7", null, null))
        assertNull(ShortcutLinks.parse(a, "folder", "abc", null, null))
        assertNull(ShortcutLinks.parse(a, "folder", "0", null, null))
        assertNull(ShortcutLinks.parse(a, "folder", "-4", null, null))
        assertNull(ShortcutLinks.parse(a, "weird", "7", null, null))
    }

    @Test fun shortcutIds_areStableAndOwned() {
        assertEquals("folder:7", ShortcutLinks.shortcutId(ShortcutTarget.Folder(7)))
        assertEquals("playlist:3", ShortcutLinks.shortcutId(ShortcutTarget.Playlist(3)))
        assertEquals("vplaylist:12", ShortcutLinks.shortcutId(ShortcutTarget.VideoPlaylist(12)))
        assertEquals("mfolder:primary|Music/", ShortcutLinks.shortcutId(ShortcutTarget.MediaFolder("primary", "Music/")))
        assertTrue(ShortcutLinks.isOurs("folder:7"))
        assertFalse(ShortcutLinks.isOurs("other_app_shortcut"))
        assertFalse(ShortcutLinks.isOurs("folderx:1"))
    }

    @Test fun labels() {
        assertEquals("Jpop", ShortcutLinks.mediaFolderLabel("primary", "Music/Jpop/"))
        assertEquals("primary", ShortcutLinks.mediaFolderLabel("primary", ""))
        assertEquals("Favorit", ShortcutLinks.cleanLabel("  Favorit "))
        assertEquals("Localify", ShortcutLinks.cleanLabel("   "))
        assertEquals(40, ShortcutLinks.cleanLabel("x".repeat(100)).length)
    }
}

class ShortcutWidgetListTest {
    private val f = ShortcutTarget.Folder(1)
    private val p = ShortcutTarget.Playlist(2)
    private val v = ShortcutTarget.VideoPlaylist(3)
    private val m = ShortcutTarget.MediaFolder("primary", "music/jpop/")

    @Test fun idRoundTrip() {
        for (t in listOf(f, p, v, m)) assertEquals(t, ShortcutLinks.fromShortcutId(ShortcutLinks.shortcutId(t)))
        assertNull(ShortcutLinks.fromShortcutId("garbage"))
        assertNull(ShortcutLinks.fromShortcutId("folder:abc"))
        assertNull(ShortcutLinks.fromShortcutId("mfolder:nopipe"))
    }

    @Test fun encodeDecodeKeepsOrderAndDropsInvalidAndDuplicates() {
        assertEquals(listOf(p, f, m), ShortcutWidgetList.decode(ShortcutWidgetList.encode(listOf(p, f, m))))
        assertEquals(listOf(f, p), ShortcutWidgetList.decode("folder:1\nbad\n\nplaylist:2\nfolder:1"))
        assertEquals(emptyList<ShortcutTarget>(), ShortcutWidgetList.decode(null))
    }

    @Test fun addNoDuplicates() {
        val (l1, a1) = ShortcutWidgetList.add(emptyList(), f)
        assertTrue(a1)
        val (l2, a2) = ShortcutWidgetList.add(l1, f)
        assertFalse(a2); assertEquals(listOf(f), l2)
        assertEquals(listOf(f, p), ShortcutWidgetList.add(l2, p).first)
    }

    @Test fun removeAndMove() {
        val l = listOf(f, p, v)
        assertEquals(listOf(f, v), ShortcutWidgetList.remove(l, p))
        assertEquals(listOf(p, f, v), ShortcutWidgetList.move(l, p, -1))
        assertEquals(listOf(f, v, p), ShortcutWidgetList.move(l, p, 1))
        assertEquals(l, ShortcutWidgetList.move(l, f, -1))   // batas atas
        assertEquals(l, ShortcutWidgetList.move(l, v, 1))    // batas bawah
        assertEquals(l, ShortcutWidgetList.move(l, m, 1))    // tidak ada
    }

    @Test fun scrimClamp() {
        assertEquals(0, ShortcutWidgetList.clampScrim(-5)); assertEquals(80, ShortcutWidgetList.clampScrim(200)); assertEquals(35, ShortcutWidgetList.clampScrim(35))
    }
}

class NavTabsTest {
    private val top = listOf("home", "search", "library", "settings")
    @Test fun detailInheritsNearestTopLevelTab() {
        assertEquals("home", com.localify.app.domain.ui.NavTabs.activeTab(listOf("home", "vplaylist/{id}"), top))
        assertEquals("library", com.localify.app.domain.ui.NavTabs.activeTab(listOf("home", "library", "playlist/{id}"), top))
        assertEquals("search", com.localify.app.domain.ui.NavTabs.activeTab(listOf(null, "home", "search", "album/{id}"), top))
        assertNull(com.localify.app.domain.ui.NavTabs.activeTab(listOf(null), top))
    }
}

class WidgetOpacityTest {
    @Test fun layerAlpha_clampsAndScales() {
        assertEquals(0, ShortcutWidgetList.layerAlpha255(0)); assertEquals(255, ShortcutWidgetList.layerAlpha255(100))
        assertEquals(255, ShortcutWidgetList.layerAlpha255(500)); assertEquals(0, ShortcutWidgetList.layerAlpha255(-5)); assertEquals(127, ShortcutWidgetList.layerAlpha255(50))
    }
    @Test fun scrimFollowsBackgroundOpacity() {
        assertEquals(0, ShortcutWidgetList.scrimAlpha255(35, 0))      // latar transparan: scrim tidak menggelapkan wallpaper Home Screen
        assertEquals(0, ShortcutWidgetList.scrimAlpha255(0, 100))
        assertEquals(89, ShortcutWidgetList.scrimAlpha255(35, 100))  // perilaku lama pada opasitas penuh
        assertTrue(ShortcutWidgetList.scrimAlpha255(35, 50) < ShortcutWidgetList.scrimAlpha255(35, 100))
    }
}

class WidgetBlurTest {
    @Test fun blurTarget() {
        assertEquals(512, ShortcutWidgetList.blurTargetPx(0, 512))
        assertEquals(16, ShortcutWidgetList.blurTargetPx(100, 512))   // batas bawah
        assertTrue(ShortcutWidgetList.blurTargetPx(50, 512) in 17..511)
        assertTrue(ShortcutWidgetList.blurTargetPx(80, 512) < ShortcutWidgetList.blurTargetPx(20, 512))
        assertEquals(512, ShortcutWidgetList.blurTargetPx(-10, 512))
    }
}
