package com.localify.app.feature.player

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localify.app.domain.playback.AuroraColors
import com.localify.app.domain.playback.AuroraPalette
import com.localify.app.domain.playback.BarsDesign
import com.localify.app.domain.playback.BarsVariant
import com.localify.app.domain.playback.CoverColors
import com.localify.app.domain.playback.CoverBands
import com.localify.app.domain.playback.ColorMode
import com.localify.app.domain.playback.LiveColor
import com.localify.app.domain.playback.CoverContrast
import com.localify.app.domain.playback.CoverTint
import com.localify.app.domain.playback.MusicalMotionEngine
import com.localify.app.domain.playback.SpectrumAnalyzer
import com.localify.app.domain.playback.VisualizerBackground
import com.localify.app.domain.playback.effectiveLowPower
import com.localify.app.domain.playback.renderProfile
import com.localify.app.domain.playback.VisualizerLayout
import com.localify.app.domain.playback.VisualizerPlayer
import com.localify.app.domain.playback.VisualizerPosition
import com.localify.app.domain.playback.VisualizerSettings
import com.localify.app.domain.playback.VisualizerSize
import com.localify.app.domain.playback.VisualizerSlot
import com.localify.app.domain.playback.VisualizerStyle
import com.localify.app.domain.playback.thumpThreshold
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

private const val BANDS = 40
private const val RING = 40      // cukup untuk tunda sampai ~1 detik
private val MIN_STRIP = 40.dp    // di bawah ini area "di luar gambar video" dianggap tidak muat

private class VizFrame(bands: Int) {
    var time = 0L
    val bars = FloatArray(bands)
    val trail = FloatArray(bands)
    val peaks = FloatArray(bands)
    var impact = 0f
}

/** Cincin bingkai berstempel waktu tanpa alokasi per bingkai: yang ditampilkan adalah bingkai dari (sekarang - tunda). */
private class FrameRing(bands: Int) {
    private val f = Array(RING) { VizFrame(bands) }
    private var head = 0
    private var size = 0

    fun push(): VizFrame {
        if (size == RING) { head = (head + 1) % RING; size-- }
        val fr = f[(head + size) % RING]
        size++
        return fr
    }

    fun pick(due: Long): VizFrame? {
        if (size == 0 || f[head].time > due) return null
        while (size > 1 && f[(head + 1) % RING].time <= due) { head = (head + 1) % RING; size-- }
        return f[head]
    }

    fun clear() { head = 0; size = 0 }
}

internal fun stripHeight(size: VisualizerSize): Dp = size.stripDp.dp

/** Tinggi wadah strip visualizer Music yang TETAP (tata letak tidak bergantung pada slider ukuran); slider hanya menskalakan gambar di dalam wadah ini. */
internal val STRIP_RESERVE: Dp = 80.dp

/**
 * Visualizer. Lapisan: Analisis audio (FFT di [SpectrumAnalyzer]) -> Musical Motion Engine ([MusicalMotionEngine]) -> Renderer (di sini).
 * Satu fondasi untuk semua pemutar dan posisi; setiap tempat di layar memanggil composable ini dengan [slot]-nya dan hanya yang cocok
 * dengan posisi terpilih yang tampil. Hanya aktif selagi diputar dan aplikasi di depan; ~30 fps; tampilan ditunda sesuai pengaturan.
 * Video: [picture] = persegi gambar video di dalam wadah ini (piksel), dipakai posisi "di luar gambar video".
 */
