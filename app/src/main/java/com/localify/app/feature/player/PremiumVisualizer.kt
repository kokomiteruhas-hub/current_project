package com.localify.app.feature.player

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.localify.app.domain.playback.AuroraColors
import com.localify.app.domain.playback.BandHistory
import com.localify.app.domain.playback.ParticleField
import com.localify.app.domain.playback.VisualizerStyle
import com.localify.app.domain.playback.VizMath
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Sprite cahaya lembut (satu bitmap putih 64x64 dengan pudar radial, ~16 KB, dibuat sekali). Dipakai untuk pendar tanpa blur/shader per bingkai:
 * [drawImage] hanya menskalakan dan mewarnai (ColorFilter yang di-cache), jadi tidak ada alokasi brush per partikel.
 */
internal object GlowSprite {
    const val SIZE = 64
    val image: ImageBitmap by lazy {
        val bmp = android.graphics.Bitmap.createBitmap(SIZE, SIZE, android.graphics.Bitmap.Config.ARGB_8888)
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        paint.shader = android.graphics.RadialGradient(
            SIZE / 2f, SIZE / 2f, SIZE / 2f,
            intArrayOf(0xFFFFFFFF.toInt(), 0x99FFFFFF.toInt(), 0x2EFFFFFF, 0x00FFFFFF), floatArrayOf(0f, 0.22f, 0.58f, 1f), android.graphics.Shader.TileMode.CLAMP
        )
        android.graphics.Canvas(bmp).drawCircle(SIZE / 2f, SIZE / 2f, SIZE / 2f, paint)
        bmp.asImageBitmap()
    }
}

private const val N = 40
private const val TAU = (2.0 * PI).toFloat()

/**
 * Renderer 15 gaya visualizer tambahan. Satu instance per [VisualizerOverlay]; semua objek (path, brush, filter, medan partikel, riwayat) dibuat sekali dan dipakai ulang,
 * brush/filter hanya dibangun ulang bila ukuran atau warna berubah. Data masukan = 40 pita dari mesin gerak yang sama dengan gaya lama (tanpa jalur audio baru).
 * Kualitas: [glow] false (mode hemat / Battery Saver) = efek pendar dilewati dan jumlah elemen dikurangi.
 */
internal class PremiumViz {
    // ---- keadaan per bingkai ----
    private var lastTick = -1L
    private var lastT = 0f
    private var currentStyle: VisualizerStyle? = null
    private var bass = 0f; private var mid = 0f; private var treb = 0f; private var beat = 0f; private var loud = 0f
    private var phase = 0f; private var rot = 0f; private var zoff = 0f
    private val field = ParticleField(96, 11)
    private val history = BandHistory(6, N)
    private var historyTick = 0
    private val path = Path(); private val path2 = Path()
    private val stars = FloatArray(STARS * 4)
    private val traces = Array(4) { FloatArray(TRACE) }
    private var traceHead = 0
    private val phases = FloatArray(8)
    private val e5 = FloatArray(5)
    private val ptX = FloatArray(96); private val ptY = FloatArray(96)
    private val tunnelStrokes = Array(4) { Stroke(1f) }
    private var stFlowA = Stroke(1f); private var stFlowB = Stroke(1f); private var stFlowC = Stroke(1f)

    // ---- parameter bingkai (diisi di draw) ----
    private lateinit var bars: FloatArray; private lateinit var trail: FloatArray; private lateinit var peaks: FloatArray
    private var gain = 1f; private var op = 1f; private var glow = true; private var t = 0f
    private var w = 0f; private var h = 0f; private var s = 1f; private var m = 0f

    // ---- cache warna/brush ----
    private var cColors: AuroraColors? = null; private var cW = -1f; private var cH = -1f
    private var lowC = Color.White; private var midC = Color.White; private var highC = Color.White; private var peakC = Color.White
    private var tLow: ColorFilter = ColorFilter.tint(Color.White); private var tMid = tLow; private var tHigh = tLow; private var tPeak = tLow
    private var barBrush: Brush = Brush.verticalGradient(listOf(Color.White, Color.White))
    private var mirrorBrush = barBrush; private var horizBrush = barBrush; private var fadeBrush = barBrush; private var waveBrush = barBrush; private var baseGlowBrush = barBrush
    private var strokeScale = -1f
    private var st1 = Stroke(1f); private var st2 = Stroke(2f); private var st3 = Stroke(4f); private var st4 = Stroke(8f)

    init {
        // Bintang galaksi deterministik (sudut dasar, jari-jari 0..1, ukuran, fase kedip).
        val r = Random(7)
        for (i in 0 until STARS) {
            val rad = sqrt(r.nextFloat()) * 0.97f
            val arm = i % 2
            stars[i * 4] = arm * PI.toFloat() + rad * 5.4f + (r.nextFloat() - 0.5f) * 0.55f
            stars[i * 4 + 1] = rad
            stars[i * 4 + 2] = r.nextFloat()
            stars[i * 4 + 3] = r.nextFloat() * TAU
        }
    }

    fun reset() {
        lastTick = -1L; bass = 0f; mid = 0f; treb = 0f; beat = 0f; loud = 0f
        field.reset(); history.clear(); for (tr in traces) tr.fill(0f); phases.fill(0f)
    }

