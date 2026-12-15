package com.localify.app.domain.video

import com.localify.app.domain.reco.RecommendationPicker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

private fun v(id: String, path: String?, vol: String? = "external_primary", missing: Boolean = false, playable: Boolean = true) = RecoVideo(id, vol, path, missing, playable)

class RecommendationTabsTest {
    private val all = listOf(
        v("a1", "Movies/Trip/"), v("a2", "Movies/Trip/"), v("a3", "Movies/Trip/Day2/"),
        v("b1", "Movies/Other/"), v("c1", "DCIM/Camera/"), v("sd1", "Movies/Trip/", vol = "1234-ABCD"),
        v("gone", "Movies/Trip/", missing = true), v("bad", "Movies/Trip/", playable = false)
    )
    private val trip = VideoPlaySource.Folder("primary", "movies/trip/", "Trip", recursive = false)
    private fun tab(tabs: List<RecoTab>, k: RecoTabKind) = tabs.firstOrNull { it.kind == k }

    @Test fun all_excludesMissingUnplayableAndTheCurrentVideo() {
        val t = RecommendationTabs.build(all, "a1", VideoPlaySource.None, null, emptyList())
        val ids = tab(t, RecoTabKind.ALL)!!.ids
        assertFalse("gone" in ids || "bad" in ids || "a1" in ids)
        assertEquals(setOf("a2", "a3", "b1", "c1", "sd1"), ids.toSet())
    }

    @Test fun noKnownSource_onlyBaseTabs_noFolderOrPlaylistTab() {
        val t = RecommendationTabs.build(all, "a1", VideoPlaySource.None, null, listOf("b1"))
        assertEquals(listOf(RecoTabKind.ALL, RecoTabKind.RELATED, RecoTabKind.FOR_YOU), t.map { it.kind })
        val home = RecommendationTabs.build(all, "a1", VideoPlaySource.Home, null, emptyList())
        assertTrue(tab(home, RecoTabKind.FOLDER) == null && tab(home, RecoTabKind.PLAYLIST) == null)
    }

    @Test fun folderScope_singleVideo_isOnlyThatFolder_notSubfolders_notOtherVolume() {
        val ids = RecommendationTabs.folderIds(trip, RecommendationTabs.usable(all), "a1")
        assertEquals(listOf("a2"), ids) // a3 ada di subfolder, sd1 di volume lain
    }

    @Test fun folderScope_playAll_includesSubfolders() {
        val rec = trip.copy(recursive = true)
        assertEquals(setOf("a2", "a3"), RecommendationTabs.folderIds(rec, RecommendationTabs.usable(all), "a1").toSet())
    }

    @Test fun folderTab_usesFolderNameLabel() {
        val t = RecommendationTabs.build(all, "a1", trip.copy(recursive = true), null, emptyList())
        assertEquals("Dari Trip", tab(t, RecoTabKind.FOLDER)!!.label)
    }

    @Test fun related_isSamePhysicalFolderOfActiveVideo_notFolderId_andDiffersFromRecursiveFolder() {
        val t = RecommendationTabs.build(all, "a1", trip.copy(recursive = true), null, emptyList())
        assertEquals(listOf("a2"), tab(t, RecoTabKind.RELATED)!!.ids) // sd1 (volume lain) dan a3 (subfolder) bukan terkait
        assertTrue(tab(t, RecoTabKind.FOLDER)!!.ids.toSet() != tab(t, RecoTabKind.RELATED)!!.ids.toSet())
    }

    @Test fun related_hiddenWhenIdenticalToFromFolder() {
        val t = RecommendationTabs.build(all, "a1", trip, null, emptyList())
        assertEquals(listOf("a2"), tab(t, RecoTabKind.FOLDER)!!.ids)
        assertTrue(tab(t, RecoTabKind.RELATED) == null)
    }

    @Test fun related_followsActiveVideoNotThePlaylist() {
        val pl = RecoPlaylist("Favorit", listOf("c1", "b1", "a2"))
        val t = RecommendationTabs.build(all, "c1", VideoPlaySource.Playlist(7), pl, emptyList())
        assertEquals(listOf("b1", "a2"), tab(t, RecoTabKind.PLAYLIST)!!.ids) // urutan playlist, tanpa video aktif
        assertTrue(tab(t, RecoTabKind.RELATED) == null) // c1 sendirian di foldernya
    }

    @Test fun related_unknownLocation_isNotAFolder() {
        val x = listOf(v("p", null, vol = null), v("q", null, vol = null))
        assertTrue(RecommendationTabs.relatedIds("p", x).isEmpty())
    }