@Composable
fun VisualizerOverlay(
    player: VisualizerPlayer, slot: VisualizerSlot, playing: Boolean, fallbackColor: Color, artworkPath: String?,
    modifier: Modifier = Modifier, picture: Rect? = null, insetTop: Dp = 0.dp, insetBottom: Dp = 0.dp,
    lyricsStrip: Boolean = false, preview: Boolean = false, forceShow: Boolean = false, heightOverride: Dp? = null, controlsBottom: Dp = 0.dp, hudVisible: Boolean = false, windowInsets: Boolean = false, onSubtitleLift: (Float) -> Unit = {},
    viewModel: VisualizerViewModel = hiltViewModel()
) {
    val settings by viewModel.settings(player).collectAsStateWithLifecycle()
    // Mode hemat: Otomatis mengikuti Battery Saver, Manual memakai pilihan pengguna. Profil dibaca lewat State sehingga perubahannya tidak memulai ulang analisis.
    val batterySaver by viewModel.batterySaver.collectAsStateWithLifecycle()
    val lowPower = effectiveLowPower(settings.powerSource, settings.powerManualOn, batterySaver)
    val profile = renderProfile(lowPower)
    val frameMs by rememberUpdatedState(profile.frameMs)
    val perfOn = (androidx.compose.ui.platform.LocalContext.current.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
    val perf = remember { VisualizerPerf() }
    // Halaman Lirik (potret): strip khusus bagi gaya Batang; posisi "Latar layar" sudah terlihat sendiri sehingga tidak digandakan.
    val showHere = if (preview || forceShow) true else if (lyricsStrip) settings.style == VisualizerStyle.BARS && settings.position.slot(player) != VisualizerSlot.SCREEN else settings.position.slot(player) == slot
    if (settings.style == VisualizerStyle.OFF || !showHere) return
    val sample by produceState<CoverSample?>(null, artworkPath) { value = withContext(Dispatchers.IO) { loadSample(artworkPath) } }
    val tint = sample?.tint
    val bands = sample?.bands
    val backdrop = tint?.let { CoverColors.backdrop(it) }?.let { Color(it.r, it.g, it.b) } ?: Color.Black
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsState()
    val running = playing && lifecycleState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)
    DisposableEffect(running) {
        if (running) viewModel.retain()
        onDispose { if (running) viewModel.release() }
    }
    val engine = remember { MusicalMotionEngine(BANDS) }
    val ring = remember { FrameRing(BANDS) }
    val bars = remember { FloatArray(BANDS) }
    val trail = remember { FloatArray(BANDS) }
    val peaks = remember { FloatArray(BANDS) }
    val premium = remember { PremiumViz() } // gaya tambahan (15): satu instance, semua objek dipakai ulang
    val impact = remember { mutableFloatStateOf(0f) }
    val tick = remember { mutableLongStateOf(0L) }
    val timeS = remember { mutableFloatStateOf(0f) }
    val delayMs by rememberUpdatedState(settings.delayMs)
    val bassRes by rememberUpdatedState(settings.bassRes)
    val isAurora = settings.style == VisualizerStyle.BARS && settings.design == BarsDesign.AURORA
    LaunchedEffect(settings.variant, settings.design, settings.thump) {
        // Kapsul memakai profil gerak FLOWING; empat varian lama hanya untuk desain Klasik.
        engine.variant = if (settings.design == BarsDesign.AURORA) BarsVariant.FLOWING else settings.variant
        engine.thumpThreshold = thumpThreshold(settings.thump)
    }
    LaunchedEffect(running) {
        if (!running) {
            bars.fill(0f); trail.fill(0f); peaks.fill(0f); impact.floatValue = 0f; premium.reset()
            ring.clear(); engine.reset(); tick.longValue++
            return@LaunchedEffect
        }
        val raw = FloatArray(BANDS)
        var rate = viewModel.sampleRate
        var res = bassRes
        var analyzer = res.newAnalyzer(rate, BANDS)
        var samples = FloatArray(analyzer.windowSize)
        var last = 0L
        while (true) {
            androidx.compose.runtime.withFrameMillis { now ->
                if (last != 0L && now - last < frameMs) return@withFrameMillis
                val t0 = if (perfOn) System.nanoTime() else 0L
                // Batas dt mengikuti selang bingkai agar gerak tidak melambat saat update dikurangi.
                val dt = if (last == 0L) 0.033f else min(max(0.05f, frameMs * 1.5f / 1000f), (now - last) / 1000f)
                last = now
                // Uji "Resolusi bass": pilihan bisa diganti saat lagu diputar; analisis dibangun ulang tanpa menyentuh pemutar.
                if (viewModel.sampleRate != rate || bassRes != res) {
                    rate = viewModel.sampleRate; res = bassRes
                    analyzer = res.newAnalyzer(rate, BANDS)
                    if (samples.size != analyzer.windowSize) samples = FloatArray(analyzer.windowSize)
                }
                if (viewModel.snapshot(samples)) analyzer.analyze(samples, raw) else raw.fill(0f)
                engine.step(raw, dt)
                val fr = ring.push()
                fr.time = now
                engine.shaped.copyInto(fr.bars); engine.trail.copyInto(fr.trail); engine.peaks.copyInto(fr.peaks); fr.impact = engine.impact
                ring.pick(now - delayMs)?.let {
                    it.bars.copyInto(bars); it.trail.copyInto(trail); it.peaks.copyInto(peaks); impact.floatValue = it.impact
                }
                timeS.floatValue = now / 1000f
                tick.longValue++
                if (perfOn) perf.work(System.nanoTime() - t0, now, (if (lowPower) "hemat" else "normal") + " [frameMs= sumber= manual= saver=]")
            }
        }
    }

    val gain = settings.intensity.gain
    // Satu sistem warna untuk semua gaya (Palet, Dari sampul, Manual). Di atas sampul, nada disetel terhadap area sampul di belakangnya agar kontras >= 3:1.
    // Pratinjau di panel pengaturan memakai warna sampul apa adanya (tanpa penyetelan kontras karena tidak berada di atas sampul).
    val onCover = preview || (slot == VisualizerSlot.COVER && settings.position != VisualizerPosition.AROUND)
    val colorMode = ColorMode.effective(settings.colorMode, onCover)
    val region = if (slot == VisualizerSlot.COVER && settings.position != VisualizerPosition.AROUND && bands != null)
        CoverContrast.regionFor(settings.position, settings.size).let { bands.region(it.first, it.second) } else null
    val aurora = remember(colorMode, settings.palette, settings.manualHue, tint, player, region) {
        val base = AuroraPalette.resolve(player, colorMode, settings.palette, settings.manualHue, tint)
        if (region != null) CoverContrast.adapt(base, region) else base
    }
    val midColor = remember(aurora) { Color((aurora.low.r + aurora.high.r) / 2, (aurora.low.g + aurora.high.g) / 2, (aurora.low.b + aurora.high.b) / 2) }
    // Mode warna hidup (Dinamis, Reaktif frekuensi): warna dihitung sekali per bingkai (dari tick) saat menggambar; mode lain memakai warna tetap [aurora].
    // Tanpa penyetelan kontras sampul karena warnanya terus berubah; [AuroraPalette.fromHue] tetap menjamin terbaca di atas latar gelap.
    val live = ColorMode.isLive(colorMode)
    val liveHue = remember { floatArrayOf(LiveColor.spectrumHue(0.3f)) }
    val liveTick = remember { longArrayOf(-1L) }
    fun currentColors(): AuroraColors {
        if (!live) return aurora
        if (liveTick[0] != tick.longValue) {
            liveTick[0] = tick.longValue
            if (colorMode == ColorMode.DYNAMIC) liveHue[0] = LiveColor.dynamicHue(timeS.floatValue)
            else LiveColor.frequencyHue(bars, BANDS)?.let { liveHue[0] = LiveColor.smooth(liveHue[0], it, 0.15f) }
        }
        return AuroraPalette.fromHue(Math.round(liveHue[0]).toFloat())
    }
    fun edgeFor(ac: AuroraColors): Triple<Brush, Brush, Brush> {
        val m = Color((ac.low.r + ac.high.r) / 2, (ac.low.g + ac.high.g) / 2, (ac.low.b + ac.high.b) / 2)
        return Triple(
            Brush.horizontalGradient(listOf(m, Color.Transparent), startX = 0f, endX = 1f),
            Brush.horizontalGradient(listOf(Color.Transparent, m), startX = 0f, endX = 1f),
            Brush.verticalGradient(listOf(Color.Transparent, m), startY = 0f, endY = 1f)
        )
    }
    val auroraBrushes = remember { AuroraBrushes() }
    val barView = remember { BarView() }
    val bgMode = settings.background // Latar berlaku untuk Kapsul dan Klasik; nilai tersimpan lama tetap sama
    val barColor = midColor.copy(alpha = settings.opacityPct / 100f)
    val position = settings.position
    val path = remember { Path() }
    val density = LocalDensity.current.density
    val topLine = remember(density) { Stroke(width = 1.5f * density) }
    val edge = remember(midColor) {
        Triple(
            Brush.horizontalGradient(listOf(midColor, Color.Transparent), startX = 0f, endX = 1f),
            Brush.horizontalGradient(listOf(Color.Transparent, midColor), startX = 0f, endX = 1f),
            Brush.verticalGradient(listOf(Color.Transparent, midColor), startY = 0f, endY = 1f)
        )
    }
    // Latar (Kapsul dan Klasik): Adaptif = scrim lembut hanya bila sampul ramai; Kaca = panel translucent bergaris tipis; Mati = tanpa latar.
    val scrimDark = region?.let { CoverContrast.scrimIsDark(aurora.high, it) } ?: true
    val adaptiveAlpha: Float = when {
        bgMode != VisualizerBackground.GRADIENT -> 0f
        region != null -> CoverContrast.scrimAlpha(region)
        slot == VisualizerSlot.VIDEO -> 0.30f // gambar video tak dibaca: scrim netral yang tipis
        else -> 0f                            // strip di permukaan aplikasi: kontras sudah terjamin
    }
    val overlayScrim = remember(adaptiveAlpha, scrimDark, position, backdrop) {
        if (adaptiveAlpha <= 0.01f) null else {
            val c = if (scrimDark) backdrop else Color.White
            when (position) {
                VisualizerPosition.TOP -> featheredScrim(c, adaptiveAlpha, Feather.TOP_ANCHORED)
                VisualizerPosition.CENTER -> featheredScrim(c, adaptiveAlpha, Feather.BOTH)
                else -> featheredScrim(c, adaptiveAlpha, Feather.BOTTOM_ANCHORED)
            }
        }
    }
    val glass = bgMode == VisualizerBackground.DIM
    val glassAlpha = if (player == VisualizerPlayer.VIDEO) 0.22f else 0.30f
    val drawBars: DrawScope.() -> Unit = {
        tick.longValue // membaca agar digambar ulang tiap bingkai
        val ac = currentColors()
        val scale = size.width / 600f
        val opacity = settings.opacityPct / 100f
        // Brush bersama untuk semua gaya selain Kapsul (Kapsul memperbarui brush-nya sendiri karena menyisihkan ruang pantulan).
        if (!(settings.style == VisualizerStyle.BARS && isAurora)) auroraBrushes.update(size.width, size.height, size.height, ac)
        // Video: jumlah batang menyesuaikan lebar area (hanya lapisan gambar; analisis tetap 40 pita).
        val nDraw = if (settings.style == VisualizerStyle.BARS) min(VisualizerLayout.barCount(player, size.width / density), profile.maxVideoBars) else BANDS
        if (nDraw != BANDS) barView.update(nDraw, bars, trail, peaks)
        val vb = if (nDraw == BANDS) bars else barView.b
        val vt = if (nDraw == BANDS) trail else barView.t
        val vp = if (nDraw == BANDS) peaks else barView.p
        when (settings.style) {
            VisualizerStyle.BARS -> if (isAurora) { if (size.height >= VisualizerLayout.MIN_BARS_DP * density) drawAurora(vb, gain, impact.floatValue, auroraBrushes, ac, settings.opacityPct / 100f, settings.reflection && player == VisualizerPlayer.MUSIC, profile.glow, profile.reflection) } // tinggi < 24 dp: disembunyikan
            else when (settings.variant) {
                BarsVariant.FLOWING -> drawFlowing(vb, vt, auroraBrushes, opacity, gain)
                BarsVariant.SYMMETRIC -> drawSymmetric(vb, auroraBrushes, opacity, gain)
                BarsVariant.GLOW_SYMMETRIC -> drawGlowSymmetric(vb, vp, auroraBrushes, opacity, gain, impact.floatValue, profile.glow)
                BarsVariant.GLOW -> drawGlow(vb, vp, auroraBrushes, opacity, gain, impact.floatValue, profile.glow)
                BarsVariant.ORGANIC -> drawOrganic(vb, auroraBrushes, opacity, gain, path, topLine, timeS.floatValue)
            }
            VisualizerStyle.WAVEFORM -> drawWaveform(bars, auroraBrushes, opacity, gain, timeS.floatValue, max(scale, 0.5f), profile.glow, path)
            VisualizerStyle.CIRCULAR -> drawCircular(bars, auroraBrushes, opacity, gain, impact.floatValue, max(scale, 0.5f), profile.glow)
            VisualizerStyle.AMBIENT ->
                if (position == VisualizerPosition.EDGE) drawEdgeGlow(bars, gain, impact.floatValue, if (live) edgeFor(ac) else edge, barColor.alpha)
                else drawAmbient(bars, auroraBrushes, opacity, gain, impact.floatValue, timeS.floatValue, max(scale, 0.5f), path, profile.glow)
            VisualizerStyle.OFF -> Unit
            // 15 gaya tambahan: renderer terpisah (PremiumVisualizer); lima gaya di atas tidak tersentuh.
            else -> premium.draw(this, settings.style, bars, trail, peaks, impact.floatValue, gain, timeS.floatValue, ac, if (slot == VisualizerSlot.SCREEN) opacity * com.localify.app.domain.playback.PremiumStyles.BACKGROUND_OPACITY else opacity, profile.glow, tick.longValue)
        }
    }

    val draw: DrawScope.() -> Unit = {
        if (perfOn) { val t = System.nanoTime(); drawBars(); perf.draw(System.nanoTime() - t) } else drawBars()
    }

    when (slot) {
        VisualizerSlot.COVER -> Box(modifier.fillMaxSize()) {
            if (position == VisualizerPosition.AROUND) {
                androidx.compose.foundation.Canvas(Modifier.fillMaxSize().padding(4.dp), onDraw = draw)
            } else {
                val alignment = when (position) {
                    VisualizerPosition.TOP -> Alignment.TopCenter
                    VisualizerPosition.CENTER -> Alignment.Center
                    else -> Alignment.BottomCenter
                }
                Box(
                    Modifier.align(alignment).fillMaxWidth().fillMaxHeight(settings.size.fraction)
                        .then(if (glass) Modifier.padding(horizontal = 6.dp, vertical = 4.dp).glassPanel(14.dp, glassAlpha) else Modifier)
                        .drawBehind { overlayScrim?.let { drawRect(it) } }
                ) { Canvas(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp), onDraw = draw) }
            }
        }
        VisualizerSlot.BELOW_COVER, VisualizerSlot.BETWEEN -> Box(
            modifier.fillMaxWidth().height(heightOverride ?: STRIP_RESERVE)
                .then(if (glass) Modifier.glassPanel(12.dp, glassAlpha) else Modifier).padding(horizontal = 10.dp, vertical = 6.dp)
        ) { // Slider ukuran = skala gambar di dalam wadah tetap (tidak mendorong komponen lain); pratinjau di sheet (preview) tetap memakai tinggi langsung (heightOverride); di Music Player skala berlaku walau wadah diberi heightOverride oleh tata letak langsung.
            Canvas(Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(if (!preview) (settings.size.stripDp / STRIP_RESERVE.value).coerceIn(0.3f, 1f) else 1f), onDraw = draw) }
        VisualizerSlot.SCREEN -> Canvas(modifier.fillMaxSize(), onDraw = draw)
        VisualizerSlot.VIDEO -> BoxWithConstraints(modifier.fillMaxSize()) {
            // Ambient bersamaan dengan gaya utama (hanya Video): cahaya tepi layar di belakang gaya utama, warna dan intensitas dari pengaturan yang sama.
            if (settings.ambientAlso && settings.style != VisualizerStyle.AMBIENT) Canvas(Modifier.fillMaxSize()) {
                tick.longValue
                val ac = currentColors()
                drawEdgeGlow(bars, gain, impact.floatValue, if (live) edgeFor(ac) else edge, barColor.alpha)
            }
            val d = LocalDensity.current
            if (settings.style == VisualizerStyle.BARS || settings.style == VisualizerStyle.WAVEFORM || com.localify.app.domain.playback.PremiumStyles.usesVideoStrip(settings.style)) {
                // Batang (Kapsul dan Klasik) dan Gelombang di Video: seluruh penempatan dari VisualizerLayout.video (pita hitam dulu, lalu di atas zona subtitle dan HUD, selain itu disembunyikan).
                val den = d.density
                val ld = androidx.compose.ui.platform.LocalLayoutDirection.current
                val container = com.localify.app.domain.playback.LRect(0f, 0f, constraints.maxWidth / den, constraints.maxHeight / den)
                val pic = picture?.let { com.localify.app.domain.playback.LRect(it.left / den, it.top / den, it.right / den, it.bottom / den) } ?: container
                val sb = if (windowInsets) androidx.compose.foundation.layout.WindowInsets.systemBars else null
                val co = if (windowInsets) androidx.compose.foundation.layout.WindowInsets.displayCutout else null
                fun ins(w: androidx.compose.foundation.layout.WindowInsets?) = if (w == null) com.localify.app.domain.playback.LInsets() else
                    com.localify.app.domain.playback.LInsets(w.getLeft(d, ld) / den, w.getTop(d) / den, w.getRight(d, ld) / den, w.getBottom(d) / den)
                val lay = VisualizerLayout.video(container, pic, ins(sb), ins(co), stripHeight(settings.size).value, insetTop.value, controlsBottom.value, hudVisible, dockMax = settings.size.dockDp)
                // Subtitle naik di atas dok; kembali normal saat dok tak ada atau overlay hilang.
                androidx.compose.runtime.SideEffect { onSubtitleLift(lay.subtitleLift) }
                androidx.compose.runtime.DisposableEffect(Unit) { onDispose { onSubtitleLift(0f) } }
                lay.bars?.let { b ->
                    // Latar (Klasik; Kapsul tidak memakai latar) berujung lembut mengikuti area batang.
                    Box(Modifier.offset { IntOffset((b.left * den).roundToInt(), (b.top * den).roundToInt()) }.size(b.width.dp, b.height.dp).then(if (glass) Modifier.glassPanel(10.dp, glassAlpha) else Modifier).drawBehind { overlayScrim?.let { drawRect(it) } }) {
                        Canvas(Modifier.fillMaxSize(), onDraw = draw)
                    }
                }
            } else {
            val w = constraints.maxWidth.toFloat()
            val h = constraints.maxHeight.toFloat()
            val topInset = with(d) { insetTop.toPx() }
            val bottomInset = with(d) { insetBottom.toPx() }
            val minStrip = with(d) { MIN_STRIP.toPx() }
            // Tinggi dan posisi area visualizer (piksel) menurut posisi terpilih.
            var regionTop = 0f; var regionH = h; var regionLeft = 0f; var regionW = w
            var kind = 0 // 0 overlay (gradasi), 1 strip (panel), 2 sudut (lingkaran), 3 tepi (penuh)
            fun overlayRegion(pos: VisualizerPosition) {
                val areaTop = topInset; val areaH = max(0f, h - topInset - bottomInset)
                regionH = areaH * settings.size.fraction
                regionTop = when (pos) {
                    VisualizerPosition.TOP -> areaTop
                    VisualizerPosition.CENTER -> areaTop + (areaH - regionH) / 2f
                    else -> areaTop + areaH - regionH
                }
                kind = 0
            }
            when (position) {
                VisualizerPosition.TOP, VisualizerPosition.CENTER, VisualizerPosition.BOTTOM -> overlayRegion(position)
                VisualizerPosition.OUTSIDE -> {
                    // Area hitam di atas atau di bawah gambar video (dikurangi zona kontrol); pilih yang lebih besar. Tidak muat = bawah.
                    val topArea = if (picture != null) picture.top - topInset else 0f
                    val bottomArea = if (picture != null) (h - bottomInset) - picture.bottom else 0f
                    val best = max(topArea, bottomArea)
                    if (picture != null && best >= minStrip) {
                        val cap = with(d) { stripHeight(settings.size).toPx() * 1.5f }
                        regionH = min(best, cap)
                        regionTop = if (topArea >= bottomArea) picture.top - regionH else picture.bottom
                        kind = 1
                    } else overlayRegion(VisualizerPosition.BOTTOM)
                }
                VisualizerPosition.CORNER -> {
                    val s = with(d) { settings.size.cornerDp.dp.toPx() }
                    regionLeft = with(d) { 12.dp.toPx() }; regionTop = topInset + with(d) { 8.dp.toPx() }; regionW = s; regionH = s; kind = 2
                }
                VisualizerPosition.EDGE -> { regionTop = 0f; regionH = h; kind = 3 }
                else -> overlayRegion(VisualizerPosition.BOTTOM)
            }
            val m = Modifier.offset { IntOffset(regionLeft.roundToInt(), regionTop.roundToInt()) }
                .size(with(d) { regionW.toDp() }, with(d) { regionH.toDp() })
            when (kind) {
                0 -> Box(m.drawBehind { overlayScrim?.let { drawRect(it) } }) { Canvas(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp), onDraw = draw) }
                1 -> Box(m.then(if (glass) Modifier.glassPanel(10.dp, glassAlpha) else Modifier).padding(horizontal = 10.dp, vertical = 6.dp)) {
                    Canvas(Modifier.fillMaxSize(), onDraw = draw)
                }
                2 -> Box(m.then(if (glass) Modifier.background(Color.Black.copy(alpha = glassAlpha), CircleShape) else Modifier).padding(6.dp)) { Canvas(Modifier.fillMaxSize(), onDraw = draw) }
                else -> Canvas(m, onDraw = draw)
            }
            }
        }
    }
}

