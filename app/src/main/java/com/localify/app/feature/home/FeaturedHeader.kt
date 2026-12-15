package com.localify.app.feature.home

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.runtime.State
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.layout.layout
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlin.math.roundToInt
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.localify.app.core.design.Spacing
import com.localify.app.domain.model.Track
import com.localify.app.domain.home.FeaturedPrice
import com.localify.app.domain.home.FeaturedPriceLabel
import com.localify.app.domain.repository.VideoItem
import com.localify.app.feature.video.VideoLibraryViewModel
import com.localify.app.feature.video.VideoThumbnail
import java.io.File

/** Isi satu slide header: lagu (bersampul) atau video. */
sealed interface FeaturedSlide {
    data class SongSlide(val track: Track) : FeaturedSlide
    data class VideoSlide(val video: VideoItem) : FeaturedSlide
}

private val COMPACT_CARD = 72.dp
private val TITLE_H = 32.dp
private val TEXT_AREA = 64.dp
private val DOTS_AREA = 20.dp

/**
 * Header rekomendasi ala Steam di paling atas Home. Besar (gambar 16:9) saat di puncak; saat daftar di-scroll ke bawah
 * header menyempit jadi kartu kecil (thumbnail + judul) dan TETAP terlihat, termasuk saat scroll mentok ke bawah.
 * Scroll naik sampai puncak daftar membesarkannya lagi. [content] adalah daftar di bawahnya.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FeaturedScaffold(
    slides: List<FeaturedSlide>,
    videoViewModel: VideoLibraryViewModel,
    onPlay: (FeaturedSlide) -> Unit,
    settings: com.localify.app.domain.home.HomeHeaderSettings,
    /** Dipanggil (dengan kunci "s:id"/"v:id") setelah slide benar-benar terlihat; dipakai mencatat riwayat tampil. */
    onSeen: (String) -> Unit = {},
    /** true selama rekomendasi masih dipersiapkan: kerangka berdenyut menjaga ruang agar daftar tidak melompat saat header muncul. */
    loading: Boolean = false,
    content: @Composable (Modifier, androidx.compose.foundation.lazy.LazyListState) -> Unit
) {
    val listState = com.localify.app.core.design.rememberRestoredListState("home")
    if (slides.isEmpty() && !loading) { content(Modifier.fillMaxSize(), listState); return }
    val hasSlides by androidx.compose.runtime.rememberUpdatedState(slides.isNotEmpty())

    val density = LocalDensity.current
    val screenW = LocalConfiguration.current.screenWidthDp.dp
    val fullCard: Dp = (screenW - Spacing.md * 2) * 9f / 16f + TEXT_AREA
    val rangePx = with(density) { (fullCard - COMPACT_CARD + TITLE_H).toPx() }.coerceAtLeast(1f)
    val collapseState = remember { mutableFloatStateOf(0f) } // 0 = besar, 1 = ringkas; dibaca hanya di fase layout/gambar (bukan komposisi)
    var collapse by collapseState
    val liveCollapse: () -> Float = remember { { collapseState.floatValue } }
    val zeroCollapse: () -> Float = remember { { 0f } }

    val connection = remember(rangePx) {
        object : NestedScrollConnection {
            // Scroll ke bawah (dy < 0): sempitkan header dulu, baru daftar bergulir.
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (hasSlides && available.y < 0f && collapse < 1f) {
                    val next = (collapse - available.y / rangePx).coerceAtMost(1f)
                    val used = (next - collapse) * rangePx
                    collapse = next
                    return Offset(0f, -used)
                }
                return Offset.Zero
            }

            // Scroll naik: daftar bergulir dulu; sisa (daftar sudah di puncak) membesarkan header.
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (hasSlides && available.y > 0f && collapse > 0f) {
                    val next = (collapse - available.y / rangePx).coerceAtLeast(0f)
                    val used = (collapse - next) * rangePx
                    collapse = next
                    return Offset(0f, used)
                }
                return Offset.Zero
            }
        }
    }

    // Header muncul halus: kerangka (saat memuat) lalu pudar-silang ke isi, tinggi ikut beranimasi; ganti isi (mis. setelah aplikasi
    // kembali dari diminimize) juga pudar-silang, bukan berganti mendadak.
    val shown = remember { mutableMapOf<String, List<FeaturedSlide>>() }
    val headerKey = if (slides.isNotEmpty()) slides.joinToString("|") { slideKey(it) }.also { shown[it] = slides } else if (loading) "loading" else "none"
    Column(Modifier.fillMaxSize().nestedScroll(connection)) {
        Box(Modifier.fillMaxWidth()) { // tanpa animateContentSize: tinggi header berubah per frame saat di-scroll dan tidak boleh tertunda
            androidx.compose.animation.Crossfade(headerKey, animationSpec = tween(HEADER_FADE_MS, easing = FastOutSlowInEasing), label = "headerSwap") { k ->
                when (k) {
                    "loading" -> HeaderSkeleton(fullCard)
                    "none" -> Unit
                    else -> shown[k]?.let { FeaturedHeader(it, videoViewModel, onPlay, onSeen, settings, fullCard, if (k == headerKey) liveCollapse else zeroCollapse) }
                }
            }
        }
        content(Modifier.weight(1f), listState)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FeaturedHeader(
    slides: List<FeaturedSlide>,
    videoViewModel: VideoLibraryViewModel,
    onPlay: (FeaturedSlide) -> Unit,
    onSeen: (String) -> Unit,
    settings: com.localify.app.domain.home.HomeHeaderSettings,
    fullCard: Dp,
    /** Fraksi penyempitan 0..1; sengaja berupa lambda agar hanya dibaca di fase layout/gambar (tanpa recomposition per frame scroll). */
    collapse: () -> Float
) {
    // Pager "tak berujung": halaman virtual besar, indeks slide = halaman mod jumlah; mulai di tengah pada kelipatan jumlah slide.
    val n = slides.size
    val pager = rememberPagerState(initialPage = LOOP_PAGES / 2 - (LOOP_PAGES / 2) % n, pageCount = { LOOP_PAGES })
    // Geser otomatis (interval dari pengaturan) bila didiamkan; kunci memakai settledPage (bukan currentPage) agar tidak membatalkan animasinya sendiri di tengah jalan.
    val dragged by pager.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(pager.settledPage, dragged, n, settings.autoSlide, settings.intervalSec) {
        if (settings.autoSlide && !dragged && n > 1) {
            delay(settings.intervalSec * 1_000L)
            pager.animateScrollToPage(pager.currentPage + 1, animationSpec = tween(SLIDE_MS, easing = FastOutSlowInEasing))
        }
    }
    // Zoom pelan + goyang kecil kiri-kanan. State dibaca HANYA di blok graphicsLayer (fase gambar) sehingga tidak ada recomposition per frame
    // dan animasi ini tidak mengganggu geser otomatis. Skala dasar 1,06 menutup sudut gambar saat berputar.
    val (zoomPhase, swayPhase) = rememberKenBurnsPhases(settings.motion)
    // Satu pemutar pratinjau dipakai bersama semua slide video (hemat CPU); dilepas bersama header.
    val appCtx = LocalContext.current.applicationContext
    val previewHolder = remember { PreviewPlayerHolder(appCtx) }
    DisposableEffect(previewHolder) { onDispose { previewHolder.release() } }
    // Hanya berubah (dan memicu recomposition) saat melewati ambang 0,5; selebihnya header berubah tinggi lewat fase layout.
    val compact by remember(collapse) { derivedStateOf { collapse() > 0.5f } }
    // Slide dihitung "ditampilkan" hanya setelah tenang di layar selagi aplikasi RESUMED (bukan sekadar terpilih).
    val lifecycleOwner = LocalLifecycleOwner.current
    val seenCallback by androidx.compose.runtime.rememberUpdatedState(onSeen)
    LaunchedEffect(pager.settledPage, n) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            delay(SEEN_MS)
            seenCallback(slideKey(slides[pager.settledPage % n]))
        }
    }
    Column(Modifier.fillMaxWidth().padding(top = Spacing.sm), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        // Judul ala "Featured & Recommended" di Steam; ikut mengecil dan hilang saat header menyempit.
        Text(
            "Rekomendasi",
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(horizontal = Spacing.md)
                .layout { m, c -> val h = (TITLE_H * (1f - collapse())).roundToPx(); val p = m.measure(c.copy(minHeight = 0, maxHeight = h.coerceAtLeast(0))); layout(p.width, h) { p.place(0, 0) } }
                .clipToBounds().graphicsLayer { alpha = 1f - collapse() }
        )
        HorizontalPager(
            pager,
            Modifier.layout { m, c ->
                val h = (fullCard + (COMPACT_CARD - fullCard) * collapse()).roundToPx()
                val p = m.measure(c.copy(minHeight = h, maxHeight = h))
                layout(p.width, h) { p.place(0, 0) }
            },
            contentPadding = PaddingValues(horizontal = Spacing.md), pageSpacing = Spacing.sm
        ) { page ->
            val slide = slides[page % n]
            val (title, sub) = when (slide) {
                is FeaturedSlide.SongSlide -> slide.track.title to (slide.track.artist ?: "Lagu")
                is FeaturedSlide.VideoSlide -> slide.video.title to "Video"
            }
            Surface(
                Modifier.fillMaxSize().clip(MaterialTheme.shapes.medium).clickable { onPlay(slide) },
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                val art: @Composable (Modifier) -> Unit = { outer ->
                    // Gambar digerakkan di dalam kotak yang dipotong, sehingga putaran tidak keluar menimpa teks.
                    val m = Modifier.fillMaxSize().kenBurns(zoomPhase, swayPhase, settings.motion)
                    Box(outer.clipToBounds()) {
                    when (slide) {
                        is FeaturedSlide.SongSlide -> {
                            val p = slide.track.artworkPath
                            if (p != null) AsyncImage(File(p), null, m, contentScale = ContentScale.Crop)
                            else Box(m, Alignment.Center) { Icon(Icons.Default.MusicNote, null, Modifier.size(32.dp)) }
                        }
                        is FeaturedSlide.VideoSlide -> VideoPreviewLoop(slide.video, page == pager.currentPage && !compact, videoViewModel, previewHolder, m) // saat menyempit (di-scroll) pratinjau berhenti: hemat CPU
                    }
                    }
                }
                val texts: @Composable (Modifier, Boolean) -> Unit = { m, showPrice ->
                    Row(m.padding(horizontal = Spacing.md), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                            Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (showPrice) PriceTag(FeaturedPriceLabel.of(when (slide) { is FeaturedSlide.SongSlide -> "s:${slide.track.id}"; is FeaturedSlide.VideoSlide -> "v:${slide.video.id}" }))
                    }
                }
                if (compact) {
                    Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                        art(Modifier.size(COMPACT_CARD))
                        texts(Modifier.weight(1f), false)
                    }
                } else {
                    Column(Modifier.fillMaxSize()) {
                        art(Modifier.fillMaxWidth().weight(1f))
                        texts(Modifier.fillMaxWidth().height(TEXT_AREA), true)
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().height(DOTS_AREA), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            repeat(n) { i ->
                val on = pager.currentPage % n == i
                Box(
                    Modifier.padding(3.dp).size(if (on) 8.dp else 6.dp).clip(CircleShape)
                        .background(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f))
                )
            }
        }
    }
}

