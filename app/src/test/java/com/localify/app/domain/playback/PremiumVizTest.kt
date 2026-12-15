package com.localify.app.domain.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PremiumStylesTest {
    private val legacy = listOf("off", "bars", "waveform", "circular", "ambient")
    private val added = listOf(
        "spectrum", "mirror_spectrum", "spectrum_3d", "led", "line_spectrum", "radial", "particle", "liquid", "plasma", "geometric", "tunnel",
        "oscilloscope", "gradient_flow", "fire", "smoke", "galaxy"
    )

    @Test fun fiveLegacyThenSixteenNewStylesListedInTheSpec() {
        // Spesifikasi bernomor 6..21 = 16 gaya bernama (walau tertulis 15); semuanya diimplementasikan.
        assertEquals(5 + added.size, VisualizerStyle.entries.size)
    }

    @Test fun legacyFiveKeepTheirOrderAndStoredValues() {
        assertEquals(legacy, VisualizerStyle.entries.take(5).map { it.stored })
        assertEquals(listOf("Mati", "Spectrum Bars", "Waveform", "Circular", "Ambient"), VisualizerStyle.entries.take(5).map { it.label })
    }

    @Test fun storedValuesAreUnique_andRoundTrip() {
        val all = VisualizerStyle.entries.map { it.stored }
        assertEquals(all.size, all.toSet().size)
        for (st in VisualizerStyle.entries) assertEquals(st, VisualizerStyle.fromStored(st.stored))
    }

    @Test fun oldAliasesStillMapToLegacyStyles_notToNewOnes() {
        assertEquals(VisualizerStyle.BARS, VisualizerStyle.fromStored("mirror"))
        assertEquals(VisualizerStyle.WAVEFORM, VisualizerStyle.fromStored("line"))
        assertEquals(VisualizerStyle.OFF, VisualizerStyle.fromStored("tidak-dikenal"))
        assertEquals(VisualizerStyle.OFF, VisualizerStyle.fromStored(null))
        assertFalse(added.any { it == "mirror" || it == "line" })
    }

    @Test fun isPremium_onlyForTheNewStyles() {
        for (st in VisualizerStyle.entries.take(5)) assertFalse(PremiumStyles.isPremium(st))
        for (st in VisualizerStyle.entries.drop(5)) assertTrue(PremiumStyles.isPremium(st))
    }

    @Test fun legacyPositionOptionsAreUnchanged() {
        val m = VisualizerPlayer.MUSIC; val v = VisualizerPlayer.VIDEO
        assertEquals(listOf(VisualizerPosition.BELOW_COVER, VisualizerPosition.BOTTOM, VisualizerPosition.CENTER, VisualizerPosition.TOP, VisualizerPosition.BETWEEN), VisualizerPosition.options(m, VisualizerStyle.BARS))
        assertEquals(listOf(VisualizerPosition.BETWEEN, VisualizerPosition.BELOW_COVER), VisualizerPosition.options(m, VisualizerStyle.WAVEFORM))
        assertEquals(listOf(VisualizerPosition.AROUND), VisualizerPosition.options(m, VisualizerStyle.CIRCULAR))
        assertEquals(listOf(VisualizerPosition.BACKGROUND), VisualizerPosition.options(m, VisualizerStyle.AMBIENT))
        assertEquals(listOf(VisualizerPosition.BOTTOM, VisualizerPosition.OUTSIDE, VisualizerPosition.TOP, VisualizerPosition.CENTER), VisualizerPosition.options(v, VisualizerStyle.BARS))
        assertEquals(listOf(VisualizerPosition.CORNER), VisualizerPosition.options(v, VisualizerStyle.CIRCULAR))
        assertEquals(listOf(VisualizerPosition.EDGE), VisualizerPosition.options(v, VisualizerStyle.AMBIENT))
        assertTrue(VisualizerPosition.options(m, VisualizerStyle.OFF).isEmpty())
    }

    @Test fun everyNewStyleHasValidPositionsForBothPlayers() {
        for (player in VisualizerPlayer.entries) for (st in VisualizerStyle.entries.drop(5)) {
            val opts = VisualizerPosition.options(player, st)
            assertTrue("$st/$player kosong", opts.isNotEmpty())
            assertEquals(opts.size, opts.toSet().size)
            assertEquals(opts.first(), VisualizerPosition.defaultFor(player, st))
            // posisi tersimpan yang tak berlaku untuk gaya ini kembali ke bawaan; yang berlaku dipertahankan
            assertEquals(opts.first(), VisualizerPosition.resolve(player, st, VisualizerPosition.AROUND.takeIf { it !in opts } ?: VisualizerPosition.EDGE.takeIf { it !in opts }))
            assertEquals(opts.last(), VisualizerPosition.resolve(player, st, opts.last()))
        }
    }

    @Test fun music_noNewStyleUsesAroundBecauseThatBelongsToCircular() {
        for (st in VisualizerStyle.entries.drop(5)) assertFalse(VisualizerPosition.AROUND in VisualizerPosition.options(VisualizerPlayer.MUSIC, st))
    }

    @Test fun families_sixSpectrumTenAbstract() {
        val fam = VisualizerStyle.entries.drop(5).groupBy { PremiumStyles.family(it) }
        assertEquals(6, fam[PremiumFamily.SPECTRUM]!!.size)
        assertEquals(10, fam[PremiumFamily.ABSTRACT]!!.size)
    }

    private val newStyles get() = VisualizerStyle.entries.drop(5)

    @Test fun music_newStylesNeverCoverTheArtwork_onlyStripsAndBackground() {
        val overCover = setOf(VisualizerPosition.TOP, VisualizerPosition.CENTER, VisualizerPosition.BOTTOM, VisualizerPosition.AROUND)
        for (st in newStyles) {
            val opts = VisualizerPosition.options(VisualizerPlayer.MUSIC, st)
            assertTrue("$st menimpa sampul", opts.none { it in overCover })
            assertEquals(VisualizerPosition.BETWEEN, opts.first()) // bawaan sama dengan Gelombang
        }
    }

    @Test fun music_backgroundOnlyForAbstractStyles_likeAmbient() {
        for (st in newStyles) {
            val bg = VisualizerPosition.BACKGROUND in VisualizerPosition.options(VisualizerPlayer.MUSIC, st)
            assertEquals("$st", PremiumStyles.family(st) == PremiumFamily.ABSTRACT, bg)
        }
    }

    @Test fun music_spectrumFamilyMirrorsWaveformOptions() {
        for (st in newStyles.filter { PremiumStyles.family(it) == PremiumFamily.SPECTRUM })
            assertEquals(VisualizerPosition.options(VisualizerPlayer.MUSIC, VisualizerStyle.WAVEFORM), VisualizerPosition.options(VisualizerPlayer.MUSIC, st))
    }

    @Test fun video_stripStylesFollowWaveform_compactStylesFollowCircular() {
        val wave = VisualizerPosition.options(VisualizerPlayer.VIDEO, VisualizerStyle.WAVEFORM)
        val circ = VisualizerPosition.options(VisualizerPlayer.VIDEO, VisualizerStyle.CIRCULAR)
        for (st in newStyles) {
            val opts = VisualizerPosition.options(VisualizerPlayer.VIDEO, st)
            if (PremiumStyles.usesVideoStrip(st)) assertEquals("$st", wave, opts) else assertEquals("$st", circ, opts)
        }
    }

    @Test fun video_tenStripStyles_sixCompactStyles() {
        assertEquals(10, newStyles.count { PremiumStyles.usesVideoStrip(it) })
        assertEquals(setOf(VisualizerStyle.RADIAL, VisualizerStyle.PARTICLE, VisualizerStyle.PLASMA, VisualizerStyle.GEOMETRIC, VisualizerStyle.TUNNEL, VisualizerStyle.GALAXY), newStyles.filterNot { PremiumStyles.usesVideoStrip(it) }.toSet())
        for (st in VisualizerStyle.entries.take(5)) assertFalse(PremiumStyles.usesVideoStrip(st))
    }

    @Test fun backgroundOpacityIsReduced_butPositive() {
        assertTrue(PremiumStyles.BACKGROUND_OPACITY in 0.2f..0.8f)
    }
}