private enum class Feather { BOTH, TOP_ANCHORED, BOTTOM_ANCHORED }

/** Gradasi latar dengan kurva halus (alfa naik bertahap, bukan garis lurus) sehingga ujungnya tidak terlihat sebagai tepi. */
private fun featheredScrim(c: Color, peak: Float, mode: Feather): Brush = when (mode) {
    Feather.BOTH -> Brush.verticalGradient(0f to c.copy(alpha = 0f), 0.18f to c.copy(alpha = peak * 0.25f), 0.38f to c.copy(alpha = peak * 0.75f), 0.5f to c.copy(alpha = peak), 0.62f to c.copy(alpha = peak * 0.75f), 0.82f to c.copy(alpha = peak * 0.25f), 1f to c.copy(alpha = 0f))
    Feather.TOP_ANCHORED -> Brush.verticalGradient(0f to c.copy(alpha = peak), 0.35f to c.copy(alpha = peak * 0.75f), 0.7f to c.copy(alpha = peak * 0.25f), 1f to c.copy(alpha = 0f))
    Feather.BOTTOM_ANCHORED -> Brush.verticalGradient(0f to c.copy(alpha = 0f), 0.3f to c.copy(alpha = peak * 0.25f), 0.65f to c.copy(alpha = peak * 0.75f), 1f to c.copy(alpha = peak))
}

