package com.localify.app.feature.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FormatAlignCenter
import androidx.compose.material.icons.filled.FormatAlignLeft
import androidx.compose.material.icons.filled.FormatAlignRight
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.localify.app.core.design.Spacing
import com.localify.app.domain.ai.AiLyricsButtonState
import com.localify.app.domain.lyrics.LyricsAlign
import com.localify.app.domain.lyrics.LyricsTiming
import kotlin.math.roundToLong

private const val SLIDER_RANGE_MS = 5_000f
private const val SLIDER_STEPS = 99 // langkah 0,1 dtk antara -5 dan +5 dtk
private val TileHeight = 56.dp
private const val DisabledAlpha = 0.38f

/**
 * Panel menu lirik (bottom sheet): kelompok Lirik, Sinkronisasi, Tampilan.
 * Hanya memakai warna/bentuk dari tema dan ukuran dari Spacing, jadi mengikuti tema apa pun (Phase 10).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LyricsMenuSheet(
    hasLyrics: Boolean,
    isSynced: Boolean,
    align: LyricsAlign,
    romanize: Boolean,
    karaoke: Boolean,
    karaokeAvailable: Boolean,
    karaokeRenderer: com.localify.app.domain.lyrics.KaraokeRenderer,
    onKaraokeRenderer: (com.localify.app.domain.lyrics.KaraokeRenderer) -> Unit,
    offsetMs: Long,
    aiAvailable: AiLyricsButtonState.Available?,
    canUndo: Boolean,
    onDismiss: () -> Unit,
    onGenerateAi: () -> Unit,
    onUndo: () -> Unit,
    onEdit: () -> Unit,
    onExport: () -> Unit,
    onImportFile: () -> Unit,
    onAlign: (LyricsAlign) -> Unit,
    onRomanize: (Boolean) -> Unit,
    onKaraoke: (Boolean) -> Unit,
    onAdjustOffset: (Long) -> Unit,
    onSetOffset: (Long) -> Unit,
    onResetOffset: () -> Unit,
    /** Bila diisi, tampil tile "Visualizer" yang membuka panel pengaturan visualizer Musik yang sama dengan di sampul. */
    onVisualizer: (() -> Unit)? = null
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showSync by remember { mutableStateOf(false) }
    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = sheetState,
        scrimColor = com.localify.app.core.window.windowScrim(),
        containerColor = com.localify.app.core.window.windowContainer(androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerLow, com.localify.app.domain.ui.WindowRole.SHEET),
        contentColor = com.localify.app.core.window.windowContent(androidx.compose.material3.MaterialTheme.colorScheme.onSurface)
    ) {
        com.localify.app.core.window.ImmersiveWindowEffect()
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.md)
                .padding(bottom = Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            SectionTitle("Lirik")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                MenuTile(Icons.Default.Edit, if (hasLyrics) "Edit" else "Tulis", false, Modifier.weight(1f), onClick = onEdit)
                MenuTile(Icons.Default.Save, "Ekspor .lrc", false, Modifier.weight(1f), enabled = hasLyrics, onClick = onExport)
                MenuTile(
                    Icons.Default.Folder,
                    if (hasLyrics) "Ganti file" else "Pilih file",
                    false,
                    Modifier.weight(1f),
                    onClick = onImportFile
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                MenuTile(
                    Icons.Default.AutoAwesome,
                    if (aiAvailable?.regenerate == true) "Buat ulang (AI)" else "Buat lirik (AI)",
                    false,
                    Modifier.weight(1f),
                    enabled = aiAvailable != null,
                    onClick = onGenerateAi
                )
                MenuTile(Icons.AutoMirrored.Filled.Undo, "Urungkan", false, Modifier.weight(1f), enabled = canUndo, onClick = onUndo)
                MenuTile(Icons.Default.Translate, "Romaji", romanize, Modifier.weight(1f), glyph = { tint, bg -> ScriptsGlyph(tint, bg) }) { onRomanize(!romanize) }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                // Karaoke butuh lirik tersinkron yang punya waktu per kata; selain itu tile redup dan tidak bisa diketuk.
                MenuTile(
                    Icons.Default.Mic,
                    "Karaoke",
                    karaoke && karaokeAvailable,
                    Modifier.weight(1f),
                    enabled = karaokeAvailable
                ) { onKaraoke(!karaoke) }
                // Renderer Karaoke (global, sama dengan Video Subtitle): ketuk untuk bergantian Lompat <-> Halus.
                val smooth = karaokeRenderer == com.localify.app.domain.lyrics.KaraokeRenderer.SMOOTH
                MenuTile(
                    Icons.Default.AutoAwesome,
                    if (smooth) "Halus" else "Lompat",
                    smooth && karaoke && karaokeAvailable,
                    Modifier.weight(1f),
                    enabled = karaokeAvailable && karaoke
                ) {
                    onKaraokeRenderer(if (smooth) com.localify.app.domain.lyrics.KaraokeRenderer.JUMP else com.localify.app.domain.lyrics.KaraokeRenderer.SMOOTH)
                }
                Box(Modifier.weight(1f))
            }

            SectionTitle("Sinkronisasi")
            val syncEnabled = hasLyrics && isSynced
            Row(
                Modifier
                    .fillMaxWidth()
                    .alpha(if (syncEnabled) 1f else DisabledAlpha)
                    .clickable(enabled = syncEnabled) { showSync = !showSync },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.md)
            ) {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Icon(Icons.Default.Timer, null, Modifier.padding(Spacing.md))
                }
                Column(Modifier.weight(1f)) {
                    Text("Geser waktu lirik", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        if (syncEnabled) LyricsTiming.formatOffset(offsetMs) else "Hanya untuk lirik bertanda waktu",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (syncEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (syncEnabled) {
                    Text(
                        if (showSync) "Tutup" else "Atur",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (syncEnabled && showSync) {
                OffsetControls(offsetMs, onAdjustOffset, onSetOffset, onResetOffset)
            }

            SectionTitle("Tampilan")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                MenuTile(Icons.Default.FormatAlignLeft, "Rata kiri", align == LyricsAlign.START, Modifier.weight(1f)) {
                    onAlign(LyricsAlign.START)
                }
                MenuTile(Icons.Default.FormatAlignCenter, "Rata tengah", align == LyricsAlign.CENTER, Modifier.weight(1f)) {
                    onAlign(LyricsAlign.CENTER)
                }
                MenuTile(Icons.Default.FormatAlignRight, "Rata kanan", align == LyricsAlign.END, Modifier.weight(1f)) {
                    onAlign(LyricsAlign.END)
                }
            }
            if (onVisualizer != null) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                MenuTile(Icons.Default.GraphicEq, "Visualizer", false, Modifier.weight(1f)) { onVisualizer() }
                Box(Modifier.weight(1f))
                Box(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun MenuTile(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    modifier: Modifier,
    enabled: Boolean = true,
    /** Bila diisi, digambar sebagai pengganti ikon (mis. lambang huruf Jepang, Korea, dan latin untuk Romaji). */
    glyph: (@Composable (Color, Color) -> Unit)? = null,
    onClick: () -> Unit
) {
    Column(
        // Tile yang tidak tersedia tetap tampil (redup) tetapi tidak bisa diketuk.
        modifier.alpha(if (enabled) 1f else DisabledAlpha).clickable(enabled = enabled, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(TileHeight),
            shape = MaterialTheme.shapes.large,
            color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
        ) {
            Box(contentAlignment = Alignment.Center) {
                val tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                if (glyph != null) {
                    glyph(tint, if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant)
                } else {
                    Icon(icon, contentDescription = null, tint = tint)
                }
            }
        }
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Center,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun OffsetControls(
    offsetMs: Long,
    onAdjust: (Long) -> Unit,
    onSet: (Long) -> Unit,
    onReset: () -> Unit
) {
    var local by remember { mutableFloatStateOf(offsetMs.coerceIn(-5_000L, 5_000L).toFloat()) }
    var dragging by remember { mutableStateOf(false) }
    // Ikuti nilai tersimpan (tombol -0,1/+0,1, setel ulang), tapi jangan melawan jari saat slider digeser.
    LaunchedEffect(offsetMs) {
        if (!dragging) local = offsetMs.coerceIn(-5_000L, 5_000L).toFloat()
    }
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Text(
            LyricsTiming.formatOffset(offsetMs),
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { onAdjust(-LyricsTiming.STEP_FINE_MS) }) { Text("-0,1") }
            Slider(
                value = local,
                onValueChange = {
                    dragging = true
                    local = it
                    onSet((it / 100f).roundToLong() * 100L)
                },
                onValueChangeFinished = { dragging = false },
                valueRange = -SLIDER_RANGE_MS..SLIDER_RANGE_MS,
                steps = SLIDER_STEPS,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = { onAdjust(LyricsTiming.STEP_FINE_MS) }) { Text("+0,1") }
        }
        Text(
            "Plus = lirik muncul lebih lambat. Minus = lebih awal. Berlaku untuk lagu ini saja.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onReset) { Text("Setel ulang") }
        }
    }
}
/**
 * Lambang tile Romaji (gaya ikon terjemahan): kotak belakang terbelah garis diagonal berisi 文 (Jepang) dan 한 (Korea),
 * ditumpuk kotak A (latin) yang terisi di depannya dengan cincin warna latar sebagai potongan. Semua warna dari tema:
 * [tint] warna ikon dan [background] warna latar tile.
 */
@Composable
private fun ScriptsGlyph(tint: Color, background: Color) {
    Box(Modifier.size(width = 56.dp, height = 46.dp)) {
        Box(
            Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(tint.copy(alpha = 0.28f))
        ) {
            Canvas(Modifier.matchParentSize()) {
                drawLine(
                    color = tint.copy(alpha = 0.5f),
                    start = Offset(size.width * 0.08f, size.height * 0.92f),
                    end = Offset(size.width * 0.92f, size.height * 0.08f),
                    strokeWidth = 1.5.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
            Text("文", Modifier.align(Alignment.TopStart).padding(start = 5.dp, top = 3.dp), color = tint, fontSize = 15.sp, maxLines = 1)
            Text("한", Modifier.align(Alignment.BottomEnd).padding(end = 5.dp, bottom = 3.dp), color = tint, fontSize = 15.sp, maxLines = 1)
        }
        Box(
            Modifier
                .align(Alignment.BottomEnd)
                .size(34.dp)
                .background(background, RoundedCornerShape(10.dp))
                .padding(2.dp)
        ) {
            Box(
                Modifier.fillMaxSize().background(tint, RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text("A", color = background, fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
    }
}