class VizMathTest {
    @Test fun energy_meanAndClampedRange() {
        val b = floatArrayOf(0f, 0.5f, 1f, 0.5f)
        assertEquals(0.5f, VizMath.energy(b, 0, 4), 1e-6f)
        assertEquals(0.75f, VizMath.energy(b, 1, 3), 1e-6f)
        assertEquals(0f, VizMath.energy(b, 3, 3), 1e-6f)
        assertEquals(0.5f, VizMath.energy(b, -5, 99), 1e-6f)
        assertEquals(0f, VizMath.energy(b, 10, 20), 1e-6f)
    }

    @Test fun follow_attackFasterThanRelease_andNeverOvershoots() {
        val up = VizMath.follow(0f, 1f, 0.033f, 0.05f, 0.25f)
        val down = 1f - VizMath.follow(1f, 0f, 0.033f, 0.05f, 0.25f)
        assertTrue("attack > release", up > down)
        assertTrue(up in 0f..1f && down in 0f..1f)
        var v = 0f
        repeat(200) { v = VizMath.follow(v, 0.6f, 0.033f, 0.05f, 0.25f); assertTrue(v <= 0.6f + 1e-5f) }
        assertEquals(0.6f, v, 1e-3f)
        assertEquals(0.3f, VizMath.follow(0.3f, 0.3f, 0.033f, 0.05f, 0.25f), 1e-6f)
    }

