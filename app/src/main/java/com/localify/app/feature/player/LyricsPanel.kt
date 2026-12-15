package com.localify.app.feature.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextAlign
import com.localify.app.core.design.Spacing
import com.localify.app.domain.lyrics.EstimatedWords
import com.localify.app.domain.lyrics.KanjiReader
import com.localify.app.domain.lyrics.KanjiReadings
import com.localify.app.domain.lyrics.LyricsAlign
import com.localify.app.domain.lyrics.KaraokeFill
import com.localify.app.domain.lyrics.KaraokeRenderer
import com.localify.app.feature.common.karaokeAnnotated
import com.localify.app.feature.common.quantized
import com.localify.app.domain.lyrics.RomajiWords
import com.localify.app.domain.lyrics.Romanizer
import com.localify.app.domain.lyrics.LyricsTiming
import com.localify.app.domain.lyrics.currentLineIndex
import com.localify.app.domain.model.LyricsDocument

/**
 * Panel lirik pada Now Playing: tersinkron (baris aktif di tengah layar + ketuk baris untuk seek) atau teks biasa.
 * [align] dan [offsetMs] hanya memengaruhi tampilan; teks lirik tidak diubah.
 */
@Composable
fun LyricsPanel(
    doc: LyricsDocument?,
    positionMs: Long,
    importFailed: Boolean,
    onSeek: (Long) -> Unit,
    onImport: () -> Unit,
    modifier: Modifier = Modifier,
    align: LyricsAlign = LyricsAlign.CENTER,
    offsetMs: Long = 0L,
    romanize: Boolean = false,
    kanjiReader: KanjiReader = KanjiReadings,
    karaoke: Boolean = false,
    renderer: KaraokeRenderer = KaraokeRenderer.JUMP,
    isPlaying: Boolean = false,
    /** Posisi aktual pemutar; dibaca per frame hanya untuk baris aktif saat Karaoke menyala dan musik diputar. */
    livePositionMs: () -> Long = { positionMs },
    /** true = panel mengisi tinggi yang tersedia (tata letak satu layar); false = persegi seukuran artwork seperti semula. */
    fillHeight: Boolean = false
) {
    // Kotak lirik berbentuk persegi seukuran artwork; pita [LyricsBleed] di atas dan bawahnya ikut memakan ruang
    // (tidak menimpa judul/kontrol) dan menampilkan baris lirik yang di-blur.
    Box(
        modifier.layout { measurable, constraints ->
            val bleedPx = LyricsBleed.roundToPx()
            val w = constraints.maxWidth
            val h = if (fillHeight && constraints.hasBoundedHeight) constraints.maxHeight else w + 2 * bleedPx
            val placeable = measurable.measure(Constraints.fixed(w, h))
            layout(w, h) { placeable.place(0, 0) }
        }
    ) {
        if (doc == null) NoLyrics(importFailed, onImport, Modifier.fillMaxSize())
        else LyricsList(doc, positionMs, align, offsetMs, romanize, kanjiReader, karaoke, renderer, isPlaying, livePositionMs, onSeek, Modifier.fillMaxSize())
    }
}

/** Tinggi pita blur di atas dan bawah kotak lirik. */
val LyricsBleed: Dp = 28.dp
private val MaxBlur: Dp = 2.dp
private const val OutsideAlphaDrop = 0.4f

/** Tepi atas dan bawah panel memudar halus agar baris yang terpotong tidak tampak kasar. Hanya memakai alpha, bukan warna. */
private fun Modifier.fadeEdges(fraction: Float): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        drawRect(
            brush = Brush.verticalGradient(
                0f to Color.Transparent,
                fraction to Color.Black,
                1f - fraction to Color.Black,
                1f to Color.Transparent
            ),
            blendMode = BlendMode.DstIn
        )
    }