private const val LOOP_PAGES = 100_000
private const val SLIDE_MS = 700
private const val HEADER_FADE_MS = 550
private const val SEEN_MS = 1_000L // slide dihitung terlihat setelah tenang sedetik selagi RESUMED

/** Zoom 1,06..1,12 dan putaran ±1,8° (skala dasar 1,06 menutup sudut saat miring); dibaca di fase gambar saja (tanpa recomposition). */
private fun Modifier.kenBurns(zoom: State<Float>, sway: State<Float>, motion: com.localify.app.domain.home.HeaderMotion): Modifier =
    if (motion == com.localify.app.domain.home.HeaderMotion.OFF) this else graphicsLayer {
        val s = motion.baseScale + motion.zoomRange * zoom.value
        scaleX = s
        scaleY = s
        rotationZ = motion.rotationDeg * sway.value
    }

/** Label harga iseng ala Steam: lencana diskon hijau, harga coret, dan harga akhir (hiasan; semuanya gratis). */
@Composable
private fun PriceTag(p: FeaturedPrice) {
    // Gratis/diskon = warna aksen; harga biasa = putih; harga tidak wajar = merah (iseng).
    val priceColor = when (p.kind) {
        FeaturedPrice.Kind.FREE, FeaturedPrice.Kind.DISCOUNT -> MaterialTheme.colorScheme.primary
        FeaturedPrice.Kind.NORMAL -> MaterialTheme.colorScheme.onSurface
        FeaturedPrice.Kind.ABSURD -> MaterialTheme.colorScheme.error
    }
    Row(
        Modifier.widthIn(max = 220.dp).clip(RoundedCornerShape(4.dp)).background(Color.Black.copy(alpha = 0.35f)),
        verticalAlignment = Alignment.CenterVertically
    ) {
        p.badge?.let {
            Text(
                it, Modifier.background(priceColor.copy(alpha = 0.3f)).padding(horizontal = 8.dp, vertical = 10.dp),
                color = priceColor, style = MaterialTheme.typography.titleSmall, maxLines = 1
            )
        }
        Column(Modifier.padding(horizontal = 8.dp, vertical = if (p.old == null) 10.dp else 0.dp), horizontalAlignment = Alignment.End) {
            p.old?.let {
                Text(
                    it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textDecoration = TextDecoration.LineThrough, maxLines = 1
                )
            }
            Text(p.now, style = MaterialTheme.typography.labelLarge, color = priceColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

private fun slideKey(s: FeaturedSlide): String = when (s) {
    is FeaturedSlide.SongSlide -> "s:" + s.track.id
    is FeaturedSlide.VideoSlide -> "v:" + s.video.id
}

/** Kerangka berdenyut seukuran header penuh, tampil selama rekomendasi dipersiapkan (hanya saat pembukaan pertama/segar-ulang). */
@Composable
private fun HeaderSkeleton(fullCard: Dp) {
    val pulse by rememberInfiniteTransition(label = "skeleton").animateFloat(
        0.55f, 0.95f, infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "pulse"
    )
    val block = MaterialTheme.colorScheme.surfaceVariant
    Column(Modifier.fillMaxWidth().padding(top = Spacing.sm), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Box(Modifier.padding(horizontal = Spacing.md).height(TITLE_H).fillMaxWidth(0.4f).padding(vertical = 4.dp).clip(MaterialTheme.shapes.small).background(block.copy(alpha = pulse)))
        Box(Modifier.padding(horizontal = Spacing.md).height(fullCard).fillMaxWidth().clip(MaterialTheme.shapes.medium).background(block.copy(alpha = pulse)))
        Box(Modifier.fillMaxWidth().height(DOTS_AREA))
    }
}

private const val KB_FRAME_GAP_MS = 22L // + menunggu vsync = sekitar 30 fps; gerak sepelan ini tidak perlu 60 fps

/**
 * Fase zoom dan goyang (ping-pong dengan easing), diperbarui sekitar 30 kali per detik. Dulu memakai InfiniteTransition di 60 fps yang
 * menggambar ulang gambar besar tiap frame; setengahnya cukup dan nyaris tak terlihat bedanya. State dibaca hanya di blok graphicsLayer.
 */
@Composable
private fun rememberKenBurnsPhases(motion: com.localify.app.domain.home.HeaderMotion): Pair<State<Float>, State<Float>> {
    val zoom = remember { mutableFloatStateOf(0f) }
    val sway = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(motion) {
        if (motion == com.localify.app.domain.home.HeaderMotion.OFF) return@LaunchedEffect
        val start = androidx.compose.runtime.withFrameNanos { it }
        while (true) {
            val t = androidx.compose.runtime.withFrameNanos { it }
            val ms = (t - start) / 1_000_000.0
            zoom.floatValue = pingPong(ms, motion.zoomMs)
            sway.floatValue = pingPong(ms, motion.swayMs) * 2f - 1f
            delay(KB_FRAME_GAP_MS)
        }
    }
    return zoom to sway
}

private fun pingPong(ms: Double, periodMs: Int): Float {
    val p = ((ms % (2.0 * periodMs)) / periodMs).toFloat()
    return FastOutSlowInEasing.transform(if (p > 1f) 2f - p else p)
}