    @Test fun playlistTab_usesRealName_hidesWhenDeletedOrOnlyUnavailable() {
        val live = RecommendationTabs.build(all, "a1", VideoPlaySource.Playlist(1), RecoPlaylist("Liburan", listOf("a2", "gone", "bad", "b1")), emptyList())
        assertEquals("Dari Liburan", tab(live, RecoTabKind.PLAYLIST)!!.label)
        assertEquals(listOf("a2", "b1"), tab(live, RecoTabKind.PLAYLIST)!!.ids)
        val deleted = RecommendationTabs.build(all, "a1", VideoPlaySource.Playlist(1), null, emptyList())
        assertTrue(tab(deleted, RecoTabKind.PLAYLIST) == null)
        val onlyGone = RecommendationTabs.build(all, "a1", VideoPlaySource.Playlist(1), RecoPlaylist("Kosong", listOf("gone")), emptyList())
        assertTrue(tab(onlyGone, RecoTabKind.PLAYLIST) == null)
    }

    @Test fun tabOrder_isAllFolderPlaylistRelatedForYou() {
        // Sumber hanya satu per sesi; urutan umum diuji dengan Folder rekursif + Terkait + Untuk Anda.
        val t = RecommendationTabs.build(all, "a1", trip.copy(recursive = true), null, listOf("b1"))
        assertEquals(listOf(RecoTabKind.ALL, RecoTabKind.FOLDER, RecoTabKind.RELATED, RecoTabKind.FOR_YOU), t.map { it.kind })
    }

    @Test fun selectingFromAnotherTab_doesNotChangeTheSource_sameInputsSameFolderTab() {
        // Konteks adalah masukan murni: setelah memilih b1 dari tab Semua, sumber tetap Folder Trip, jadi tab Dari Trip tetap mengacu ke folder asal.
        val before = RecommendationTabs.build(all, "a1", trip.copy(recursive = true), null, emptyList())
        val after = RecommendationTabs.build(all, "b1", trip.copy(recursive = true), null, emptyList())
        assertEquals("Dari Trip", tab(after, RecoTabKind.FOLDER)!!.label)
        assertEquals(setOf("a1", "a2", "a3"), tab(after, RecoTabKind.FOLDER)!!.ids.toSet()) // video aktif baru b1 bukan di folder asal
        assertTrue(tab(before, RecoTabKind.FOLDER) != null)
    }

    @Test fun forYou_isRandomLocalPool_noRepeatUntilExhausted_neverCurrentOrUnusable() {
        val many = (1..60).map { v("v$it", "M/") } + v("gone", "M/", missing = true) + v("bad", "M/", playable = false)
        val picker = RecommendationPicker(Random(5))
        val first = RecommendationTabs.pickForYou(picker, many, "v1")
        assertEquals(RecommendationTabs.FOR_YOU_COUNT, first.size)
        assertFalse("v1" in first || "gone" in first || "bad" in first)
        val second = RecommendationTabs.pickForYou(picker, many, "v1")
        assertTrue("tanpa ulang antar pembukaan sebelum pool habis", first.intersect(second.toSet()).isEmpty())
    }

    @Test fun forYou_poolsAreSeparatePerPickerInstance() {
        val vids = (1..30).map { v("v$it", "M/") }
        val p1 = RecommendationPicker(Random(1)); val p2 = RecommendationPicker(Random(1))
        assertEquals(RecommendationTabs.pickForYou(p1, vids, null), RecommendationTabs.pickForYou(p2, vids, null))
    }

    @Test fun emptyLibrary_onlyAllTab_andEmpty() {
        val t = RecommendationTabs.build(emptyList(), null, VideoPlaySource.None, null, emptyList())
        assertEquals(listOf(RecoTabKind.ALL), t.map { it.kind }); assertTrue(t[0].ids.isEmpty())
    }
}

class VideoGestureZonesTest {
    private val w = 900f

    @Test fun thirds() {
        assertEquals(HZone.LEFT, VideoGestureZones.zoneOf(0f, w)); assertEquals(HZone.LEFT, VideoGestureZones.zoneOf(299f, w))
        assertEquals(HZone.CENTER, VideoGestureZones.zoneOf(300f, w)); assertEquals(HZone.CENTER, VideoGestureZones.zoneOf(599f, w))
        assertEquals(HZone.RIGHT, VideoGestureZones.zoneOf(600f, w)); assertEquals(HZone.RIGHT, VideoGestureZones.zoneOf(899f, w))
    }

    private fun act(x: Float, dx: Float, dy: Float, b: Boolean = true, vol: Boolean = true, sw: Boolean = true, up: Boolean = true) =
        VideoGestureZones.verticalAction(x, w, dx, dy, b, vol, sw, up)

