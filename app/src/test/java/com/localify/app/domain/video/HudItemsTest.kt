package com.localify.app.domain.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HudItemsTest {
    @Test fun defaults_matchOldLayout() {
        val p = HudItem.parsePlacements(null)
        assertEquals(HudPlace.TOP, p[HudItem.SPEED]); assertEquals(HudPlace.TOP, p[HudItem.VISUALIZER])
        assertEquals(HudPlace.BOTTOM, p[HudItem.SCALE]); assertEquals(HudPlace.BOTTOM, p[HudItem.LOCK])
        assertEquals(HudItem.entries.size, p.size)
    }

    @Test fun roundTrip_unknownIgnored_andLegacyHiddenMigrates() {
        val p = HudItem.parsePlacements(null).toMutableMap().apply { put(HudItem.PIP, HudPlace.TOP); put(HudItem.SPEED, HudPlace.HIDDEN) }
        assertEquals(p, HudItem.parsePlacements(HudItem.encodePlacements(p)))
        assertEquals(HudPlace.TOP, HudItem.parsePlacements("speed:x")[HudItem.SPEED])
        assertEquals(HudPlace.BOTTOM, HudItem.parsePlacements("ab:b")[HudItem.AB])
        assertEquals(HudPlace.HIDDEN, HudItem.parsePlacements(null, "pip, scale")[HudItem.PIP])
        assertEquals(HudPlace.HIDDEN, HudItem.parsePlacements(null, "pip, scale")[HudItem.SCALE])
        assertEquals(HudPlace.BOTTOM, HudItem.parsePlacements("pip:b", "pip")[HudItem.PIP]) // pengaturan baru menang
    }

    @Test fun lock_isAlwaysBottomLeft() {
        assertEquals(HudPlace.BOTTOM, HudItem.parsePlacements("lock:h")[HudItem.LOCK])
        assertEquals(HudPlace.BOTTOM, HudItem.parsePlacements("lock:a", "lock")[HudItem.LOCK])
        assertTrue(HudBottomLayout.canAssign(HudItem.parsePlacements(null), HudItem.parseSides(null), HudItem.LOCK, HudPlace.BOTTOM, HudSide.RIGHT, 328f))
    }

    @Test fun placeCycle() {
        assertEquals(HudPlace.BOTTOM, HudPlace.TOP.next()); assertEquals(HudPlace.HIDDEN, HudPlace.BOTTOM.next()); assertEquals(HudPlace.TOP, HudPlace.HIDDEN.next())
    }

    @Test fun bottomCapacity_portraitAndLandscape() {
        // Potret 360 dp: lebar baris 328 dp -> sisi bebas 86 dp; kanan (86-40)/40 = 1; kiri tanpa kunci 2, dengan kunci 1.
        assertEquals(1 to 2, HudBottomLayout.capacity(328f, false))
        assertEquals(1 to 1, HudBottomLayout.capacity(328f, true))
        val land = HudBottomLayout.capacity(800f, true)
        assertTrue(land.first >= 4 && land.second >= 4) // lanskap: ikon diperbesar 1,3x, kapasitas tetap lega
        assertEquals(1f, HudBottomLayout.scaleFor(328f), 0f)
        assertEquals(HudBottomLayout.LANDSCAPE_SCALE, HudBottomLayout.scaleFor(800f), 0f)
        assertEquals(HudBottomLayout.LANDSCAPE_SCALE, HudBottomLayout.scaleFor(500f), 0f)
        assertEquals(0 to 0, HudBottomLayout.capacity(100f, true))
    }

    @Test fun sides_defaultsParseAndRoundTrip() {
        val s = HudItem.parseSides(null)
        assertEquals(HudSide.LEFT, s[HudItem.SCALE]); assertEquals(HudSide.RIGHT, s[HudItem.PIP])
        val m = s.toMutableMap().apply { put(HudItem.PIP, HudSide.LEFT) }
        assertEquals(m, HudItem.parseSides(HudItem.encodeSides(m)))
        assertEquals(HudSide.RIGHT, HudItem.parseSides("zzz:l,pip:x,bogus")[HudItem.PIP])
    }

    @Test fun canAssign_capacityPerSide() {
        // Potret 328 dp: kapasitas kanan 1, kiri 1 (kunci memakai satu tempat kiri).
        val p = HudItem.parsePlacements(null).toMutableMap().apply { listOf(HudItem.SCALE, HudItem.REPEAT, HudItem.PIP).forEach { put(it, HudPlace.TOP) } }
        val s = HudItem.parseSides(null).toMutableMap()
        assertTrue(HudBottomLayout.canAssign(p, s, HudItem.REPEAT, HudPlace.BOTTOM, HudSide.RIGHT, 328f))
        p[HudItem.REPEAT] = HudPlace.BOTTOM; s[HudItem.REPEAT] = HudSide.RIGHT
        assertTrue(!HudBottomLayout.canAssign(p, s, HudItem.PIP, HudPlace.BOTTOM, HudSide.RIGHT, 328f))
        assertTrue(HudBottomLayout.canAssign(p, s, HudItem.PIP, HudPlace.BOTTOM, HudSide.LEFT, 328f))
        assertEquals(HudSide.LEFT, HudBottomLayout.sideForBottom(p, s, HudItem.PIP, 328f))
        p[HudItem.PIP] = HudPlace.BOTTOM; s[HudItem.PIP] = HudSide.LEFT
        assertEquals(null, HudBottomLayout.sideForBottom(p, s, HudItem.SCALE, 328f)) // kedua sisi penuh
        assertTrue(HudBottomLayout.canAssign(p, s, HudItem.SCALE, HudPlace.TOP, HudSide.LEFT, 328f)) // atas selalu boleh
    }

    @Test fun idsAreUnique() {
        assertEquals(HudItem.entries.size, HudItem.entries.map { it.id }.toSet().size)
    }

    @Test fun clamps() {
        assertEquals(1f, HudDefaults.clampAlpha(5f), 0f)
        assertEquals(0.55f, HudDefaults.clampAlpha(-1f), 0f)
        assertEquals(1f, HudDefaults.clampAlpha(Float.NaN), 0f)
        assertEquals(10f, HudDefaults.clampHudSeconds(99f), 0f)
        assertEquals(1f, HudDefaults.clampHudSeconds(0f), 0f)
        assertEquals(3.5f, HudDefaults.clampHudSeconds(3.6f), 0f)
        assertEquals(3.5f, HudDefaults.clampHudSeconds(Float.NaN), 0f)
    }
}
