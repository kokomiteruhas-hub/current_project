package com.localify.app.domain.playback

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.sin
import kotlin.random.Random

/**
 * Kesetaraan dengan prototipe: sinyal audio sintetis (kick, bass, snare, hat, vokal, pad; sama dengan contoh di prototipe) dilewatkan
 * lewat jalur sebenarnya (FFT [SpectrumAnalyzer] lalu [MusicalMotionEngine]) dan statistik tinggi batang dibandingkan dengan yang
 * dihasilkan model prototipe. Ini bukti pada sinyal sintetis, bukan pada musik nyata.
 */
class PipelineFidelityTest {
    private val sr = 44_100
    private class Scn(val bpm: Float, val k: Float, val b: Float, val v: Float, val h: Float, val p: Float)
    private val scenarios = mapOf(
        "bass" to Scn(124f, 1.2f, 1f, .3f, .3f, .1f),
        "vocal" to Scn(96f, .4f, .4f, 1.2f, .3f, .2f),
        "treble" to Scn(132f, .3f, .2f, .4f, 1.3f, .2f),
        "ambient" to Scn(68f, .25f, .5f, .5f, .1f, 1f),
        "edm" to Scn(128f, 1.1f, .9f, .7f, .9f, .6f)
    )

    private fun synth(name: String, seconds: Float): FloatArray {
        val sc = scenarios.getValue(name)
        val n = (sr * seconds).toInt()
        val out = FloatArray(n)
        val beat = 60f / sc.bpm
        val rnd = Random(7)
        var kickPhase = 0.0
        var prevNoise = 0f
        for (i in 0 until n) {
            val t = i / sr.toFloat()
            val bt = t % beat
            val bi = floor(t / beat).toInt()
            var s = 0f
            val kickEnv = exp(-bt / 0.09f) * (if (name == "ambient") (if (bi % 4 == 0) 1f else 0f) else 1f)
            kickPhase += 2.0 * PI * (42f + 88f * exp(-bt / 0.03f)) / sr
            s += sc.k * 0.8f * kickEnv * sin(kickPhase).toFloat()
            val f = floatArrayOf(55f, 55f, 65.4f, 73.4f)[bi % 4] * 2f
            val saw = 2f * ((f * t) % 1f) - 1f
            s += sc.b * 0.12f * (0.55f + 0.45f * exp(-bt / 0.35f)) * saw
            val noise = rnd.nextFloat() * 2f - 1f
            val hp = noise - prevNoise; prevNoise = noise
            if (bi % 2 == 1 && sc.k > 0.35f) s += 0.2f * exp(-bt / 0.12f) * hp
            val e8 = t % (beat / 2f)
            s += 0.1f * sc.h * exp(-e8 / 0.035f) * hp
            val fv = 40f * Math.pow(300.0, (17.0 + 5.0 * sin(0.9 * t)) / 40.0).toFloat()
            val vg = 0.5f + 0.5f * sin(1.7f * t + 1f)
            val ph = 2.0 * PI * fv * t
            s += sc.v * vg * 0.09f * (sin(ph).toFloat() + 0.4f * sin(2 * ph).toFloat() + 0.2f * sin(3 * ph).toFloat())
            val duck = if (name == "edm") minOf(1f, 0.35f + bt / (beat * 0.6f)) else 1f
            for (fr in floatArrayOf(261.6f, 329.6f, 392f)) s += sc.p * duck * 0.03f * sin(2.0 * PI * fr * t).toFloat()
            out[i] = s.coerceIn(-1f, 1f)
        }
        return out
    }

    private fun stats(name: String, variant: BarsVariant = BarsVariant.FLOWING, span: Float = 0.34f, gamma: Float = 1.3f, floor: Float = 0.45f): Map<String, Pair<Float, Float>> {
        val pcm = synth(name, 12f)
        val analyzer = SpectrumAnalyzer(sr, 40)
        val engine = MusicalMotionEngine(40, variant, span = span, gamma = gamma, floor = floor)
        val raw = FloatArray(40)
        val win = FloatArray(1024)
        val acc = mapOf("low" to ArrayList<Float>(), "mid" to ArrayList<Float>(), "high" to ArrayList<Float>())
        val frames = 12 * 30
        for (f in 0 until frames) {
            val end = ((f / 30f) * sr).toInt().coerceIn(1024, pcm.size)
            System.arraycopy(pcm, end - 1024, win, 0, 1024)
            analyzer.analyze(win, raw)
            engine.step(raw, 1f / 30f)
            if (f > 60) {
                acc.getValue("low").add(engine.shaped.slice(0 until 8).average().toFloat())
                acc.getValue("mid").add(engine.shaped.slice(8 until 24).average().toFloat())
                acc.getValue("high").add(engine.shaped.slice(24 until 40).average().toFloat())
            }
        }
        return acc.mapValues { (_, l) ->
            val m = l.average().toFloat()
            m to kotlin.math.sqrt(l.map { (it - m) * (it - m) }.average()).toFloat()
        }
    }

    @Test fun report_and_sanity() {
        val sb = StringBuilder()
        for (name in scenarios.keys) {
            val s = stats(name)
            sb.append(name.padEnd(8)).append(s.entries.joinToString("  ") { "${it.key} %.2f±%.2f".format(it.value.first, it.value.second) }).append('\n')
        }
        File("build/pipeline_stats.txt").writeText(sb.toString())
        // Kewajaran: bass kuat -> bass dominan; treble kuat -> nada tinggi lebih hidup dari saat bass kuat; vokal -> tengah dominan.
        val bass = stats("bass"); val treble = stats("treble"); val vocal = stats("vocal")
        assertTrue(bass.getValue("low").first > bass.getValue("high").first)
        assertTrue(treble.getValue("high").first > bass.getValue("high").first)
        assertTrue(vocal.getValue("mid").first > vocal.getValue("low").first)
        // Tidak jenuh dan tidak mati.
        for (name in scenarios.keys) {
            val s = stats(name)
            for ((_, v) in s) assertTrue("$name rata-rata ${v.first}", v.first in 0.03f..0.8f)
        }
    }
}