    // =====================================================================
    // Masuk: dipanggil dari lambda gambar tiap bingkai.
    // =====================================================================
    fun draw(
        scope: DrawScope, style: VisualizerStyle, bars: FloatArray, trail: FloatArray, peaks: FloatArray, impact: Float, gain: Float,
        timeS: Float, ac: AuroraColors, opacity: Float, glow: Boolean, tick: Long
    ) {
        if (currentStyle != style) { currentStyle = style; field.reset(); history.clear(); for (tr in traces) tr.fill(0f); lastTick = -1L }
        this.bars = bars; this.trail = trail; this.peaks = peaks; this.gain = gain; this.op = opacity; this.glow = glow; this.t = timeS
        w = scope.size.width; h = scope.size.height; m = min(w, h); s = max(0.5f, w / 600f)
        if (w < 8f || h < 8f) return
        update(ac)
        if (tick != lastTick) { advance(style, impact, timeS, tick); lastTick = tick }
        with(scope) {
            when (style) {
                VisualizerStyle.SPECTRUM -> drawSpectrum()
                VisualizerStyle.MIRROR_SPECTRUM -> drawMirror()
                VisualizerStyle.SPECTRUM_3D -> draw3d()
                VisualizerStyle.LED -> drawLed()
                VisualizerStyle.LINE_SPECTRUM -> drawLine()
                VisualizerStyle.RADIAL -> drawRadial()
                VisualizerStyle.PARTICLE -> drawParticle()
                VisualizerStyle.LIQUID -> drawLiquid()
                VisualizerStyle.PLASMA -> drawPlasma()
                VisualizerStyle.GEOMETRIC -> drawGeometric()
                VisualizerStyle.TUNNEL -> drawTunnel()
                VisualizerStyle.OSCILLOSCOPE -> drawScope()
                VisualizerStyle.GRADIENT_FLOW -> drawFlow()
                VisualizerStyle.FIRE -> drawFire()
                VisualizerStyle.SMOKE -> drawSmoke()
                VisualizerStyle.GALAXY -> drawGalaxy()
                else -> Unit
            }
        }
    }

    // =====================================================================
    // Pembaruan keadaan (sekali per bingkai analisis)
    // =====================================================================
    private fun lv(i: Int): Float = (bars[i.coerceIn(0, N - 1)] * gain).coerceIn(0f, 1f)
    private fun lvPeak(i: Int): Float = (peaks[i.coerceIn(0, N - 1)] * gain).coerceIn(0f, 1f)
    private fun lvTrail(i: Int): Float = (trail[i.coerceIn(0, N - 1)] * gain).coerceIn(0f, 1f)
    private fun at(p: Float): Float = lv(VizMath.bandAt(p, N))

    private fun advance(style: VisualizerStyle, impact: Float, timeS: Float, tick: Long) {
        val dt = if (lastTick < 0L) 0.033f else (timeS - lastT).coerceIn(0.01f, 0.1f)
        lastT = timeS
        val b = VizMath.energy(bars, 0, 10) * gain; val mi = VizMath.energy(bars, 10, 25) * gain; val tr = VizMath.energy(bars, 25, N) * gain
        bass = VizMath.follow(bass, b.coerceIn(0f, 1f), dt, 0.05f, 0.20f)
        mid = VizMath.follow(mid, mi.coerceIn(0f, 1f), dt, 0.06f, 0.22f)
        treb = VizMath.follow(treb, tr.coerceIn(0f, 1f), dt, 0.04f, 0.16f)
        beat = VizMath.follow(beat, impact.coerceIn(0f, 1f), dt, 0.03f, 0.18f)
        loud = (bass * 0.5f + mid * 0.35f + treb * 0.15f).coerceIn(0f, 1f)
        phase += dt * (0.5f + 1.6f * loud)
        rot += dt * (0.12f + 0.9f * loud + 0.8f * beat)
        when (style) {
            VisualizerStyle.SPECTRUM_3D -> { if (tick % 3L == 0L) history.push(bars) }
            VisualizerStyle.PARTICLE -> field.step(dt, ParticleField.Mode.PARTICLE, bass, mid, treb, beat, if (glow) 80 else 36)
            VisualizerStyle.SMOKE -> field.step(dt, ParticleField.Mode.SMOKE, bass, mid, treb, beat, if (glow) 30 else 14)
            VisualizerStyle.FIRE -> field.step(dt, ParticleField.Mode.EMBER, bass, mid, treb, beat, if (glow) 36 else 0)
            VisualizerStyle.TUNNEL -> zoff = (zoff + dt * (0.06f + 0.34f * loud + 0.35f * beat)) % 1f
            VisualizerStyle.OSCILLOSCOPE -> advanceScope(dt)
            else -> Unit
        }
    }

    private fun advanceScope(dt: Float) {
        for (k in 0 until 8) phases[k] = (phases[k] + dt * (2.2f + k * 1.9f)) % TAU
        traceHead = (traceHead + 1) % traces.size
        val tr = traces[traceHead]
        var total = 0f
        for (k in 0 until 8) total += lv(k * 5 + 1)
        val norm = if (total > 0.02f) 1f / max(1.2f, total * 0.55f) else 0f
        for (i in 0 until TRACE) {
            val x = i / (TRACE - 1f)
            var v = 0f
            for (k in 0 until 8) v += lv(k * 5 + 1) * sin(TAU * (k + 1) * x * 0.9f + phases[k])
            tr[i] = kotlin.math.tanh(v * norm * 1.3f) * sqrt(sin(PI.toFloat() * x).coerceAtLeast(0f)) // pemotongan lunak: puncak membulat, tidak rata
        }
    }