private fun level(v: Float, gain: Float) = (v * gain).coerceIn(0f, 1f)

/**
 * Renderer gaya Batang Klasik, Gelombang, Lingkaran, dan Ambient (Tahap 5b). Semua memakai [AuroraBrushes] (dua warna palet/sampul/manual),
 * token proporsi yang sama (batang 0,34-0,70 dari jarak, ujung membulat, pendar hanya bila [glow], alfa mengikuti Transparansi), dan karakter
 * masing-masing: Mengalir = jejak, Simetris = dari tengah, Cahaya puncak = jarum dan titik puncak, Organik = punggung kurva, dst.
 */

/** A. Mengalir: batang membulat bergradasi dengan jejak lambat yang memudar di belakangnya. */
private fun DrawScope.drawFlowing(bars: FloatArray, trail: FloatArray, br: AuroraBrushes, alpha: Float, gain: Float) {
    val n = bars.size; val sl = size.width / n; val h = size.height
    val w = sl * 0.70f; val x0 = (sl - w) / 2f; val r = CornerRadius(w * 0.45f)
    for (b in 0 until n) {
        val th = level(trail[b], gain) * h
        if (th >= 1f) drawRoundRect(br.ghost, Offset(b * sl + x0, h - th), Size(w, th), r, alpha = alpha)
    }
    for (b in 0 until n) {
        val bh = maxOf(w * 0.6f, level(bars[b], gain) * h)
        drawRoundRect(br.fill, Offset(b * sl + x0, h - bh), Size(w, bh), r, alpha = alpha)
    }
}