@Composable
private fun NoLyrics(importFailed: Boolean, onImport: () -> Unit, modifier: Modifier) {
    Column(
        modifier.padding(Spacing.md),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.CenterVertically)
    ) {
        Text("Lirik tidak ditemukan", style = MaterialTheme.typography.titleMedium)
        Text(
            "Letakkan file .lrc dengan nama sama seperti lagunya di folder yang sama lalu pindai ulang, " +
                "atau pilih file LRC secara manual.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (importFailed) {
            Text(
                "File LRC tidak valid atau terlalu besar.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }
        Button(onClick = onImport) { Text("Pilih file LRC") }
    }
}

@Composable
private fun LyricsList(
    doc: LyricsDocument,
    positionMs: Long,
    align: LyricsAlign,
    offsetMs: Long,
    romanize: Boolean,
    kanjiReader: KanjiReader,
    karaoke: Boolean,
    renderer: KaraokeRenderer,
    isPlaying: Boolean,
    livePositionMs: () -> Long,
    onSeek: (Long) -> Unit,
    modifier: Modifier
) {
    val listState = rememberLazyListState()
    // Romaji hanya mengubah tampilan; teks LRC tersimpan dan timestamp tidak berubah. Dihitung sekali per dokumen.
    // Karaoke untuk baris tanpa waktu per kata sungguhan memakai perkiraan dari waktu baris (hanya lirik tersinkron).
    val estimatedWords = remember(doc, karaoke) {
        doc.lines.mapIndexed { i, l ->
            if (karaoke && doc.isSynced && l.words.isNullOrEmpty()) {
                EstimatedWords.estimate(l.text, l.timeMs, doc.lines.getOrNull(i + 1)?.timeMs)
            } else null
        }
    }
    val romajiWordsCache = remember(doc, romanize, kanjiReader, karaoke) { HashMap<Int, List<com.localify.app.domain.model.WordTiming>?>() }
    val shownTexts = remember(doc, romanize, kanjiReader) {
        doc.lines.map { if (romanize) Romanizer.romanize(it.text, kanjiReader) else it.text }
    }
    val current = if (doc.isSynced) {
        currentLineIndex(doc.lines, LyricsTiming.effectivePosition(positionMs, offsetMs))
    } else {
        -1
    }
    // Posisi per frame (bukan nilai 500 ms) hanya dibaca saat Karaoke menyala, musik diputar, dan baris aktif punya data kata.
    // Saat jeda/seek/ganti lagu, nilainya diselaraskan lagi dari pemutar (efek dimulai ulang tiap positionMs berubah). Tanpa ticker baru.
    val activeHasWords = karaoke && current >= 0 && (!doc.lines[current].words.isNullOrEmpty() || estimatedWords[current] != null)
    val live = remember { androidx.compose.runtime.mutableLongStateOf(positionMs) }
    LaunchedEffect(activeHasWords, isPlaying, positionMs, current) {
        if (activeHasWords) {
            live.longValue = livePositionMs()
            if (isPlaying) while (true) { androidx.compose.runtime.withFrameNanos { }; live.longValue = livePositionMs() }
        }
    }
    var viewportPx by remember { mutableIntStateOf(0) }
    val halfViewport = with(LocalDensity.current) { (viewportPx / 2).toDp() }
    // Lirik tersinkron diberi ruang setengah tinggi panel di atas dan bawah agar baris pertama dan terakhir pun bisa di tengah.
    val verticalPadding = if (doc.isSynced && viewportPx > 0) halfViewport else LyricsBleed + Spacing.lg
    LaunchedEffect(current, viewportPx) {
        if (current >= 0 && viewportPx > 0) {
            val visible = listState.layoutInfo.visibleItemsInfo
            val itemPx = visible.firstOrNull { it.index == current }?.size
                ?: if (visible.isEmpty()) 0 else visible.sumOf { it.size } / visible.size
            listState.animateScrollToItem(current, scrollOffset = itemPx / 2)
        }
    }
    val textAlign = when (align) {
        LyricsAlign.START -> TextAlign.Start
        LyricsAlign.CENTER -> TextAlign.Center
        LyricsAlign.END -> TextAlign.End
    }
    LazyColumn(
        modifier
            .onSizeChanged { viewportPx = it.height }
            .fadeEdges(if (viewportPx > 0) with(LocalDensity.current) { LyricsBleed.toPx() / viewportPx } else 0.1f),
        state = listState,
        contentPadding = PaddingValues(vertical = verticalPadding)
    ) {
        itemsIndexed(doc.lines) { index, line ->
            val active = index == current
            // Blur dan pudar naik mulus menurut jarak dari baris aktif (hijau, tidak ter-blur); jarak terjauh
            // (tepi atas/bawah panel) memakai blur maksimum. Tanpa baris aktif, acuannya tengah panel.
            val outside = if (viewportPx > 0) {
                val infos = listState.layoutInfo.visibleItemsInfo
                val start = listState.layoutInfo.viewportStartOffset // offset item tidak memuat padding isi daftar
                val info = infos.firstOrNull { it.index == index }
                if (info == null) 0f else {
                    val center = info.offset - start + info.size / 2f
                    val anchor = infos.firstOrNull { it.index == current }
                        ?.let { it.offset - start + it.size / 2f } ?: (viewportPx / 2f)
                    (kotlin.math.abs(center - anchor) / (viewportPx / 2f)).coerceIn(0f, 1f)
                }
            } else 0f
            val primary = MaterialTheme.colorScheme.primary
            val muted = MaterialTheme.colorScheme.onSurfaceVariant
            // Karaoke: pada baris aktif, kata yang sudah dilewati berwarna utama dan sisanya redup. Romaji menyala =
            // sorotan per baris (kata tidak dipetakan ke teks romaji). Teks lirik tersimpan tidak berubah.
            val baseWords = line.words?.takeIf { it.isNotEmpty() } ?: estimatedWords[index]
            // Romaji + Karaoke: waktu per kata dipetakan ke teks romaji (dihitung sekali per baris aktif, lalu disimpan).
            val words = if (karaoke && romanize && active && baseWords != null) {
                if (romajiWordsCache.containsKey(index)) romajiWordsCache[index]
                else RomajiWords.map(baseWords) { Romanizer.romanize(it, kanjiReader) }.also { romajiWordsCache[index] = it }
            } else baseWords
            val karaokeLine = karaoke && active && !words.isNullOrEmpty()
            val shown: androidx.compose.ui.text.AnnotatedString = if (karaokeLine && words != null) {
                // Renderer bersama (JUMP/SMOOTH): hanya state yang berubah (kata/isian terkuantisasi) yang menyusun ulang baris ini.
                val ks by remember(words, renderer, offsetMs) {
                    androidx.compose.runtime.derivedStateOf {
                        KaraokeFill.state(words, LyricsTiming.effectivePosition(live.longValue, offsetMs), renderer).quantized()
                    }
                }
                remember(words, ks, primary, muted) { karaokeAnnotated(words, ks, primary, muted) }
            } else {
                androidx.compose.ui.text.AnnotatedString(shownTexts[index].ifBlank { "\u266A" })
            }
            Text(
                text = shown,
                style = if (active) MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodyLarge,
                color = if (active && !karaokeLine) primary else muted,
                textAlign = textAlign,
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer { alpha = 1f - OutsideAlphaDrop * outside }
                    .then(if (outside > 0f) Modifier.blur(MaxBlur * outside) else Modifier)
                    .then(
                        if (doc.isSynced) Modifier.clickable { onSeek(LyricsTiming.seekTarget(line.timeMs, offsetMs)) }
                        else Modifier
                    )
                    .padding(vertical = Spacing.sm)
            )
        }
    }
}