package com.localify.app.domain.playback

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EqualizerLogicTest {
    private val centers = listOf(60, 230, 910, 3600, 14000)

    // ---- Headroom / preamp ----
    @Test fun headroom_flatAndNegativeOnly_needNoPreamp() {
        assertEquals(0.0, EqHeadroom.peakBoostDb(centers, IntArray(5)), 1e-9)
        assertEquals(0.0, EqHeadroom.peakBoostDb(centers, intArrayOf(-600, -300, 0, -900, -100)), 1e-9)
        assertEquals(0.0, EqHeadroom.preampFor(centers, IntArray(5), false), 0.0)
    }

    @Test fun headroom_singleBand_isAboutItsGain() {
        val peak = EqHeadroom.peakBoostDb(centers, intArrayOf(0, 0, 600, 0, 0))
        assertEquals("puncak satu band +6 dB: $peak", 6.0, peak, 0.35)
        assertEquals(-peak, EqHeadroom.preampDb(peak, false), 1e-9)
    }

    @Test fun headroom_overlappingBands_needMoreThanTheLargestSingleBand() {
        val single = EqHeadroom.peakBoostDb(centers, intArrayOf(600, 0, 0, 0, 0))
        val two = EqHeadroom.peakBoostDb(centers, intArrayOf(600, 600, 0, 0, 0))
        assertTrue("tumpang tindih 60+230 Hz menambah puncak: $two vs $single", two > single + 0.3)
        val wide = EqHeadroom.compositeDb(centers, intArrayOf(600, 600, 0, 0, 0), 120.0, q = 0.5)
        val narrow = EqHeadroom.compositeDb(centers, intArrayOf(600, 600, 0, 0, 0), 120.0, q = 2.0)
        assertTrue("Q lebih rendah = tumpang tindih lebih besar: $wide vs $narrow", wide > narrow)
        assertTrue("tidak lebih dari jumlah gain: $two", two <= 12.0)
        val all = EqHeadroom.peakBoostDb(centers, intArrayOf(600, 600, 600, 600, 600))
        assertTrue("semua band +6 dB: $all", all > 6.0 + 0.5 && all <= 12.0)
    }

    @Test fun headroom_compositeIsTheSumOfBands_atTheirCenters() {
        val one = EqHeadroom.compositeDb(centers, intArrayOf(0, 0, 600, 0, 0), 910.0)
        val other = EqHeadroom.compositeDb(centers, intArrayOf(0, 0, 0, 300, 0), 910.0)
        val both = EqHeadroom.compositeDb(centers, intArrayOf(0, 0, 600, 300, 0), 910.0)
        assertEquals(one + other, both, 1e-9)
        assertEquals(6.0, one, 0.01)   // tepat di titik tengah band
    }

    @Test fun preamp_keepLoudness_isLighterButNeverZeroForRealBoosts_andClamped() {
        assertEquals(-6.0, EqHeadroom.preampDb(6.0, false), 1e-9)
        assertEquals(-3.0, EqHeadroom.preampDb(6.0, true), 1e-9)
        assertEquals(0.0, EqHeadroom.preampDb(2.5, true), 1e-9)      // kenaikan kecil: tanpa preamp pada mode keras
        assertTrue(EqHeadroom.preampDb(2.5, false) < 0.0)            // mode aman tetap meredam
        assertEquals(-EqHeadroom.MAX_REDUCTION_DB, EqHeadroom.preampDb(30.0, false), 1e-9)
        assertEquals(0.0, EqHeadroom.preampDb(0.0, false), 0.0)
        assertEquals(0.0, EqHeadroom.preampDb(-3.0, false), 0.0)
    }

    @Test fun preamp_matchesMostLoudPresetsInAReasonableRange() {
        // Preset khas bundel driver (mB): jangan menghasilkan peredaman yang tidak masuk akal.
        val presets = listOf(intArrayOf(300, 0, 0, 0, 300), intArrayOf(500, 300, -200, 400, 400), intArrayOf(400, 100, 900, 300, 0))
        for (p in presets) {
            val db = EqHeadroom.preampFor(centers, p, false)
            assertTrue("preamp $db untuk ${p.toList()}", db < 0.0 && db >= -EqHeadroom.MAX_REDUCTION_DB)
        }
    }

    // ---- Master dan Bass terpisah dari EQ ----
    @Test fun gating_masterOffHoldsEveryEffect_withoutChangingUserChoices() {
        for (user in listOf(true, false)) {
            assertEquals(user, EffectGating.effective(user, true))
            assertFalse(EffectGating.effective(user, false))
        }
    }

    @Test fun bass_activityDoesNotDependOnEqualizerState() {
        // Bass efektif hanya fungsi dari pilihan Bass dan saklar induk: EQ tidak ikut sebagai masukan.
        for (eq in listOf(true, false)) for (bass in listOf(true, false)) for (master in listOf(true, false)) {
            val bassEffective = EffectGating.effective(bass, master)
            val eqEffective = EffectGating.effective(eq, master)
            assertEquals("EQ=$eq bass=$bass master=$master", bass && master, bassEffective)
            if (!eq) assertEquals(bass && master, bassEffective)      // EQ OFF tidak mematikan Bass
            if (!bass) assertEquals(eq && master, eqEffective)         // Bass OFF tidak mematikan EQ
        }
    }

    // ---- Penyimpanan, reset, migrasi ----
    @Test fun levels_roundTrip_andRejectCorruptOrMismatchedData() {
        val l = intArrayOf(-300, 0, 150, 0, 600)
        assertArrayEquals(l, EqPrefs.parseLevels(EqPrefs.formatLevels(l), 5))
        assertNull(EqPrefs.parseLevels(null, 5)); assertNull(EqPrefs.parseLevels("", 5)); assertNull(EqPrefs.parseLevels("1,2,x,4,5", 5)); assertNull(EqPrefs.parseLevels("1,2,3", 5))
    }

    @Test fun reset_setsEveryBandToZero_andNeedsNoPreamp() {
        val flat = EqPrefs.flat(5)
        assertArrayEquals(IntArray(5), flat)
        assertEquals(0.0, EqHeadroom.preampFor(centers, flat, false), 0.0)
        assertEquals("tersimpan sebagai datar", "0,0,0,0,0", EqPrefs.formatLevels(flat))
    }

    @Test fun preset_isStoredAndRestoredWithinRange_elseCustom() {
        assertEquals(3, EqPrefs.parsePreset("3", 10)); assertEquals(-1, EqPrefs.parsePreset("-1", 10))
        assertEquals(-1, EqPrefs.parsePreset("12", 10)); assertEquals(-1, EqPrefs.parsePreset(null, 10)); assertEquals(-1, EqPrefs.parsePreset("abc", 10))
    }

    @Test fun legacySettings_withoutNewKeys_migrateToSafeDefaults_keepingOldLevels() {
        // Pengguna lama hanya punya eq_enabled, eq_levels, dan efek lama: kunci baru kosong.
        assertTrue("master bawaan hidup", EqPrefs.parseMaster(null))
        assertFalse("pertahankan keras suara bawaan mati", EqPrefs.parseKeepLoudness(null))
        assertEquals("preset lama tidak diketahui = kustom", -1, EqPrefs.parsePreset(null, 10))
        assertArrayEquals(intArrayOf(300, 0, 0, 0, 300), EqPrefs.parseLevels("300,0,0,0,300", 5))   // level lama tetap terbaca
        assertFalse(EqPrefs.parseMaster("0")); assertTrue(EqPrefs.parseMaster("1")); assertTrue(EqPrefs.parseMaster("zzz"))
    }

    @Test fun changedBands_listsOnlyWhatChanged() {
        assertEquals(listOf(2), EqPrefs.changedBands(intArrayOf(0, 0, 0, 0, 0), intArrayOf(0, 0, 300, 0, 0)))
        assertEquals(emptyList<Int>(), EqPrefs.changedBands(intArrayOf(1, 2), intArrayOf(1, 2)))
        assertEquals(listOf(0, 4), EqPrefs.changedBands(intArrayOf(0, 1, 2, 3, 4), intArrayOf(9, 1, 2, 3, 8)))
    }

    // ---- Lifecycle pemasangan ----
    @Test fun attach_neverCreatesDuplicateEffectsForTheSameSession() {
        val g = AttachGate()
        val t = g.begin(100)
        assertNotNull(t)
        assertNull("pembuatan sedang berjalan untuk session yang sama", g.begin(100))
        assertTrue(g.finish(t!!)); assertTrue(g.isReady)
        assertNull("sudah siap", g.begin(100))
    }

    @Test fun attach_sessionChangeOrRelease_invalidatesStaleCreation() {
        val g = AttachGate()
        val old = g.begin(100)!!
        val next = g.begin(200)!!                       // session berganti selagi pembacaan pengaturan berjalan
        assertFalse(g.isCurrent(old)); assertFalse(g.finish(old)); assertTrue(g.isCurrent(next))
        g.release()
        assertFalse("setelah dilepas, pembuatan usang tidak boleh selesai", g.finish(next))
        assertFalse(g.isReady); assertNotNull("attach ulang setelah release diperbolehkan", g.begin(200))
    }

    @Test fun attach_rejectsInvalidSessions_andAllowsRetryAfterFailure() {
        val g = AttachGate()
        assertNull(g.begin(0)); assertNull(g.begin(-1))
        val t = g.begin(7)!!; g.fail(t)
        assertNotNull("setelah gagal boleh dicoba lagi", g.begin(7))
    }

    @Test fun attach_repeatedReleaseAndAttachCycles_keepAtMostOneActiveCreation() {
        val g = AttachGate()
        var created = 0
        repeat(50) { i ->
            val t = g.begin(1000 + i % 3)
            if (t != null && g.finish(t)) created++
            if (i % 7 == 0) g.release()
        }
        assertTrue("pembuatan hanya terjadi saat session berubah atau setelah release: $created", created in 1..50)
    }
}