/** B. Simetris: bass di tengah, nada makin tinggi makin ke tepi; batang menipis dan warna bergeser dari terang (tengah) ke gelap (tepi). */
private fun DrawScope.drawSymmetric(bars: FloatArray, br: AuroraBrushes, alpha: Float, gain: Float) {
    val n = bars.size; val half = n / 2; val sl = size.width / 2f / half; val cx = size.width / 2f; val h = size.height
    for (i in 0 until half) {
        val b = (i * (n - 1) / (half - 1f)).roundToInt().coerceIn(0, n - 1)
        val t = i / half.toFloat()
        val w = sl * (0.78f - 0.30f * t); val off = (sl - w) / 2f
        val bh = maxOf(w, level(bars[b], gain) * h)
        val c = lerp(br.highC, br.lowC, t).copy(alpha = alpha * (1f - 0.45f * t))
        val r = CornerRadius(w * 0.45f)
        drawRoundRect(c, Offset(cx + i * sl + off, h - bh), Size(w, bh), r)
        drawRoundRect(c, Offset(cx - (i + 1) * sl + off, h - bh), Size(w, bh), r)
    }
}

/** C. Cahaya puncak: jarum ramping yang terang di ujung, pendar lembut, dan titik puncak bercahaya yang bertahan sebentar. */
private fun DrawScope.drawGlow(bars: FloatArray, peaks: FloatArray, br: AuroraBrushes, alpha: Float, gain: Float, impact: Float, glow: Boolean) {
    val n = bars.size; val sl = size.width / n; val h = size.height
    val w = max(2f, sl * 0.34f); val x0 = (sl - w) / 2f
    for (b in 0 until n) {
        val v = level(bars[b], gain)
        val bh = maxOf(w, v * h); val bx = b * sl + x0
        if (glow && v > 0.05f) drawRoundRect(br.glowC.copy(alpha = (0.05f + 0.11f * v + 0.07f * impact) * alpha), Offset(bx - w * 1.2f, h - bh - w), Size(w * 3.4f, bh + w), CornerRadius(w * 1.7f))
        drawRoundRect(br.needle, Offset(bx, h - bh), Size(w, bh), CornerRadius(w / 2f), alpha = alpha)
        val pk = maxOf(bh, level(peaks[b], gain) * h) + w * 1.6f
        if (glow) drawCircle(br.highC.copy(alpha = alpha * (0.05f + 0.07f * v)), w * (1.4f + 0.9f * v), Offset(bx + w / 2f, h - pk))
        drawCircle(br.peakC.copy(alpha = alpha * (0.6f + 0.4f * v)), w * (0.6f + 0.4f * v), Offset(bx + w / 2f, h - pk))
    }
}