    @Test fun follow_isFrameRateIndependent() {
        var a = 0f; repeat(10) { a = VizMath.follow(a, 1f, 0.01f, 0.1f, 0.2f) }
        var b = 0f; repeat(1) { b = VizMath.follow(b, 1f, 0.1f, 0.1f, 0.2f) }
        assertEquals(a, b, 1e-4f)
    }

    @Test fun litSegments_roundsAndClamps() {
        assertEquals(0, VizMath.litSegments(0f, 14)); assertEquals(14, VizMath.litSegments(1f, 14)); assertEquals(14, VizMath.litSegments(5f, 14))
        assertEquals(0, VizMath.litSegments(-1f, 14)); assertEquals(7, VizMath.litSegments(0.5f, 14)); assertEquals(1, VizMath.litSegments(0.04f, 14))
    }

    @Test fun bandAt_mapsPositionToBand() {
        assertEquals(0, VizMath.bandAt(0f, 40)); assertEquals(39, VizMath.bandAt(1f, 40)); assertEquals(0, VizMath.bandAt(-1f, 40)); assertEquals(39, VizMath.bandAt(2f, 40))
        assertEquals(20, VizMath.bandAt(0.5f, 40))
    }
}

class BandHistoryTest {
    @Test fun newestFirst_andRingOverwritesOldest() {
        val hst = BandHistory(3, 2)
        for (i in 1..5) hst.push(floatArrayOf(i.toFloat(), -i.toFloat()))
        assertEquals(5f, hst.get(0)[0]); assertEquals(4f, hst.get(1)[0]); assertEquals(3f, hst.get(2)[0])
        assertEquals(3, hst.filled)
    }

    @Test fun unfilledLayersAreZero_andClearResets() {
        val hst = BandHistory(4, 3)
        hst.push(floatArrayOf(1f, 2f, 3f))
        assertEquals(0f, hst.get(2)[1]); assertEquals(1, hst.filled)
        hst.clear()
        assertEquals(0, hst.filled); assertEquals(0f, hst.get(0)[0])
    }