    @Test fun leftBrightness_centerSwitch_rightVolume() {
        assertEquals(VerticalAction.BRIGHTNESS, act(100f, 5f, -100f))
        assertEquals(VerticalAction.MODE_SWITCH, act(450f, 5f, -100f))
        assertEquals(VerticalAction.VOLUME, act(800f, 5f, 100f))
    }

    @Test fun eachZoneDoesOnlyItsOwnAction() {
        for (x in listOf(10f, 450f, 850f)) {
            val a = act(x, 0f, -100f)
            assertEquals(1, listOf(VerticalAction.BRIGHTNESS, VerticalAction.VOLUME, VerticalAction.MODE_SWITCH).count { it == a })
        }
        assertTrue(act(100f, 0f, -100f) != VerticalAction.MODE_SWITCH && act(800f, 0f, -100f) != VerticalAction.MODE_SWITCH)
    }

    @Test fun ambiguousDiagonal_isIgnored() {
        assertEquals(VerticalAction.NONE, act(100f, 90f, -100f)) // hampir 45 derajat
        assertEquals(VerticalAction.NONE, act(450f, 80f, -100f))
        assertEquals(VerticalAction.NONE, act(800f, 100f, 100f))
        assertEquals(VerticalAction.BRIGHTNESS, act(100f, 60f, -100f)) // cukup tegak (>= 1,5x)
    }

    @Test fun horizontalIsNeverVertical() {
        assertEquals(VerticalAction.NONE, act(100f, 100f, 5f)); assertEquals(VerticalAction.NONE, act(450f, -100f, 0f))
    }

    @Test fun modeSwitch_onlyInItsDirection_andDisabledDuringShorts() {
        assertEquals(VerticalAction.NONE, act(450f, 0f, 100f, up = true)) // boxed: hanya ke atas
        assertEquals(VerticalAction.MODE_SWITCH, act(450f, 0f, 100f, up = false)) // layar penuh: hanya ke bawah
        assertEquals(VerticalAction.NONE, act(450f, 0f, -100f, up = false))
        assertEquals(VerticalAction.NONE, act(450f, 0f, -100f, sw = false)) // Shorts
        assertEquals(VerticalAction.NONE, act(450f, 0f, 100f, sw = false, up = false))
    }

    @Test fun disabledBrightnessOrVolume_doNothing_andShortsKeepsThemOff() {
        assertEquals(VerticalAction.NONE, act(100f, 0f, -100f, b = false))
        assertEquals(VerticalAction.NONE, act(800f, 0f, -100f, vol = false))
    }
}

class RecommendationOverlayGestureTest {
    private val g = RecommendationOverlayGesture

    @Test fun canStart_onlyWhenHudHiddenUnlockedNotShortsNotPip() {
        assertTrue(g.canStart(hudVisible = false, locked = false, shorts = false, pip = false, overlayAvailable = true))
        assertFalse(g.canStart(true, false, false, false, true)) // HUD terlihat: swipe-up tidak melakukan apa pun
        assertFalse(g.canStart(false, true, false, false, true)) // terkunci
        assertFalse(g.canStart(false, false, true, false, true)) // Shorts
        assertFalse(g.canStart(false, false, false, true, true)) // PiP
        assertFalse(g.canStart(false, false, false, false, false))
    }

    @Test fun startZone_isABandAboveTheSystemGestureInset_notTheEdge() {
        val h = 2000f; val inset = 60f; val band = 200f
        assertFalse("tepi gestur sistem", g.inStartZone(1990f, h, inset, band))
        assertFalse(g.inStartZone(1941f, h, inset, band))
        assertTrue(g.inStartZone(1900f, h, inset, band)); assertTrue(g.inStartZone(1740f, h, inset, band))
        assertFalse("di atas pita", g.inStartZone(1600f, h, inset, band))
    }

    @Test fun upwardDragOnly_andNotDiagonalOrHorizontal() {
        assertTrue(g.isUpwardDrag(10f, -50f)); assertFalse(g.isUpwardDrag(10f, 50f))
        assertFalse(g.isUpwardDrag(50f, -50f)); assertFalse(g.isUpwardDrag(80f, -20f))
    }

    @Test fun progress_followsFingerExactly_andClamps() {
        assertEquals(0.25f, g.progress(0f, -200f, 800f), 1e-6f)
        assertEquals(1f, g.progress(0f, -2000f, 800f), 1e-6f)
        assertEquals(0f, g.progress(0f, 300f, 800f), 1e-6f)
        assertEquals(0.5f, g.progress(1f, 400f, 800f), 1e-6f) // menarik turun panel terbuka
    }

    @Test fun threshold_isExactlyHalf() {
        assertFalse(g.settlesOpen(0.499f)); assertTrue(g.settlesOpen(0.5f)); assertTrue(g.settlesOpen(0.9f)); assertFalse(g.settlesOpen(0f))
    }
}