/**
 * C2. Cahaya puncak simetris: jarum bercahaya dan titik puncak seperti Cahaya puncak, tersusun cermin dari tengah (bass di tengah, nada tinggi ke kedua tepi)
 * seperti Simetris. Memakai brush, gerak, dan data puncak yang sama; hanya penempatan yang berbeda.
 */
private fun DrawScope.drawGlowSymmetric(bars: FloatArray, peaks: FloatArray, br: AuroraBrushes, alpha: Float, gain: Float, impact: Float, glow: Boolean) {
    val n = bars.size; val half = n / 2; val sl = size.width / 2f / half; val cx = size.width / 2f; val h = size.height
    val w = max(2f, sl * 0.34f); val x0 = (sl - w) / 2f
    for (i in 0 until half) {
        val b = (i * (n - 1) / (half - 1f)).roundToInt().coerceIn(0, n - 1)
        val t = i / half.toFloat()
        val v = level(bars[b], gain)
        val bh = maxOf(w, v * h)
        val pk = maxOf(bh, level(peaks[b], gain) * h) + w * 1.6f
        val fade = 1f - 0.35f * t
        for (side in 0..1) {
            val bx = if (side == 0) cx + i * sl + x0 else cx - (i + 1) * sl + x0
            if (glow && v > 0.05f) drawRoundRect(br.glowC.copy(alpha = (0.05f + 0.11f * v + 0.07f * impact) * alpha * fade), Offset(bx - w * 1.2f, h - bh - w), Size(w * 3.4f, bh + w), CornerRadius(w * 1.7f))
            drawRoundRect(br.needle, Offset(bx, h - bh), Size(w, bh), CornerRadius(w / 2f), alpha = alpha * fade)
            if (glow) drawCircle(br.highC.copy(alpha = alpha * fade * (0.05f + 0.07f * v)), w * (1.4f + 0.9f * v), Offset(bx + w / 2f, h - pk))
            drawCircle(br.peakC.copy(alpha = alpha * fade * (0.6f + 0.4f * v)), w * (0.6f + 0.4f * v), Offset(bx + w / 2f, h - pk))
        }
    }
}

/** D. Organik: punggung gelombang berupa kurva halus dengan isi gradasi lembut di bawahnya, batang berlebar bervariasi, dan goyangan halus. */
private fun DrawScope.drawOrganic(bars: FloatArray, br: AuroraBrushes, alpha: Float, gain: Float, path: Path, line: Stroke, t: Float) {
    val n = bars.size; val sl = size.width / n; val h = size.height
    path.rewind()
    var prevX = 0f; var prevY = 0f; var firstX = 0f
    for (b in 0 until n) {
        val wd = sl * (0.45f + 0.35f * (0.5f + sin(b * 2.3f) * 0.5f))
        val v = level(bars[b], gain)
        val sway = sin(t * 1.3f + b * 0.5f) * 2f * v
        val bh = maxOf(wd, v * h); val bx = b * sl + (sl - wd) / 2f
        drawRoundRect(br.fill, Offset(bx, h - bh + sway), Size(wd, bh), CornerRadius(wd / 2f), alpha = alpha * 0.9f)
        val px = bx + wd / 2f; val py = h - bh + sway - 3f
        if (b == 0) { path.moveTo(px, py); firstX = px } else path.quadraticBezierTo(prevX, prevY, (prevX + px) / 2f, (prevY + py) / 2f)
        prevX = px; prevY = py
    }
    path.lineTo(prevX, prevY)
    drawPath(path, br.highC.copy(alpha = alpha * 0.6f), style = line)
    path.lineTo(prevX, h); path.lineTo(firstX, h); path.close()
    drawPath(path, br.softFill, alpha = alpha)
}

/** Gelombang: pita gelombang simetris di sekitar garis tengah dengan garis kontur kontinu dan isi gradasi horizontal (bukan kolom persegi). */
private fun DrawScope.drawWaveform(bars: FloatArray, br: AuroraBrushes, alpha: Float, gain: Float, t: Float, s: Float, glow: Boolean, path: Path) {
    val n = bars.size; val w = size.width; val h = size.height; val cy = h / 2f
    val step = (if (glow) 3f else 5f) * s
    val amps = br.wave
    var m = 0; var x = 0f
    while (x <= w && m < amps.size) {
        var sum = 0f
        for (k in 0 until 8) sum += bars[min(n - 1, k * 5 + 1)] * sin(x / s * (0.03f + 0.012f * k) + t * (2f + k * 1.3f) + k)
        val win = abs(sin(Math.PI.toFloat() * x / w)).pow(0.6f)
        amps[m++] = maxOf(1.5f * s, min(1f, abs(sum) / 2.4f * gain) * win * h * 0.5f)
        x += step
    }
    path.rewind()
    for (i in 0 until m) { val px = min(w, i * step); if (i == 0) path.moveTo(px, cy - amps[i]) else path.lineTo(px, cy - amps[i]) }
    for (i in m - 1 downTo 0) path.lineTo(min(w, i * step), cy + amps[i])
    path.close()
    drawPath(path, br.horizontal, alpha = alpha * 0.32f)
    drawPath(path, br.horizontal, alpha = alpha * 0.9f, style = br.waveStroke)
    drawRect(br.horizontal, Offset(0f, cy - 0.5f * s), Size(w, s), alpha = alpha * 0.5f)
}