    @Test fun shortSourceIsPaddedWithZeros() {
        val hst = BandHistory(2, 4); hst.push(floatArrayOf(1f, 1f))
        assertEquals(0f, hst.get(0)[3])
    }
}

class ParticleFieldTest {
    private fun run(mode: ParticleField.Mode, seed: Int, steps: Int, bass: Float, beat: Float = 0f, budget: Int = 48): ParticleField {
        val f = ParticleField(48, seed)
        repeat(steps) { f.step(0.033f, mode, bass, bass * 0.8f, bass * 0.5f, beat, budget) }
        return f
    }

    @Test fun deterministicForTheSameSeed() {
        val a = run(ParticleField.Mode.PARTICLE, 3, 120, 0.7f); val b = run(ParticleField.Mode.PARTICLE, 3, 120, 0.7f)
        assertEquals(a.aliveCount(), b.aliveCount())
        for (i in 0 until a.capacity) { assertEquals(a.x[i], b.x[i], 0f); assertEquals(a.life[i], b.life[i], 0f) }
    }

    @Test fun silenceSpawnsNothing() {
        for (mode in ParticleField.Mode.entries) assertEquals(0, run(mode, 5, 200, 0f).aliveCount())
    }

    @Test fun loudMusicSpawns_butNeverMoreThanBudgetOrCapacity() {
        for (mode in ParticleField.Mode.entries) {
            val f = run(mode, 9, 300, 0.9f, 0.6f, budget = 20)
            assertTrue("$mode tidak menyala", f.aliveCount() > 0)
            assertTrue("$mode melebihi anggaran: ${f.aliveCount()}", f.aliveCount() <= 20)
        }
        assertTrue(run(ParticleField.Mode.PARTICLE, 9, 300, 0.9f).aliveCount() <= 48)
    }

    @Test fun louderMusicGivesMoreParticles() {
        val quiet = run(ParticleField.Mode.PARTICLE, 4, 90, 0.12f).aliveCount()
        val loud = run(ParticleField.Mode.PARTICLE, 4, 90, 0.95f).aliveCount()
        assertTrue("loud=$loud quiet=$quiet", loud > quiet)
    }

    @Test fun lifeExpiresAfterMusicStops() {
        val f = run(ParticleField.Mode.SMOKE, 2, 200, 0.9f)
        assertTrue(f.aliveCount() > 0)
        repeat(400) { f.step(0.033f, ParticleField.Mode.SMOKE, 0f, 0f, 0f, 0f) }
        assertEquals(0, f.aliveCount())
    }

    @Test fun smokeAndEmbersRiseUpward_particlesLeaveCenter() {
        val smoke = run(ParticleField.Mode.SMOKE, 6, 150, 0.8f)
        for (i in 0 until smoke.capacity) if (smoke.life[i] > 0f) assertTrue(smoke.vy[i] < 0f)
        val ember = run(ParticleField.Mode.EMBER, 6, 100, 0.8f, 0.5f)
        for (i in 0 until ember.capacity) if (ember.life[i] > 0f) assertTrue(ember.vy[i] < 0f)
        val p = run(ParticleField.Mode.PARTICLE, 6, 40, 0.8f)
        val far = (0 until p.capacity).filter { p.life[it] > 0f }.count { kotlin.math.hypot(p.x[it] - 0.5f, p.y[it] - 0.5f) > 0.06f }
        assertTrue(far > 0)
    }

    @Test fun noNaNAndAgeStaysInRange() {
        for (mode in ParticleField.Mode.entries) {
            val f = run(mode, 8, 300, 0.7f, 0.4f)
            for (i in 0 until f.capacity) {
                assertFalse(f.x[i].isNaN() || f.y[i].isNaN() || f.vx[i].isNaN() || f.vy[i].isNaN())
                assertTrue(f.age(i) in 0f..1f)
            }
        }
    }

    @Test fun resetClearsEverything() {
        val f = run(ParticleField.Mode.PARTICLE, 1, 100, 0.9f)
        f.reset()
        assertEquals(0, f.aliveCount())
    }
}