    // =====================================================================
    // Cache warna dan brush
    // =====================================================================
    private fun update(ac: AuroraColors) {
        if (strokeScale != s) {
            strokeScale = s
            val rc = StrokeCap.Round; val rj = StrokeJoin.Round
            st1 = Stroke(1.4f * s, cap = rc, join = rj); st2 = Stroke(2.6f * s, cap = rc, join = rj)
            st3 = Stroke(5.5f * s, cap = rc, join = rj); st4 = Stroke(10f * s, cap = rc, join = rj)
            for (i in 0 until 4) tunnelStrokes[i] = Stroke((0.8f + 0.95f * i) * s, cap = rc, join = rj)
        }
        if (cColors == ac && cW == w && cH == h) return
        val recolor = cColors != ac
        cColors = ac; cW = w; cH = h
        if (recolor) {
            lowC = Color(ac.low.r, ac.low.g, ac.low.b); highC = Color(ac.high.r, ac.high.g, ac.high.b)
            midC = lerp(lowC, highC, 0.5f); peakC = lerp(highC, Color.White, 0.65f)
            tLow = ColorFilter.tint(lowC); tMid = ColorFilter.tint(midC); tHigh = ColorFilter.tint(highC); tPeak = ColorFilter.tint(peakC)
        }
        val hh = max(1f, h); val ww = max(1f, w)
        stFlowA = Stroke(hh * 0.20f, cap = StrokeCap.Round, join = StrokeJoin.Round); stFlowB = Stroke(hh * 0.11f, cap = StrokeCap.Round, join = StrokeJoin.Round); stFlowC = Stroke(hh * 0.045f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        barBrush = Brush.verticalGradient(listOf(highC, midC, lowC), startY = 0f, endY = hh)
        mirrorBrush = Brush.verticalGradient(listOf(highC, midC, lowC, midC, highC), startY = 0f, endY = hh)
        horizBrush = Brush.horizontalGradient(listOf(lowC, midC, highC), startX = 0f, endX = ww)
        fadeBrush = Brush.verticalGradient(listOf(highC.copy(alpha = 0.26f), lowC.copy(alpha = 0.02f)), startY = 0f, endY = hh)
        waveBrush = Brush.verticalGradient(listOf(midC.copy(alpha = 0.6f), lowC.copy(alpha = 0.28f)), startY = hh * 0.5f, endY = hh)
        baseGlowBrush = Brush.verticalGradient(listOf(Color.Transparent, lowC.copy(alpha = 0.45f)), startY = hh * 0.72f, endY = hh)
    }

    private fun DrawScope.sprite(tint: ColorFilter, cx: Float, cy: Float, radius: Float, alpha: Float, blend: BlendMode = BlendMode.SrcOver) {
        if (radius < 0.8f || alpha <= 0.004f) return
        val d = (radius * 2f).toInt().coerceAtLeast(1)
        drawImage(
            GlowSprite.image, IntOffset.Zero, IntSize(GlowSprite.SIZE, GlowSprite.SIZE), IntOffset((cx - radius).toInt(), (cy - radius).toInt()), IntSize(d, d),
            alpha = alpha.coerceIn(0f, 1f), colorFilter = tint, blendMode = blend
        )
    }

    /** Kurva tertutup mulus lewat titik-titik di ptX/ptY (titik tengah sebagai simpul, titik asli sebagai kontrol): tanpa sudut patah. */
    private fun smoothClosed(n: Int) {
        path.rewind()
        path.moveTo((ptX[n - 1] + ptX[0]) / 2f, (ptY[n - 1] + ptY[0]) / 2f)
        for (i in 0 until n) { val j = (i + 1) % n; path.quadraticBezierTo(ptX[i], ptY[i], (ptX[i] + ptX[j]) / 2f, (ptY[i] + ptY[j]) / 2f) }
        path.close()
    }

    /** Kurva terbuka mulus lewat ptX/ptY. */
    private fun smoothOpen(n: Int) {
        path.rewind(); path.moveTo(ptX[0], ptY[0])
        for (i in 1 until n - 1) path.quadraticBezierTo(ptX[i], ptY[i], (ptX[i] + ptX[i + 1]) / 2f, (ptY[i] + ptY[i + 1]) / 2f)
        path.lineTo(ptX[n - 1], ptY[n - 1])
    }

    private fun pick(i: Int): ColorFilter = when (i % 3) { 0 -> tLow; 1 -> tMid; else -> tHigh }

    // =====================================================================
    // 6. Spectrum: 32 batang gradasi tiga warna, jejak lembut, tutup puncak, dan garis dasar bercahaya.
    // =====================================================================
    private fun DrawScope.drawSpectrum() {
        val n = 32; val slot = w / n; val bw = slot * 0.64f; val x0 = (slot - bw) / 2f
        val base = h * 0.93f; val maxH = h * 0.86f; val r = CornerRadius(bw * 0.36f)
        if (glow) drawRect(baseGlowBrush, Offset(0f, h * 0.72f), Size(w, h * 0.28f), alpha = (0.35f + 0.5f * beat) * op)
        for (i in 0 until n) {
            val b = i * (N - 1) / (n - 1)
            val v = lv(b); val bh = max(bw * 0.5f, v * maxH); val x = i * slot + x0
            val th = lvTrail(b) * maxH
            if (th > bh) drawRoundRect(lowC.copy(alpha = 0.16f), Offset(x, base - th), Size(bw, th), r, alpha = op)
            drawRoundRect(barBrush, Offset(x, base - bh), Size(bw, bh), r, alpha = op)
            if (v > 0.06f) drawRect(Color.White.copy(alpha = 0.10f + 0.12f * v), Offset(x + bw * 0.12f, base - bh + bw * 0.3f), Size(bw * 0.16f, max(0f, bh - bw * 0.5f)), alpha = op)
            if (lvPeak(b) > 0.05f) {
                val pk = max(bh, lvPeak(b) * maxH) + bw * 0.45f
                drawRoundRect(peakC, Offset(x, base - pk), Size(bw, max(1.5f, bw * 0.16f)), CornerRadius(bw * 0.08f), alpha = op * 0.9f)
            }
        }
        drawRect(horizBrush, Offset(0f, base + 2f * s), Size(w, 1.5f * s), alpha = 0.5f * op)
    }

    // =====================================================================
    // 7. Mirror Spectrum: simetris atas-bawah dengan pantulan lebih redup dan garis tengah bercahaya.
    // =====================================================================
    private fun DrawScope.drawMirror() {
        val n = 36; val slot = w / n; val bw = slot * 0.6f; val x0 = (slot - bw) / 2f
        val cy = h / 2f; val half = h * 0.46f; val r = CornerRadius(bw * 0.5f)
        if (glow) drawRect(lowC.copy(alpha = 0.05f + 0.10f * beat), Offset(0f, cy - 5f * s), Size(w, 10f * s), alpha = op)
        for (i in 0 until n) {
            val v = lv(i * (N - 1) / (n - 1)); val bh = max(bw * 0.5f, v * half); val x = i * slot + x0
            drawRoundRect(mirrorBrush, Offset(x, cy - bh - s), Size(bw, bh), r, alpha = op)
            drawRoundRect(mirrorBrush, Offset(x, cy + s), Size(bw, bh * 0.82f), r, alpha = op * 0.5f)
        }
        drawRect(horizBrush, Offset(0f, cy - 0.6f * s), Size(w, 1.2f * s), alpha = 0.7f * op)
    }

    // =====================================================================
    // 8. 3D Spectrum: lapisan riwayat berperspektif (area lembut di belakang) dan balok 3D di depan.
    // =====================================================================
    private fun DrawScope.draw3d() {
        val cx = w / 2f
        val layers = if (glow) 6 else 4
        // Belakang -> depan; lapisan 0 = depan (balok 3D).
        for (k in layers - 1 downTo 1) {
            val src = history.get(k); val sc = 1f - 0.085f * k
            val base = h * (0.90f - 0.075f * k); val amp = h * 0.55f * (1f - 0.09f * k)
            path.rewind()
            val n = 20
            for (i in 0..n) {
                val b = (i * (N - 1) / n.toFloat()).toInt().coerceIn(0, N - 1)
                val px = cx + (i / n.toFloat() - 0.5f) * w * 0.92f * sc
                val py = base - (src[b] * gain).coerceIn(0f, 1f) * amp
                if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }
            val xr = cx + 0.46f * w * sc; val xl = cx - 0.46f * w * sc
            path.lineTo(xr, base + 2f * s); path.lineTo(xl, base + 2f * s); path.close()
            val col = lerp(highC, lowC, k / layers.toFloat())
            drawPath(path, col.copy(alpha = 0.05f + 0.035f * (layers - k)), alpha = op)
            drawPath(path, col.copy(alpha = 0.22f + 0.04f * (layers - k)), alpha = op, style = st1)
        }
        val n = 24; val slot = w * 0.92f / n; val bw = slot * 0.62f; val x0 = (w - n * slot) / 2f
        val base = h * 0.92f; val maxH = h * 0.66f; val dx = bw * 0.34f; val dy = bw * 0.30f
        for (i in 0 until n) {
            val v = lv(i * (N - 1) / (n - 1)); val bh = max(bw * 0.4f, v * maxH); val x = x0 + i * slot + (slot - bw) / 2f
            drawRect(barBrush, Offset(x, base - bh), Size(bw, bh), alpha = op)
            path2.rewind(); path2.moveTo(x, base - bh); path2.lineTo(x + dx, base - bh - dy); path2.lineTo(x + bw + dx, base - bh - dy); path2.lineTo(x + bw, base - bh); path2.close()
            drawPath(path2, peakC, alpha = op * 0.85f)
            path2.rewind(); path2.moveTo(x + bw, base - bh); path2.lineTo(x + bw + dx, base - bh - dy); path2.lineTo(x + bw + dx, base - dy); path2.lineTo(x + bw, base); path2.close()
            drawPath(path2, lowC.copy(alpha = 0.55f), alpha = op)
        }
        drawRect(horizBrush, Offset(x0, base), Size(n * slot + dx, 1.5f * s), alpha = 0.5f * op)
    }

    // =====================================================================
    // 9. LED Equalizer: kolom segmen LED bergradasi, segmen puncak, dan pendar segmen teratas.
    // =====================================================================
    private fun DrawScope.drawLed() {
        val cols = if (glow) 24 else 16
        // Jumlah baris menyesuaikan tinggi area (pita atau dok Video yang pendek): segmen tidak lebih kecil dari ~4,5 dp.
        val rows = min(if (glow) 14 else 10, (h * 0.94f / (4.5f * density)).toInt()).coerceAtLeast(3)
        val slotW = w / cols; val segW = slotW * 0.72f; val rowH = h * 0.94f / rows; val segH = rowH * 0.72f
        val r = CornerRadius(segH * 0.3f)
        for (c in 0 until cols) {
            val b = c * (N - 1) / (cols - 1)
            val lit = VizMath.litSegments(lv(b), rows); val pk = VizMath.litSegments(lvPeak(b), rows)
            val x = c * slotW + (slotW - segW) / 2f
            for (rr in 0 until rows) {
                val y = h - (rr + 1) * rowH + (rowH - segH) / 2f
                val tt = rr / (rows - 1f)
                val col = lerp(lowC, highC, tt)
                when {
                    rr < lit -> drawRoundRect(if (rr >= lit - 1 && lit >= rows - 2) peakC else col, Offset(x, y), Size(segW, segH), r, alpha = op * (0.82f + 0.18f * tt))
                    rr == pk - 1 && pk > lit -> drawRoundRect(peakC, Offset(x, y), Size(segW, segH), r, alpha = op * 0.7f)
                    else -> drawRoundRect(col, Offset(x, y), Size(segW, segH), r, alpha = op * 0.07f)
                }
            }
            if (glow && lit > 0) sprite(pick(lit), x + segW / 2f, h - lit * rowH + rowH / 2f, segW * 1.6f, 0.30f * op)
        }
    }

    // =====================================================================
    // 10. Line Spectrum: satu kurva halus bergradasi dengan pendar berlapis, isi tipis, dan titik puncak.
    // =====================================================================
    private fun DrawScope.drawLine() {
        val pts = 64; val base = h * 0.88f; val amp = h * 0.80f
        path.rewind()
        var px0 = 0f; var py0 = 0f; var maxI = 0; var maxV = -1f
        for (i in 0 until pts) {
            val pos = i / (pts - 1f) * (N - 1)
            val i0 = pos.toInt().coerceIn(0, N - 2); val f = pos - i0
            val v = ((bars[i0] * (1f - f) + bars[i0 + 1] * f) * gain).coerceIn(0f, 1f)
            val px = i / (pts - 1f) * w; val py = base - v * amp
            if (v > maxV) { maxV = v; maxI = i }
            if (i == 0) path.moveTo(px, py) else path.quadraticBezierTo(px0, py0, (px0 + px) / 2f, (py0 + py) / 2f)
            px0 = px; py0 = py
        }
        path.lineTo(px0, py0)
        if (glow) { drawPath(path, horizBrush, alpha = 0.08f * op, style = st4); drawPath(path, horizBrush, alpha = 0.16f * op, style = st3) }
        drawPath(path, horizBrush, alpha = 0.95f * op, style = st1)
        path.lineTo(w, base); path.lineTo(0f, base); path.close()
        drawPath(path, fadeBrush, alpha = op)
        if (glow && maxV > 0.08f) sprite(tPeak, maxI / (pts - 1f) * w, base - maxV * amp, 9f * s, 0.8f * op)
    }

    // =====================================================================
    // 11. Radial Spectrum: kelopak melingkar mulus (bukan garis), cincin dalam, jari-jari tipis, titik puncak, dan gelombang kejut saat dentuman.
    // =====================================================================
    private fun DrawScope.drawRadial() {
        val cx = w / 2f; val cy = h / 2f
        val r0 = m * (0.25f + 0.025f * beat); val len = m * 0.25f; val count = if (glow) 72 else 48
        path.rewind()
        var fx = 0f; var fy = 0f; var px0 = 0f; var py0 = 0f
        for (i in 0..count) {
            val ii = i % count
            val a = ii.toFloat() / count * TAU - PI.toFloat() / 2f
            val k = if (ii < count / 2) ii / (count / 2f) else (count - ii) / (count / 2f)
            val v = lv((k * (N - 1)).toInt())
            val rr = r0 + max(0.02f, v) * len
            val px = cx + cos(a) * rr; val py = cy + sin(a) * rr
            if (i == 0) { path.moveTo(px, py); fx = px; fy = py } else path.quadraticBezierTo(px0, py0, (px0 + px) / 2f, (py0 + py) / 2f)
            px0 = px; py0 = py
            if (i % 3 == 0 && i < count) {
                val ca = cos(a); val sa = sin(a)
                drawLine(lerp(lowC, highC, v).copy(alpha = 0.28f), Offset(cx + ca * r0, cy + sa * r0), Offset(px, py), strokeWidth = 1f * s, alpha = op)
                if (v > 0.2f) drawCircle(peakC, 1.7f * s, Offset(cx + ca * (r0 + max(v, lvPeak((k * (N - 1)).toInt())) * len + 4f * s), cy + sa * (r0 + max(v, lvPeak((k * (N - 1)).toInt())) * len + 4f * s)), alpha = op * 0.85f)
            }
        }
        path.lineTo(fx, fy); path.close()
        drawPath(path, midC.copy(alpha = 0.16f), alpha = op)
        if (glow) drawPath(path, highC, alpha = 0.13f * op, style = st3)
        drawPath(path, highC, alpha = 0.95f * op, style = st1)
        drawCircle(lowC.copy(alpha = 0.5f), r0 - 5f * s, Offset(cx, cy), alpha = op, style = st1)
        if (beat > 0.04f) drawCircle(highC.copy(alpha = 0.5f * beat), r0 * (1.15f + 0.35f * (1f - beat)), Offset(cx, cy), alpha = op, style = st1)
        if (glow) sprite(tLow, cx, cy, r0 * (0.9f + 0.4f * bass), 0.25f * op)
    }

    // =====================================================================
    // 12. Particle: partikel bercahaya terpancar dari pusat; kecepatan dari bass, putaran dari mid, ukuran dari treble.
    // =====================================================================
    private fun DrawScope.drawParticle() {
        sprite(tLow, w / 2f, h / 2f, m * (0.12f + 0.12f * bass + 0.05f * beat), (0.16f + 0.22f * bass) * op)
        for (i in 0 until field.capacity) {
            if (field.life[i] <= 0f) continue
            val age = field.age(i); val fade = (1f - age) * min(1f, age * 8f + 0.2f)
            val px = field.x[i] * w; val py = field.y[i] * h
            val r = (2.6f + 3.6f * field.size[i]) * s * (0.7f + 0.9f * treb + 0.4f * beat)
            if (glow) sprite(pick(field.hue[i]), px, py, r * 3.2f, 0.45f * fade * op, BlendMode.Plus)
            drawCircle(if (field.hue[i] == 2) peakC else highC, r * 0.55f, Offset(px, py), alpha = op * fade * 0.95f)
        }
    }

    // =====================================================================
    // 13. Liquid: gumpalan cair lembut bergerak (Lissajous) yang menyatu secara aditif, dan permukaan gelombang cair di bawahnya.
    // =====================================================================
    private fun DrawScope.drawLiquid() {
        val cx = w / 2f; val cy = h * 0.46f
        val e = e5; e[0] = bass; e[1] = bass; e[2] = mid; e[3] = mid; e[4] = treb
        for (i in 0 until 5) {
            val bx = cx + sin(phase * (0.55f + 0.17f * i) + i * 1.9f) * w * 0.27f
            val by = cy + cos(phase * (0.43f + 0.13f * i) + i * 2.3f) * h * 0.20f
            val r = m * (0.17f + 0.22f * e[i] + 0.05f * beat)
            sprite(when (i) { 0, 1 -> tLow; 2 -> tMid; 3 -> tHigh; else -> tPeak }, bx, by, r * 1.6f, 0.60f * op, BlendMode.Plus)
        }
        for (layer in 0..1) {
            val ee = if (layer == 0) bass else mid
            path.rewind(); path.moveTo(0f, h)
            var x = 0f; val dx = (if (glow) 8f else 14f) * s
            while (x <= w) {
                val y = h * (0.80f - 0.20f * ee - 0.04f * layer) + sin(x / w * (4f + 2f * layer) + phase * (1.4f + 0.5f * layer)) * h * 0.05f * (0.4f + ee) + sin(x / w * 11f - phase * 2f) * h * 0.012f * (0.3f + treb)
                path.lineTo(x, y); x += dx
            }
            path.lineTo(w, h); path.close()
            drawPath(path, waveBrush, alpha = op * (if (layer == 0) 1f else 0.55f))
        }
    }

    // =====================================================================
    // 14. Plasma: bola energi berlapis dengan sulur listrik yang bergetar mengikuti pita dan cincin gelombang.
    // =====================================================================
    private fun DrawScope.drawPlasma() {
        val cx = w / 2f; val cy = h / 2f
        val rr = m * (0.13f + 0.12f * bass + 0.06f * beat)
        sprite(tHigh, cx, cy, rr * 3.4f, 0.22f * op, BlendMode.Plus)
        sprite(tMid, cx, cy, rr * 2.1f, 0.5f * op, BlendMode.Plus)
        val tendrils = if (glow) 10 else 6
        for (i in 0 until tendrils) {
            val a = i.toFloat() / tendrils * TAU + rot
            val v = lv((i * 4) % N)
            val len = m * (0.12f + 0.32f * v)
            val ca = cos(a); val sa = sin(a)
            val jitter = sin(t * 4.5f + i * 2.1f) * len * 0.35f * (0.3f + mid)
            val sx = cx + ca * rr * 0.7f; val sy = cy + sa * rr * 0.7f
            val ex = cx + ca * (rr * 0.7f + len); val ey = cy + sa * (rr * 0.7f + len)
            path.rewind(); path.moveTo(sx, sy)
            path.quadraticBezierTo((sx + ex) / 2f - sa * jitter, (sy + ey) / 2f + ca * jitter, ex, ey)
            if (glow) drawPath(path, highC, alpha = 0.12f * op * (0.4f + v), style = st3)
            drawPath(path, lerp(highC, peakC, v), alpha = op * (0.4f + 0.6f * v), style = st1)
            if (glow && v > 0.15f) sprite(tPeak, ex, ey, 6f * s * (0.6f + v), 0.7f * op, BlendMode.Plus)
        }
        sprite(tPeak, cx, cy, rr * 1.1f, 0.9f * op, BlendMode.Plus)
        val ring = rr * (2.4f + 0.7f * beat + 0.25f * sin(t * 2f))
        drawCircle(highC.copy(alpha = 0.18f + 0.3f * beat), ring, Offset(cx, cy), alpha = op, style = st1)
    }

    // =====================================================================
    // 15. Geometric: segi enam dan segitiga berputar bertingkat, jari-jari struktural menurut pita, segitiga inti berdenyut.
    // =====================================================================
    private fun DrawScope.drawGeometric() {
        val cx = w / 2f; val cy = h / 2f
        val e = e5; e[0] = bass; e[1] = mid; e[2] = treb
        for (k in 0 until 3) {
            val sides = if (k == 2) 3 else 6
            val rad = m * (0.15f + 0.12f * k + 0.07f * e[k])
            val ang = rot * (if (k % 2 == 0) 1f else -1.3f) + k * 0.4f
            path.rewind()
            for (j in 0..sides) {
                val a = ang + j.toFloat() / sides * TAU
                val px = cx + cos(a) * rad; val py = cy + sin(a) * rad
                if (j == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }
            path.close()
            val col = when (k) { 0 -> lowC; 1 -> midC; else -> highC }
            if (glow) drawPath(path, col, alpha = 0.13f * op, style = st3)
            drawPath(path, col, alpha = 0.95f * op, style = st1)
        }
        val spokes = 12; val outer = m * (0.15f + 0.24f + 0.07f * mid)
        for (i in 0 until spokes) {
            val a = -rot * 0.5f + i.toFloat() / spokes * TAU
            val v = lv(i * 3)
            val ca = cos(a); val sa = sin(a); val len = m * (0.05f + 0.2f * v)
            drawLine(lerp(lowC, highC, v), Offset(cx + ca * outer, cy + sa * outer), Offset(cx + ca * (outer + len), cy + sa * (outer + len)), strokeWidth = 1.8f * s, cap = StrokeCap.Round, alpha = op * (0.45f + 0.5f * v))
            drawCircle(peakC, (1.6f + 1.8f * v) * s, Offset(cx + ca * (outer + len + 3f * s), cy + sa * (outer + len + 3f * s)), alpha = op * (0.4f + 0.55f * v))
        }
        val core = m * (0.06f + 0.05f * bass + 0.04f * beat)
        path.rewind()
        for (j in 0..3) {
            val a = -PI.toFloat() / 2f + rot * 0.7f + j / 3f * TAU
            val px = cx + cos(a) * core; val py = cy + sin(a) * core
            if (j == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        path.close()
        drawPath(path, midC.copy(alpha = 0.22f + 0.3f * bass), alpha = op)
        drawPath(path, peakC, alpha = op * 0.9f, style = st1)
    }

    // =====================================================================
    // 16. Tunnel: cincin berperspektif yang mendekat (kecepatan dari irama), bergelombang menurut pita, dengan jari-jari dan cahaya pusat.
    // =====================================================================
    private fun DrawScope.drawTunnel() {
        val cx = w / 2f + sin(phase * 0.5f) * w * 0.035f; val cy = h / 2f + cos(phase * 0.4f) * h * 0.035f
        val rings = if (glow) 12 else 8; val seg = if (glow) 40 else 24
        val rx = w * 0.62f; val ry = h * 0.62f
        sprite(tLow, w / 2f, h / 2f, m * (0.18f + 0.18f * bass), 0.28f * op, BlendMode.Plus)
        // urut jauh -> dekat
        var start = 0; var minD = 2f
        for (j in 0 until rings) { val d = (j / rings.toFloat() + zoff) % 1f; if (d < minD) { minD = d; start = j } }
        for (q in 0 until rings) {
            val j = (start + q) % rings
            val d = (j / rings.toFloat() + zoff) % 1f
            val sc = d * d * 1.1f + 0.02f
            for (i in 0 until seg) {
                val a = i.toFloat() / seg * TAU
                val k = if (i < seg / 2) i / (seg / 2f) else (seg - i) / (seg / 2f)
                val wob = 1f + 0.14f * lv((k * (N - 1)).toInt()) * (0.35f + d)
                ptX[i] = cx + cos(a) * rx * sc * wob; ptY[i] = cy + sin(a) * ry * sc * wob
            }
            smoothClosed(seg)
            val col = lerp(lowC, highC, d)
            val al = (0.12f + 0.88f * d) * op
            if (glow && d > 0.5f) drawPath(path, col, alpha = 0.12f * al, style = st3)
            drawPath(path, col, alpha = al, style = tunnelStrokes[(d * 3.99f).toInt().coerceIn(0, 3)])
        }
        for (i in 0 until 8) {
            val a = i / 8f * TAU + rot * 0.1f
            drawLine(midC.copy(alpha = 0.10f), Offset(cx, cy), Offset(cx + cos(a) * rx, cy + sin(a) * ry), strokeWidth = 1f * s, alpha = op)
        }
    }

    // =====================================================================
    // 17. Oscilloscope: graticule, jejak fosfor tunggal yang halus dengan persistensi (jejak lama memudar).
    // =====================================================================
    private fun DrawScope.drawScope() {
        val cy = h / 2f; val amp = h * 0.42f
        for (i in 1 until 8) drawLine(lowC.copy(alpha = 0.09f), Offset(i * w / 8f, 0f), Offset(i * w / 8f, h), strokeWidth = 1f, alpha = op)
        for (i in 1 until 4) drawLine(lowC.copy(alpha = 0.09f), Offset(0f, i * h / 4f), Offset(w, i * h / 4f), strokeWidth = 1f, alpha = op)
        drawLine(lowC.copy(alpha = 0.22f), Offset(0f, cy), Offset(w, cy), strokeWidth = 1f, alpha = op)
        val persist = if (glow) 4 else 2
        for (age in persist - 1 downTo 0) {
            val tr = traces[((traceHead - age) % traces.size + traces.size) % traces.size]
            path.rewind()
            for (i in 0 until TRACE) {
                val px = i / (TRACE - 1f) * w; val py = cy - tr[i] * amp
                if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }
            if (age == 0) {
                if (glow) { drawPath(path, horizBrush, alpha = 0.10f * op, style = st4); drawPath(path, horizBrush, alpha = 0.22f * op, style = st3) }
                drawPath(path, horizBrush, alpha = 0.98f * op, style = st1)
            } else drawPath(path, horizBrush, alpha = op * 0.34f / (age + 0.5f), style = st1)
        }
    }

    // =====================================================================
    // 18. Gradient Flow: pita aurora lembut berlapis yang mengalir; amplitudo dari tiga kelompok frekuensi.
    // =====================================================================
    private fun DrawScope.drawFlow() {
        val ribbons = if (glow) 4 else 2
        val e = e5; e[0] = bass; e[1] = mid; e[2] = treb; e[3] = mid
        val steps = 28
        for (i in 0 until ribbons) {
            val g = e[i]
            val cyi = h * (0.25f + 0.5f * i / max(1, ribbons - 1)) + sin(phase * 0.7f + i) * h * 0.04f
            val amp = h * (0.05f + 0.15f * g)
            for (j in 0..steps) {
                ptX[j] = j / steps.toFloat() * w
                ptY[j] = cyi + sin(j / steps.toFloat() * (2.2f + 0.6f * i) * TAU + phase * (0.9f + 0.3f * i) + i * 1.3f) * amp
            }
            smoothOpen(steps + 1)
            val col = when (i) { 0 -> lowC; 1 -> midC; 2 -> highC; else -> midC }
            drawPath(path, col, alpha = (0.04f + 0.04f * g) * op, style = stFlowA)
            drawPath(path, col, alpha = (0.06f + 0.06f * g) * op, style = stFlowB)
            if (glow) drawPath(path, col, alpha = (0.10f + 0.10f * g) * op, style = stFlowC)
            drawPath(path, lerp(col, Color.White, 0.35f), alpha = (0.35f + 0.4f * g) * op, style = st1)
        }
    }

    // =====================================================================
    // 19. Fire: lidah api berlapis (bass di tengah, nada tinggi ke tepi), goyangan dan kedipan, bara naik, dan cahaya dasar.
    // =====================================================================
    private fun DrawScope.drawFire() {
        val tongues = if (glow) 18 else 12
        drawRect(baseGlowBrush, Offset(0f, 0f), Size(w, h), alpha = (0.5f + 0.5f * bass) * op)
        val half = (tongues - 1) / 2f
        for (j in 0 until tongues) {
            val d = abs(j - half) / half
            val band = (d * (N * 0.75f)).toInt()
            val v = lv(band)
            val flick = 0.84f + 0.16f * sin(t * 9f + j * 1.9f) * (0.5f + 0.5f * v)
            val hh = (h * 0.08f + v * h * 0.86f) * flick
            val cx = (j + 0.5f) / tongues * w
            val bw = w / tongues * 1.55f
            val sway = sin(t * 3f + j * 1.7f) * hh * 0.07f * (0.4f + v)
            for (layer in 0 until 4) {
                val sc = when (layer) { 0 -> 1f; 1 -> 0.72f; 2 -> 0.46f; else -> 0.22f }
                val lh = hh * sc; val lw = bw * (0.55f + 0.45f * sc)
                path.rewind()
                path.moveTo(cx - lw / 2f, h)
                path.quadraticBezierTo(cx - lw * 0.46f + sway * sc, h - lh * 0.55f, cx + sway * sc, h - lh)
                path.quadraticBezierTo(cx + lw * 0.46f + sway * sc, h - lh * 0.55f, cx + lw / 2f, h)
                path.close()
                drawPath(path, when (layer) { 0 -> lowC; 1 -> midC; 2 -> highC; else -> peakC }, alpha = op * (when (layer) { 0 -> 0.50f; 1 -> 0.60f; 2 -> 0.75f; else -> 0.9f }))
            }
        }
        if (glow) for (i in 0 until field.capacity) {
            if (field.life[i] <= 0f) continue
            val age = field.age(i)
            sprite(tPeak, field.x[i] * w, field.y[i] * h, (1.6f + 2.4f * field.size[i]) * s * (1f - 0.6f * age) * 2.4f, 0.8f * (1f - age) * op, BlendMode.Plus)
        }
    }

    // =====================================================================
    // 20. Smoke: kepulan lembut naik, membesar dan memudar; jumlah dan kecepatan dari energi musik.
    // =====================================================================
    private fun DrawScope.drawSmoke() {
        drawRect(baseGlowBrush, Offset(0f, 0f), Size(w, h), alpha = (0.25f + 0.35f * loud) * op)
        for (i in 0 until field.capacity) {
            if (field.life[i] <= 0f) continue
            val age = field.age(i)
            val r = h * (0.10f + 0.20f * age) * (0.8f + 0.5f * field.size[i])
            val a = (1f - age).let { it * it } * min(1f, age * 5f + 0.25f) * (0.26f + 0.30f * loud)
            sprite(if (field.hue[i] == 0) tLow else tMid, field.x[i] * w, field.y[i] * h, r, a * op)
        }
    }

    // =====================================================================
    // 21. Galaxy: dua lengan spiral bintang berputar diferensial, inti bercahaya berdenyut, awan nebula, dan kedipan bintang menurut treble.
    // =====================================================================
    private fun DrawScope.drawGalaxy() {
        val cx = w / 2f; val cy = h / 2f; val rx = w * 0.46f; val ry = h * 0.40f
        val count = if (glow) STARS else STARS / 2
        for (q in 0..1) {
            val a = rot * 0.55f * 0.8f + q * PI.toFloat() + 0.9f
            sprite(if (q == 0) tLow else tMid, cx + cos(a) * rx * 0.5f, cy + sin(a) * ry * 0.5f, m * (0.26f + 0.08f * mid), 0.10f * op, BlendMode.Plus)
        }
        for (i in 0 until count) {
            val rad = stars[i * 4 + 1]
            val ang = stars[i * 4] + rot * 0.55f * (1.15f - rad)
            val px = cx + cos(ang) * rad * rx; val py = cy + sin(ang) * rad * ry
            val sz = stars[i * 4 + 2]
            val tw = 0.5f + 0.5f * sin(t * (1.5f + 2.5f * sz) + stars[i * 4 + 3])
            val r = (0.8f + 1.7f * sz) * s * (1f + 0.7f * treb * tw)
            val col = when { rad < 0.22f -> peakC; rad < 0.55f -> highC; rad < 0.8f -> midC; else -> lowC }
            drawCircle(col, r, Offset(px, py), alpha = op * (0.3f + 0.7f * tw) * (1f - 0.35f * rad))
            if (glow && sz > 0.82f) sprite(if (rad < 0.55f) tHigh else tMid, px, py, r * 4f, 0.5f * tw * op, BlendMode.Plus)
        }
        val core = m * (0.13f + 0.09f * bass + 0.04f * beat)
        sprite(tMid, cx, cy, core * 2.6f, 0.30f * op, BlendMode.Plus)
        sprite(tPeak, cx, cy, core, 0.85f * op, BlendMode.Plus)
    }

    private companion object {
        const val STARS = 140
        const val TRACE = 160
    }
}