/** Lingkaran: batang radial berwarna menurut tinggi (rendah = warna bawah, tinggi = warna atas), cincin tipis, dan denyut cincin saat dentuman. */
private fun DrawScope.drawCircular(bars: FloatArray, br: AuroraBrushes, alpha: Float, gain: Float, impact: Float, s: Float, glow: Boolean) {
    val n = bars.size; val cx = size.width / 2f; val cy = size.height / 2f; val m = min(size.width, size.height)
    val r0 = m * (0.26f + 0.03f * impact); val len = m * 0.2f; val count = if (glow) 72 else 48
    for (i in 0 until count) {
        val a = i.toFloat() / count * 2f * Math.PI.toFloat() - Math.PI.toFloat() / 2f
        val k = if (i < count / 2) i / (count / 2f) else (count - i) / (count / 2f)
        val b = min(n - 1, (k * (n - 1)).toInt())
        val v = maxOf(0.03f, level(bars[b], gain))
        val ca = kotlin.math.cos(a); val sa = sin(a)
        drawLine(lerp(br.lowC, br.highC, v).copy(alpha = alpha * 0.95f), Offset(cx + ca * r0, cy + sa * r0), Offset(cx + ca * (r0 + v * len), cy + sa * (r0 + v * len)), strokeWidth = 2.6f * s, cap = StrokeCap.Round)
    }
    drawCircle(br.lowC.copy(alpha = alpha * 0.35f), r0 - 6f * s, Offset(cx, cy), style = Stroke(1.2f * s))
    if (glow && impact > 0.05f) drawCircle(br.highC.copy(alpha = alpha * 0.25f * impact), r0 * (1.1f + 0.1f * impact), Offset(cx, cy), style = Stroke(1.6f * s))
}

/** Ambient: lingkaran lembut dan partikel bernuansa palet serta gelombang rendah bergradasi; alfa dibatasi agar sampul tetap menjadi fokus. */
private fun DrawScope.drawAmbient(bars: FloatArray, br: AuroraBrushes, alpha: Float, gain: Float, impact: Float, t: Float, s: Float, path: Path, glow: Boolean) {
    val n = bars.size; val w = size.width; val h = size.height
    var lo = 0f; var mi = 0f; var hi = 0f
    for (b in 0 until n) { val v = level(bars[b], gain); if (b < 8) lo += v / 8f else if (b < 24) mi += v / 16f else hi += v / 16f }
    for (i in 0 until 14) {
        val e = when (i % 3) { 0 -> lo; 1 -> mi; else -> hi }
        val c = when (i % 3) { 0 -> br.lowC; 1 -> br.midC; else -> br.highC }
        val px = w * abs((i * 0.137f + 0.05f * sin(t * 0.3f + i)) % 1f)
        val py = h / 2f + sin(t * 0.5f + i * 1.7f) * h * 0.25f
        drawCircle(c.copy(alpha = alpha * (0.06f + 0.14f * e)), (8f + e * 34f + impact * 8f) * s, Offset(px, py))
    }
    val particles = if (glow) 46 else 18
    for (i in 0 until particles) {
        val e = when (i % 3) { 0 -> lo; 1 -> mi; else -> hi }
        val sp = 0.04f + 0.1f * e
        val px = w * abs((i * 0.173f + 0.03f * sin(i.toFloat())) % 1f)
        val py = h - ((t * sp * h * 4f + i * 17f * s) % h)
        drawCircle(br.highC.copy(alpha = alpha * 0.5f), (1f + e * 2.2f) * s, Offset(px, py))
    }
    path.rewind()
    path.moveTo(0f, h)
    var x = 0f
    val dx = (if (glow) 6f else 10f) * s
    while (x <= w) {
        val e = when ((x / w * 2.99f).toInt()) { 0 -> lo; 1 -> mi; else -> hi }
        path.lineTo(x, h - h * (0.15f + 0.35f * e) * (0.6f + 0.4f * sin(x / s * 0.03f + t * 1.4f)))
        x += dx
    }
    path.lineTo(w, h); path.close()
    drawPath(path, br.ambientFill, alpha = alpha)
}

/** Ambient di video: cahaya lembut di tepi kiri, kanan, dan bawah yang menguat bersama bass; tidak menutupi gambar di tengah. */
private fun DrawScope.drawEdgeGlow(bars: FloatArray, gain: Float, impact: Float, edge: Triple<Brush, Brush, Brush>, baseAlpha: Float) {
    val w = size.width; val h = size.height
    val e = ((level(bars[1], gain) * 1.1f + level(bars[3], gain) * 0.5f) + 0.2f * impact).coerceIn(0f, 1f)
    val a = (0.25f + 0.55f * e) * baseAlpha
    val ew = min(w, h) * 0.12f
    withTransform({ scale(ew, h, Offset.Zero) }) { drawRect(edge.first, size = Size(1f, 1f), alpha = a) }
    withTransform({ translate(w - ew, 0f); scale(ew, h, Offset.Zero) }) { drawRect(edge.second, size = Size(1f, 1f), alpha = a) }
    withTransform({ translate(0f, h - ew); scale(w, ew, Offset.Zero) }) { drawRect(edge.third, size = Size(1f, 1f), alpha = a) }
}

/** Warna dominan dan luminans per pita dari sampul. */
private class CoverSample(val tint: CoverTint?, val bands: CoverBands?)

/** Membaca sampul sebagai bitmap kecil (maks. sekitar 48 piksel) lalu mengambil warna dominan dan luminans per pita; null bila tidak ada atau gagal. */
private fun loadSample(path: String?): CoverSample? = runCatching {
    if (path == null) return@runCatching null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= 48 && bounds.outHeight / (sample * 2) >= 48) sample *= 2
    val bmp = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return@runCatching null
    val px = IntArray(bmp.width * bmp.height)
    bmp.getPixels(px, 0, bmp.width, 0, 0, bmp.width, bmp.height)
    val w = bmp.width; val h = bmp.height
    bmp.recycle()
    CoverSample(CoverColors.dominant(px), CoverContrast.analyze(px, w, h))
}.getOrNull()

/** Panel kaca: gelap translucent dengan garis tepi tipis; tidak pekat sehingga sampul tetap terlihat. */
private fun Modifier.glassPanel(radius: Dp, alpha: Float): Modifier {
    val shape = RoundedCornerShape(radius)
    return this.background(Color.Black.copy(alpha = alpha), shape).border(1.dp, Color.White.copy(alpha = 0.14f), shape)
}

/** Salinan batang hasil interpolasi untuk tampilan dengan lebih dari 40 batang; larik dialokasi ulang hanya saat jumlah berubah. */
private class BarView {
    var b = FloatArray(0); var t = FloatArray(0); var p = FloatArray(0)
    fun update(n: Int, bars: FloatArray, trail: FloatArray, peaks: FloatArray) {
        if (b.size != n) { b = FloatArray(n); t = FloatArray(n); p = FloatArray(n) }
        VisualizerLayout.resample(bars, b); VisualizerLayout.resample(trail, t); VisualizerLayout.resample(peaks, p)
    }
}

