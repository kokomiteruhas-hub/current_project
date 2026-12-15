package com.localify.app.domain.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeHeaderSettingsTest {
    @Test fun defaultsWhenNothingStored() = assertEquals(HomeHeaderSettings(), HomeHeaderSettings.fromStored(null, null, null, null))

    @Test fun parsesStoredValues() {
        val s = HomeHeaderSettings.fromStored("0", "0", "5", "soft")
        assertEquals(HomeHeaderSettings(false, false, 5, HeaderMotion.SOFT), s)
    }

    @Test fun invalidValuesFallBack() {
        val s = HomeHeaderSettings.fromStored("x", "x", "99", "zzz")
        assertEquals(HomeHeaderSettings(true, true, 4, HeaderMotion.CLEAR), s)
    }

    @Test fun baseScaleCoversRotationCorners() {
        // s >= cos(t) + 1,78 * sin(t) untuk kotak 16:9 agar sudut tidak terbuka.
        for (m in HeaderMotion.entries) {
            val t = Math.toRadians(m.rotationDeg.toDouble())
            assertTrue(m.baseScale >= Math.cos(t) + 1.78 * Math.sin(t) - 1e-6)
        }
    }

    @Test fun showLimitAndRestParsedAndClamped() {
        val s = HomeHeaderSettings.fromStored(null, null, null, null, "4", "2", "7")
        assertEquals(4, s.showMin); assertEquals(4, s.showMax); assertEquals(7, s.restDays)
        assertEquals(7L * 24 * 60 * 60 * 1000, s.restMs)
        val bad = HomeHeaderSettings.fromStored(null, null, null, null, "x", "99", "0")
        assertEquals(3, bad.showMin); assertEquals(10, bad.showMax); assertEquals(3, bad.restDays)
    }

    @Test fun newSettingsDefaultToPreviousBehavior() {
        val d = HomeHeaderSettings()
        assertEquals(5, d.slotCount); assertEquals(3, d.minVideos); assertEquals(1, d.minSongs); assertEquals(30, d.refreshAfterMin)
        assertEquals(d, HomeHeaderSettings.fromStored(null, null, null, null, null, null, null, null, null, null, null))
    }

    @Test fun restAndRefreshAcceptTypedValuesInRange() {
        val s = HomeHeaderSettings.fromStored(null, null, null, null, restDays = "10", refreshAfterMin = "45")
        assertEquals(10, s.restDays); assertEquals(45, s.refreshAfterMin)
        assertEquals(365, HomeHeaderSettings.fromStored(null, null, null, null, restDays = "365").restDays)
        assertEquals(3, HomeHeaderSettings.fromStored(null, null, null, null, restDays = "366").restDays)
        assertEquals(1440, HomeHeaderSettings.fromStored(null, null, null, null, refreshAfterMin = "1440").refreshAfterMin)
        assertEquals(30, HomeHeaderSettings.fromStored(null, null, null, null, refreshAfterMin = "1441").refreshAfterMin)
    }

    @Test fun slotsAndMinimumsParsedAndClamped() {
        val s = HomeHeaderSettings.fromStored(null, null, null, null, slotCount = "10", minVideos = "6", minSongs = "3", refreshAfterMin = "0")
        assertEquals(10, s.slotCount); assertEquals(6, s.minVideos); assertEquals(3, s.minSongs); assertEquals(0, s.refreshAfterMin)
        // jumlah slot tidak sah -> bawaan; minimal tidak boleh melebihi slot
        val bad = HomeHeaderSettings.fromStored(null, null, null, null, slotCount = "99", minVideos = "x", minSongs = "9", refreshAfterMin = "-5")
        assertEquals(5, bad.slotCount); assertEquals(3, bad.minVideos); assertEquals(1, bad.minSongs); assertEquals(30, bad.refreshAfterMin)
        val tight = HomeHeaderSettings(slotCount = 5, minVideos = 6, minSongs = 3).normalized()
        assertTrue(tight.minVideos + tight.minSongs <= tight.slotCount)
    }
}