/** Brush Kapsul yang dipakai ulang antar bingkai; dibangun ulang hanya bila tinggi, warna, atau transparansi berubah (tanpa alokasi per bingkai). */
private class AuroraBrushes {
    private var w = -1f; private var h = -1f; private var barsH = -1f; private var colors: AuroraColors? = null
    var fill: Brush = Brush.verticalGradient(listOf(Color.White, Color.White))
    var reflection: Brush = fill; var ghost: Brush = fill; var needle: Brush = fill; var softFill: Brush = fill; var horizontal: Brush = fill; var ambientFill: Brush = fill
    var glow: Color = Color.White; var glowC: Color = Color.White
    var lowC: Color = Color.White; var midC: Color = Color.White; var highC: Color = Color.White; var peakC: Color = Color.White
    var waveStroke: Stroke = Stroke(1f)
    /** Penampung amplitudo Gelombang (maks. sekitar 200 titik); dipakai ulang tiap bingkai. */
    val wave = FloatArray(320)

    fun update(width: Float, height: Float, barsHeight: Float, c: AuroraColors) {
        if (w == width && h == height && barsH == barsHeight && colors == c) return
        w = width; h = height; barsH = barsHeight; colors = c
        val low = Color(c.low.r, c.low.g, c.low.b); val high = Color(c.high.r, c.high.g, c.high.b)
        lowC = low; highC = high; midC = lerp(low, high, 0.5f); peakC = lerp(high, Color.White, 0.6f)
        val bh = max(1f, barsHeight)
        fill = Brush.verticalGradient(listOf(high, low), startY = 0f, endY = bh)
        ghost = Brush.verticalGradient(listOf(high.copy(alpha = 0.30f), low.copy(alpha = 0.08f)), startY = 0f, endY = bh)
        needle = Brush.verticalGradient(listOf(high, low.copy(alpha = 0.25f)), startY = 0f, endY = bh)
        softFill = Brush.verticalGradient(listOf(high.copy(alpha = 0.28f), low.copy(alpha = 0.04f)), startY = 0f, endY = bh)
        ambientFill = Brush.verticalGradient(listOf(high.copy(alpha = 0.25f), low.copy(alpha = 0.5f)), startY = 0f, endY = max(1f, height))
        horizontal = Brush.horizontalGradient(listOf(low, high, low), startX = 0f, endX = max(1f, width))
        reflection = Brush.verticalGradient(listOf(low.copy(alpha = 0.32f), Color.Transparent), startY = barsHeight, endY = max(barsHeight + 1f, height))
        glow = Color(c.glow.r, c.glow.g, c.glow.b); glowC = glow
        waveStroke = Stroke(width = max(1.2f, 1.4f * width / 600f), join = androidx.compose.ui.graphics.StrokeJoin.Round)
    }
}

/**
 * Kapsul Aurora: kapsul ramping bergradasi dua warna (ujung = warna atas), pendar lembut di belakang (alpha, tanpa blur), dan bila [reflection]
 * pantulan tipis di bawah garis dasar yang memudar. Tinggi kanvas dibagi: batang = tinggi / (1 + pantulan), sisanya pantulan.
 * Posisi/ukuran area ditentukan pemanggil (VisualizerLayout); di sini hanya menggambar di dalam kanvas.
 */
private fun DrawScope.drawAurora(bars: FloatArray, gain: Float, impact: Float, br: AuroraBrushes, colors: AuroraColors, alpha: Float, reflection: Boolean, glow: Boolean = true, drawReflection: Boolean = true) {
    val n = bars.size; val total = size.height
    val barsH = if (reflection) total / (1f + VisualizerLayout.REFLECTION_FRACTION) else total
    br.update(size.width, total, barsH, colors)
    val sl = size.width / n; val w = max(2f, sl * 0.5f); val r = CornerRadius(w / 2f)
    for (b in 0 until n) {
        val v = level(bars[b], gain)
        val bh = max(w, v * barsH); val x = b * sl + (sl - w) / 2f
        if (glow && v > 0.05f) {
            val a = (0.06f + 0.16f * v + 0.08f * impact) * alpha
            drawRoundRect(br.glow.copy(alpha = a), Offset(x - w * 0.5f, barsH - bh - w * 0.4f), Size(w * 2f, bh + w * 0.4f), CornerRadius(w))
        }
        drawRoundRect(br.fill, Offset(x, barsH - bh), Size(w, bh), r, alpha = alpha)
        if (reflection && drawReflection) {
            val rh = min(bh * VisualizerLayout.REFLECTION_FRACTION, total - barsH - 2f)
            if (rh >= 2f) drawRoundRect(br.reflection, Offset(x, barsH + 2f), Size(w, rh), r, alpha = alpha)
        }
    }
}

/**
 * Pengukur ringan, hanya bila aplikasi debuggable: mencatat tiap 5 detik jumlah bingkai analisis/detik, rata-rata waktu kerja analisis+mesin
 * dan waktu gambar ke logcat (tag "VizPerf"). Tanpa alokasi per bingkai; tidak aktif di rilis.
 */
private class VisualizerPerf {
    private var since = 0L; private var frames = 0; private var workNs = 0L; private var draws = 0; private var drawNs = 0L
    fun draw(ns: Long) { draws++; drawNs += ns }
    fun work(ns: Long, nowMs: Long, mode: String) {
        if (since == 0L) since = nowMs
        frames++; workNs += ns
        val span = nowMs - since
        if (span >= 5_000L) {
            val s = span / 1000f
            android.util.Log.i("VizPerf", "mode=$mode analisis=${"%.1f".format(frames / s)}/dtk kerja=${"%.2f".format(workNs / 1e6f / frames.coerceAtLeast(1))}ms gambar=${"%.1f".format(draws / s)}/dtk ${"%.2f".format(drawNs / 1e6f / draws.coerceAtLeast(1))}ms")
            since = nowMs; frames = 0; workNs = 0L; draws = 0; drawNs = 0L
        }
    }
}
