package com.localify.app.feature.video
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localify.app.domain.repository.LYRICS_SUBTITLE_KEY
import com.localify.app.domain.video.SecondarySubtitle
import com.localify.app.domain.video.SubtitleBackground
import com.localify.app.domain.video.SubtitleColor
import com.localify.app.feature.common.karaokeAnnotated
import com.localify.app.feature.common.quantized
import com.localify.app.domain.video.RomajiStyle
import com.localify.app.domain.video.SubtitleRomaji
import com.localify.app.domain.video.SubtitleStyle
import com.localify.app.domain.video.SubtitleTimeline
import kotlin.math.roundToInt

/**
 * Lapisan subtitle yang digambar sendiri (D-R5), di atas gambar video dan DI BAWAH kontrol. [scale] mengecilkan teks di kotak kecil;
 * [liftDp] menaikkan teks saat bilah kontrol layar penuh sedang tampil agar tidak tertutup.
 */
@Composable
fun SubtitleLayer(
    scale: Float, liftDp: Int, modifier: Modifier = Modifier,
    /** Persegi gambar video di dalam lapisan ini (piksel); posisi subtitle bawaan berada DI DALAM bingkai gambar. null = relatif terhadap layar seperti dulu. */
    picture: androidx.compose.ui.geometry.Rect? = null,
    viewModel: SubtitleViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val cues by viewModel.cues.collectAsStateWithLifecycle()
    val secondaryCues by viewModel.secondaryCues.collectAsStateWithLifecycle()
    val selection by viewModel.selection.collectAsStateWithLifecycle()
    val savedStyle by viewModel.style.collectAsStateWithLifecycle()
    // Gaya sementara selama gestur (posisi/ukuran digeser); disimpan saat gestur selesai.
    val override by VideoUi.subtitleStyleOverride.collectAsStateWithLifecycle()
    val style = override ?: savedStyle
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { VideoUi.subtitleBounds.value = null } }
    if (!state.isVideo || state.audioOnly || !selection.enabled) { androidx.compose.runtime.SideEffect { VideoUi.subtitleBounds.value = null }; return }
    // Trek tertanam: pemutar hanya mengirim "baris sekarang" tanpa waktu, jadi hanya penundaan yang mungkin (offset positif; baris dan hilangnya sama-sama ditunda).
    var delayedEmbedded by remember { mutableStateOf<List<String>>(emptyList()) }
    val embedded = state.embeddedCues
    val embeddedDelay = selection.offsetMs.coerceAtLeast(0L)
    androidx.compose.runtime.LaunchedEffect(embedded, embeddedDelay) {
        if (embeddedDelay > 0L) kotlinx.coroutines.delay(embeddedDelay)
        delayedEmbedded = embedded
    }
    // Mode Karaoke: hanya cara menggambar. Posisi dibaca langsung dari pemutar tiap frame HANYA saat Karaoke menyala, ada waktu per kata, dan video diputar
    // (state.positionMs hanya diperbarui tiap 500 ms, terlalu kasar untuk kata). Saat jeda atau seek nilai diselaraskan lagi dari pemutar; kecepatan sudah tercermin di posisi pemutar.
    val karaoke by viewModel.karaoke.collectAsStateWithLifecycle()
    val romajiStyle by viewModel.romajiStyle.collectAsStateWithLifecycle()
    val renderer by viewModel.karaokeRenderer.collectAsStateWithLifecycle()
    val kanjiReader by viewModel.kanjiReader.collectAsStateWithLifecycle()
    val hasWords = remember(cues) { cues.any { it.words.isNotEmpty() } }
    val karaokeOn = karaoke && hasWords
    val live = remember { androidx.compose.runtime.mutableLongStateOf(state.positionMs) }
    val posNow = androidx.compose.runtime.rememberUpdatedState(state.positionMs)
    val karaokeNow = androidx.compose.runtime.rememberUpdatedState(karaokeOn)
    androidx.compose.runtime.LaunchedEffect(karaokeOn, state.isPlaying, state.positionMs) {
        live.longValue = viewModel.livePositionMs()
        if (karaokeOn && state.isPlaying) while (true) { androidx.compose.runtime.withFrameNanos { }; live.longValue = viewModel.livePositionMs() }
    }
    val activeCues = remember(cues, selection.offsetMs) {
        androidx.compose.runtime.derivedStateOf { SubtitleTimeline.active(cues, if (karaokeNow.value) live.longValue else posNow.value, selection.offsetMs) }
    }
    // Subtitle impor memakai offset penuh (dua arah). Baris utama = (teks, waktu per kata bila Karaoke).
    val lines: List<Pair<String, List<com.localify.app.domain.model.WordTiming>>> = if (cues.isNotEmpty()) {
        activeCues.value.map { it.text to (if (karaokeOn) it.words else emptyList()) }
    } else if (selection.embeddedKey != null) (if (embeddedDelay > 0L) delayedEmbedded else embedded).map { it to emptyList() } else emptyList()
    // Subtitle kedua memakai penundaan yang sama dengan subtitle impor utama (trek tertanam utama tidak punya offset dua arah).
    val secondaryLines: List<String> = if (secondaryCues.isEmpty()) emptyList()
    else SubtitleTimeline.active(secondaryCues, state.positionMs, if (cues.isEmpty() && selection.embeddedKey != null) 0L else selection.offsetMs).map { it.text }
    if (lines.isEmpty() && secondaryLines.isEmpty()) { androidx.compose.runtime.SideEffect { VideoUi.subtitleBounds.value = null }; return }
    val family = when (style.font) {
        com.localify.app.domain.video.SubtitleFont.SANS -> androidx.compose.ui.text.font.FontFamily.SansSerif
        com.localify.app.domain.video.SubtitleFont.SERIF -> androidx.compose.ui.text.font.FontFamily.Serif
        com.localify.app.domain.video.SubtitleFont.MONO -> androidx.compose.ui.text.font.FontFamily.Monospace
        com.localify.app.domain.video.SubtitleFont.CASUAL -> androidx.compose.ui.text.font.FontFamily.Cursive
    }
    BoxWithConstraints(modifier.fillMaxSize()) {
        // Jarak dari bawah layar: tepi bawah gambar video (letterbox di bawah gambar dilewati) ditambah persen tinggi GAMBAR; tanpa gambar, persen tinggi layar.
        val hPx = constraints.maxHeight.toFloat()
        val vis = picture?.let { androidx.compose.ui.geometry.Rect(it.left, it.top.coerceIn(0f, hPx), it.right, it.bottom.coerceIn(0f, hPx)) }
        val outsideDp = with(androidx.compose.ui.platform.LocalDensity.current) { (hPx - (vis?.bottom ?: hPx)).toDp() }
        val percentDp = (if (vis != null && vis.height > 1f) with(androidx.compose.ui.platform.LocalDensity.current) { vis.height.toDp() } else maxHeight) * (style.bottomPercent / 100f)
        val baseDp = outsideDp + percentDp
        // Saat bilah kontrol menutup dasar layar (liftDp), subtitle dinaikkan di atasnya hanya bila dasarnya masih di zona itu.
        val bottom = if (liftDp > 0 && baseDp < liftDp.dp) liftDp.dp + 6.dp else baseDp // tepat di atas zona kontrol, bukan ditambah persen lagi
        Column(
            Modifier.align(Alignment.BottomCenter).padding(bottom = bottom, start = 24.dp, end = 24.dp)
                // Batas teks (koordinat lapisan ini = lapisan gestur) agar gestur subtitle hanya bereaksi saat jari menyentuh teks.
                .reportBounds(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Urutan tampil: subtitle kedua/terjemahan SELALU di atas (semua gaya Romaji), lalu teks utama. Romaji: MATI = hanya asli; GANTI = Romaji menggantikan teks asli;
            // DI BAWAH = asli lalu Romaji tepat di bawahnya. Karaoke memakai waktu kata sumber (Romaji dipetakan lewat RomajiWords.map); baris tanpa Romaji tetap tampil asli.
            secondaryLines.forEach { line -> SubtitleLineText(line, emptyList(), live, 0L, style, family, scale * 0.85f, 1f) }
            lines.forEach { (text, words) ->
                val romaji = if (romajiStyle == RomajiStyle.OFF) null else remember(text, words, kanjiReader) { SubtitleRomaji.view(text, words, kanjiReader) }
                if (romajiStyle == RomajiStyle.REPLACE && romaji != null) {
                    SubtitleLineText(romaji.first, romaji.second, live, selection.offsetMs, style, family, scale, 1f, renderer)
                } else {
                    SubtitleLineText(text, words, live, selection.offsetMs, style, family, scale, 1f, renderer)
                    if (romajiStyle == RomajiStyle.BELOW && romaji != null) {
                        SubtitleLineText(romaji.first, romaji.second, live, selection.offsetMs, style, family, scale * 0.8f, 0.9f, renderer)
                    }
                }
            }
        }
    }
}

/** Satu baris subtitle (utama, kedua, atau Romaji). Tanpa [words] digambar biasa; dengan [words] kata yang sudah mulai disorot, sisanya redup. */
@Composable
private fun SubtitleLineText(
    text: String, words: List<com.localify.app.domain.model.WordTiming>, live: androidx.compose.runtime.State<Long>, offsetMs: Long,
    style: SubtitleStyle, family: androidx.compose.ui.text.font.FontFamily, lineScale: Float, alpha: Float,
    renderer: com.localify.app.domain.lyrics.KaraokeRenderer = com.localify.app.domain.lyrics.KaraokeRenderer.JUMP
) {
    val color = Color(style.color.argb).copy(alpha = alpha)
    val textStyle = TextStyle(
        fontSize = (style.sizeSp * lineScale).sp, lineHeight = (style.sizeSp * lineScale * 1.25f).sp, fontFamily = family,
        shadow = if (style.background == SubtitleBackground.NONE) Shadow(Color.Black, blurRadius = 6f) else null
    )
    val mod = Modifier.background(Color.Black.copy(alpha = style.background.alpha), RoundedCornerShape(4.dp)).padding(horizontal = 8.dp, vertical = 2.dp)
    if (words.isEmpty()) {
        Text(text, mod, color = color, textAlign = TextAlign.Center, style = textStyle)
        return
    }
    // Hanya indeks kata yang dibaca di sini, jadi hanya baris ini yang disusun ulang saat kata berganti (bukan tiap frame).
    // Renderer bersama (JUMP/SMOOTH); hanya state yang berubah (kata/isian terkuantisasi) yang menyusun ulang baris ini, bukan tiap frame.
    val ks by remember(words, offsetMs, renderer) {
        androidx.compose.runtime.derivedStateOf { com.localify.app.domain.lyrics.KaraokeFill.state(words, live.value - offsetMs, renderer).quantized() }
    }
    val dim = color.copy(alpha = color.alpha * 0.45f)
    val shown = remember(words, ks, color) { karaokeAnnotated(words, ks, color, dim) }
    Text(shown, mod, color = color, textAlign = TextAlign.Center, style = textStyle)
}

private fun Modifier.reportBounds(): Modifier = this.then(
    androidx.compose.ui.Modifier.onGloballyPositioned { VideoUi.subtitleBounds.value = it.boundsInParent() }
)

/** Menu subtitle: pilih (mati, trek tertanam, subtitle impor), impor berkas, geser waktu, dan gaya global. */
@Composable
fun SubtitleDialog(onDismiss: () -> Unit, startFolder: com.localify.app.domain.files.FolderRef? = null, viewModel: SubtitleViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val imported by viewModel.imported.collectAsStateWithLifecycle()
    val selection by viewModel.selection.collectAsStateWithLifecycle()
    val style by viewModel.style.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val linked by viewModel.linkedSong.collectAsStateWithLifecycle()
    val suggestion by viewModel.suggestion.collectAsStateWithLifecycle()
    val secondary by viewModel.secondaryPick.collectAsStateWithLifecycle()
    val karaoke by viewModel.karaoke.collectAsStateWithLifecycle()
    val romajiStyle by viewModel.romajiStyle.collectAsStateWithLifecycle()
    val renderer by viewModel.karaokeRenderer.collectAsStateWithLifecycle()
    val hasWords by viewModel.hasWordTiming.collectAsStateWithLifecycle()
    val kanjiReader by viewModel.kanjiReader.collectAsStateWithLifecycle()
    var showPicker by remember { mutableStateOf(false) }
    var showSongPicker by remember { mutableStateOf(false) }
    var secondaryOpen by remember { mutableStateOf(false) }
    // Ekspor .srt: pola sama dengan ekspor .lrc (CreateDocument); batal (uri null) tidak berbuat apa-apa.
    var exportId by remember { mutableStateOf<Long?>(null) }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val id = exportId; exportId = null
        if (uri != null && id != null) viewModel.exportSrt(id, uri)
    }
    if (showPicker) {
        // Pemilih dalam aplikasi: .srt, .vtt, .ass/.ssa, dan .smi; "Pemilih sistem" memakai petunjuk MIME subtitle.
        com.localify.app.feature.files.FilePickerDialog(
            title = "Pilih subtitle",
            startFolder = startFolder, // dibuka di folder video yang sedang diputar
            extensions = listOf("srt", "vtt", "ass", "ssa", "smi"),
            mimeHints = arrayOf("application/x-subrip", "text/vtt", "text/plain", "application/octet-stream"),
            onResult = { uris -> showPicker = false; uris.firstOrNull()?.let(viewModel::import) },
            onDismiss = { showPicker = false }
        )
    }
    if (showSongPicker) SongPickerDialog(viewModel) { showSongPicker = false }
    val off = !selection.enabled || (selection.subtitleId == null && selection.embeddedKey == null)
    // Pratinjau: layar lebar (landscape) = kolom kanan yang tetap terlihat seperti sampel Peningkat Video; layar sempit = tersemat di atas isi yang menggulir.
    val wide = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 600
    val preview: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit = {
        MenuGroup("Pratinjau") { SubtitlePreview(style, karaoke, romajiStyle, renderer, kanjiReader, wide) }
    }
    VideoMenuWindow(onDismiss = onDismiss, title = "Subtitle", right = if (wide) preview else null, rightPinned = wide, pinnedTop = if (wide) null else preview) {
        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(0.dp)) {
                suggestion?.let { s ->
                    Column(Modifier.fillMaxWidth().padding(bottom = 6.dp).background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(10.dp)).padding(10.dp)) {
                        Text("Mungkin lagu ini?", style = MaterialTheme.typography.labelLarge)
                        Text(listOfNotNull(s.title, s.artist).joinToString(" - "), style = MaterialTheme.typography.bodyMedium, maxLines = 2)
                        Text("Bila benar, liriknya jadi subtitle video ini.", style = MaterialTheme.typography.labelSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(onClick = viewModel::confirmSuggestion, contentPadding = COMPACT_BUTTON_PADDING) { Text("Ya, pakai lirik") }
                            TextButton(onClick = viewModel::rejectSuggestion, contentPadding = COMPACT_BUTTON_PADDING) { Text("Bukan") }
                        }
                    }
                }
                OptionRow("Mati", off) { viewModel.selectOff() }
                linked?.let { l ->
                    OptionRow(
                        if (l.synced) "Lirik: ${l.title}" else "Lirik: ${l.title} (tanpa waktu, tidak bisa dipakai)",
                        selection.enabled && selection.embeddedKey == LYRICS_SUBTITLE_KEY,
                        trailing = { SmallIconButton(viewModel::unlinkSong, "Putuskan tautan lagu") }
                    ) { if (l.synced) viewModel.selectLyrics() }
                }
                state.textTracks.forEach { t ->
                    OptionRow("${t.label} (tertanam)", selection.enabled && selection.embeddedKey == t.key) { viewModel.selectEmbedded(t.key) }
                }
                imported.forEach { s ->
                    OptionRow(s.name, selection.enabled && selection.subtitleId == s.id, trailing = {
                        SmallIconButton({ exportId = s.id; exportLauncher.launch(srtFileName(s.name)) }, "Ekspor .srt", Icons.Default.Save)
                        SmallIconButton({ viewModel.delete(s.id) }, "Hapus subtitle")
                    }) { viewModel.selectImported(s.id) }
                }
                // Subtitle kedua (mis. dua bahasa): tampil di atas subtitle utama. Hanya subtitle impor dan lirik lagu tertaut.
                if (!off && (imported.size > 1 || (imported.isNotEmpty() && linked?.synced == true) || (secondary != null))) {
                    // Subtitle kedua: lipat (tertutup bawaan) agar dialog pendek; ringkasannya selalu terlihat di baris judul.
                    val secondaryLabel = when {
                        secondary == null -> "Mati"
                        secondary?.lyrics == true -> "Lirik"
                        else -> imported.firstOrNull { it.id == secondary?.subtitleId }?.name ?: "Dipilih"
                    }
                    Row(Modifier.fillMaxWidth().clickable { secondaryOpen = !secondaryOpen }.padding(top = 8.dp, bottom = 2.dp).heightIn(min = 36.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Subtitle kedua", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        Text(secondaryLabel, Modifier.weight(1f).padding(start = 10.dp), maxLines = 1, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Icon(if (secondaryOpen) Icons.Default.ExpandLess else Icons.Default.ExpandMore, contentDescription = if (secondaryOpen) "Tutup" else "Buka", Modifier.size(20.dp))
                    }
                    if (secondaryOpen) {
                        OptionRow("Mati", secondary == null) { viewModel.clearSecondary() }
                        linked?.takeIf { it.synced }?.let { l ->
                            OptionRow("Lirik: ${l.title}", secondary?.lyrics == true) { viewModel.selectSecondaryLyrics() }
                        }
                        imported.forEach { s ->
                            OptionRow(s.name, secondary?.subtitleId == s.id) { viewModel.selectSecondaryImported(s.id) }
                        }
                        if (secondary != null && SecondarySubtitle.effective(secondary, selection.subtitleId, selection.embeddedKey == LYRICS_SUBTITLE_KEY) == null) {
                            Text("Sama dengan subtitle utama, tidak ditampilkan dua kali.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = { showPicker = true }, Modifier.weight(1f), contentPadding = COMPACT_BUTTON_PADDING) {
                        Icon(Icons.Default.FileOpen, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Impor berkas", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    }
                    if (linked == null) FilledTonalButton(onClick = { showSongPicker = true }, Modifier.weight(1f), contentPadding = COMPACT_BUTTON_PADDING) {
                        Icon(Icons.Default.MusicNote, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Lirik lagu", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    }
                }
                message?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }

                val embeddedSelected = selection.enabled && selection.subtitleId == null && selection.embeddedKey != null && selection.embeddedKey != LYRICS_SUBTITLE_KEY
                if (selection.enabled && (selection.subtitleId != null || selection.embeddedKey == LYRICS_SUBTITLE_KEY || embeddedSelected)) {
                    SectionHeader("Waktu (+ = lebih lambat)")
                    // Satu baris: -0,5 -0,1 [nilai, ketuk = atur ulang] +0,1 +0,5.
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        NudgeButton("-0,5") { viewModel.shiftOffset(-500) }
                        NudgeButton("-0,1") { viewModel.shiftOffset(-100) }
                        Text(
                            formatOffset(selection.offsetMs), style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.clickable(onClickLabel = "Atur ulang waktu", onClick = viewModel::resetOffset).padding(horizontal = 8.dp, vertical = 8.dp)
                        )
                        NudgeButton("+0,1") { viewModel.shiftOffset(100) }
                        NudgeButton("+0,5") { viewModel.shiftOffset(500) }
                    }
                    if (embeddedSelected) Text("Trek tertanam: hanya 0 sampai +5 dtk.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                DisplaySection(karaoke, romajiStyle, hasWords, viewModel::setKaraoke, viewModel::setRomajiStyle, renderer, viewModel::setKaraokeRenderer)
                StyleSection(style, viewModel::setStyle)
        }
    }
}

private val COMPACT_BUTTON_PADDING = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 6.dp)

/** Pilihan subtitle: satu baris ringkas (tinggi sekitar 40 dp) dengan tombol hapus 32 dp. */
@Composable
private fun OptionRow(label: String, selected: Boolean, trailing: @Composable (() -> Unit)? = null, onSelect: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 40.dp).selectable(selected = selected, role = Role.RadioButton, onClick = onSelect),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = null, modifier = Modifier.padding(end = 10.dp).size(20.dp))
        Text(label, Modifier.weight(1f), maxLines = 2, style = MaterialTheme.typography.bodyMedium)
        trailing?.invoke()
    }
}

/** Tombol hapus/putus tautan kecil (32 dp) untuk baris pilihan. */
@Composable
private fun SmallIconButton(onClick: () -> Unit, description: String, icon: androidx.compose.ui.graphics.vector.ImageVector = Icons.Default.Delete) {
    IconButton(onClick = onClick, modifier = Modifier.size(32.dp)) { Icon(icon, contentDescription = description, Modifier.size(18.dp)) }
}

/** Nama berkas ekspor: nama subtitle tanpa ekstensi subtitle, lalu .srt. */
private fun srtFileName(name: String): String =
    name.trim().replace(Regex("(?i)\\.(ass|ssa|srt|vtt|smi)$"), "").ifBlank { "subtitle" }.replace(Regex("[\\\\/:*?\"<>|]"), "_") + ".srt"

@Composable
private fun SectionHeader(title: String) {
    Text(title, Modifier.padding(top = 10.dp, bottom = 2.dp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
}

@Composable
private fun NudgeButton(label: String, onClick: () -> Unit) {
    TextButton(onClick = onClick, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp), modifier = Modifier.heightIn(min = 32.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge)
    }
}

/** Mode tampil (Normal/Karaoke) dan Romaji Jepang; global, hanya mengubah cara menggambar. Teks dan waktu subtitle tidak diubah. */
@Composable
private fun DisplaySection(
    karaoke: Boolean, romajiStyle: RomajiStyle, hasWords: Boolean, onKaraoke: (Boolean) -> Unit, onRomaji: (RomajiStyle) -> Unit,
    renderer: com.localify.app.domain.lyrics.KaraokeRenderer, onRenderer: (com.localify.app.domain.lyrics.KaraokeRenderer) -> Unit
) {
    SectionHeader("Tampilan (semua video)")
    ChipRow("Mode") {
        CompactChip("Normal", !karaoke) { onKaraoke(false) }
        CompactChip("Karaoke", karaoke) { onKaraoke(true) }
    }
    // Renderer Karaoke (global, sama dengan Music Lyrics): hanya relevan saat Karaoke menyala.
    if (karaoke) ChipRow("Renderer") {
        CompactChip("Lompat", renderer == com.localify.app.domain.lyrics.KaraokeRenderer.JUMP) { onRenderer(com.localify.app.domain.lyrics.KaraokeRenderer.JUMP) }
        CompactChip("Halus", renderer == com.localify.app.domain.lyrics.KaraokeRenderer.SMOOTH) { onRenderer(com.localify.app.domain.lyrics.KaraokeRenderer.SMOOTH) }
    }
    if (karaoke && !hasWords) Text("Tanpa waktu per kata: tampil biasa.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    // Romaji (Jepang dan Korea): Mati/Hidup; pilihan gaya hanya muncul saat Hidup. Subtitle kedua/terjemahan tetap tampil di semua pilihan.
    ChipRow("Romaji") {
        CompactChip("Mati", romajiStyle == RomajiStyle.OFF) { onRomaji(RomajiStyle.OFF) }
        CompactChip("Hidup", romajiStyle != RomajiStyle.OFF) { if (romajiStyle == RomajiStyle.OFF) onRomaji(RomajiStyle.BELOW) }
    }
    if (romajiStyle != RomajiStyle.OFF) ChipRow("Gaya") {
        CompactChip("Ganti asli", romajiStyle == RomajiStyle.REPLACE) { onRomaji(RomajiStyle.REPLACE) }
        CompactChip("Di bawah asli", romajiStyle == RomajiStyle.BELOW) { onRomaji(RomajiStyle.BELOW) }
    }
}

/** Gaya tampilan: lipat (tertutup bawaan agar dialog pendek); isinya satu baris per pengaturan. */
@Composable
private fun StyleSection(style: SubtitleStyle, onChange: (SubtitleStyle) -> Unit) {
    var open by remember { mutableStateOf(false) }
    HorizontalDivider(Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
    Row(
        Modifier.fillMaxWidth().clickable { open = !open }.padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("GAYA TAMPILAN (SEMUA VIDEO)", Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        Icon(if (open) Icons.Default.ExpandLess else Icons.Default.ExpandMore, contentDescription = if (open) "Tutup" else "Buka", Modifier.size(20.dp))
    }
    if (!open) return
    ChipRow("Ukuran") {
        SubtitleStyle.SIZES.forEachIndexed { i, s ->
            CompactChip(listOf("Kecil", "Sedang", "Besar", "Sangat besar")[i], style.sizeSp == s) { onChange(style.copy(sizeSp = s)) }
        }
    }
    ChipRow("Warna") {
        SubtitleColor.entries.forEach { c -> CompactChip(c.label, style.color == c) { onChange(style.copy(color = c)) } }
    }
    ChipRow("Huruf") {
        com.localify.app.domain.video.SubtitleFont.entries.forEach { f -> CompactChip(f.label, style.font == f) { onChange(style.copy(font = f)) } }
    }
    ChipRow("Latar") {
        SubtitleBackground.entries.forEach { b -> CompactChip(b.label, style.background == b) { onChange(style.copy(background = b)) } }
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Jarak", Modifier.width(CHIP_LABEL_WIDTH), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Slider(
            value = style.bottomPercent.toFloat(), onValueChange = { onChange(style.copy(bottomPercent = it.roundToInt())) },
            valueRange = 2f..30f, modifier = Modifier.weight(1f).height(32.dp)
        )
        Text("${style.bottomPercent}%", Modifier.width(36.dp), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.End)
    }
}

private val CHIP_LABEL_WIDTH = 52.dp

/** Satu baris pengaturan: label di kiri (52 dp) dan pilihan di kanan yang turun ke baris berikutnya bila tidak muat, jadi semua pilihan selalu terlihat. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun ChipRow(title: String, content: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.Top) {
        Text(title, Modifier.width(CHIP_LABEL_WIDTH).padding(top = 6.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        androidx.compose.foundation.layout.FlowRow(
            Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)
        ) { content() }
    }
}

/** Chip pendek (tinggi 28 dp) dengan teks kecil, agar satu baris pengaturan tidak setinggi chip standar. */
@Composable
private fun CompactChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(selected, onClick, { Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false) }, modifier = Modifier.height(30.dp))
}

private fun formatOffset(ms: Long): String {
    val sign = if (ms > 0) "+" else if (ms < 0) "-" else ""
    return "$sign${"%.1f".format(kotlin.math.abs(ms) / 1000f)} dtk"
}

/** Memilih lagu sendiri untuk dipasangkan dengan video (bila tidak ada usulan otomatis); liriknya jadi subtitle. */
@Composable
private fun SongPickerDialog(viewModel: SubtitleViewModel, onDismiss: () -> Unit) {
    val results by viewModel.searchResults.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    com.localify.app.core.window.ImmersiveAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pilih lagu") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                androidx.compose.material3.OutlinedTextField(
                    query, { query = it; viewModel.searchSongs(it) }, singleLine = true,
                    label = { Text("Judul atau artis") }, modifier = Modifier.fillMaxWidth()
                )
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    if (query.isNotBlank() && results.isEmpty()) {
                        Text("Tidak ada lagu yang cocok.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    results.forEach { s ->
                        Column(Modifier.fillMaxWidth().selectable(selected = false, role = Role.Button) { viewModel.linkManually(s.songKey); onDismiss() }.padding(vertical = 8.dp)) {
                            Text(s.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
                            s.artist?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1) }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Tutup") } }
    )
}

/**
 * Gestur di atas teks subtitle: geser mendatar = baris sebelumnya/berikutnya (subtitle impor dan lirik), geser tegak = pindah posisi, cubit = ukuran teks.
 * Perubahan posisi/ukuran tampil seketika lewat gaya sementara ([VideoUi.subtitleStyleOverride]) dan disimpan saat jari dilepas.
 */
@Composable
fun rememberSubtitleGestures(viewModel: SubtitleViewModel = hiltViewModel()): SubtitleGestureHandler = remember(viewModel) {
    object : SubtitleGestureHandler {
        private var active = false
        private var accBottom = 0f
        private var accSize = 0f

        private fun begin() {
            if (active) return
            active = true
            val st = VideoUi.subtitleStyleOverride.value ?: viewModel.style.value
            accBottom = st.bottomPercent.toFloat(); accSize = st.sizeSp.toFloat()
        }

        private fun publish() {
            val base = VideoUi.subtitleStyleOverride.value ?: viewModel.style.value
            VideoUi.subtitleStyleOverride.value = base.copy(bottomPercent = accBottom.roundToInt(), sizeSp = accSize.roundToInt())
        }

        override fun bounds() = VideoUi.subtitleBounds.value
        override fun onJump(direction: Int): Boolean = viewModel.jumpCue(direction)
        override fun onMove(deltaPercent: Float) { begin(); accBottom = (accBottom + deltaPercent).coerceIn(2f, 30f); publish() }
        override fun onScale(factor: Float) { begin(); accSize = (accSize * factor).coerceIn(10f, 40f); publish() }
        override fun onEnd() {
            VideoUi.subtitleStyleOverride.value?.let { viewModel.commitStyle(it) }
            active = false
        }
    }
}


private val PREVIEW_JA = listOf("ゆめ", "の", "空", "を", "とんで")
private val PREVIEW_KO = listOf("사랑해요 ", "영원히")
private const val PREVIEW_CYCLE_MS = 3600L

private fun previewWords(parts: List<String>, stepMs: Long) = parts.mapIndexed { i, t ->
    com.localify.app.domain.model.WordTiming(i * stepMs, (i + 1) * stepMs, t)
}

/**
 * Pratinjau gaya subtitle di latar putih (permintaan pengguna): baris contoh Jepang dan Korea (dengan waktu per kata, jadi Karaoke, Renderer, dan Romaji bisa dicoba) di bawah satu baris
 * subtitle kedua. Memakai penggambar baris yang sama dengan lapisan subtitle video; posisi ("Jarak"), ukuran, warna, huruf, dan latar mengikuti pengaturan seketika.
 * Karaoke berjalan berulang hanya selama dialog terbuka.
 */
@Composable
private fun SubtitlePreview(
    style: SubtitleStyle, karaoke: Boolean, romajiStyle: RomajiStyle, renderer: com.localify.app.domain.lyrics.KaraokeRenderer,
    kanjiReader: com.localify.app.domain.lyrics.KanjiReader, wide: Boolean
) {
    val cfg = androidx.compose.ui.platform.LocalConfiguration.current
    // Tinggi gambar video layar penuh 16:9 sebagai acuan: ukuran teks dan "Jarak" diskalakan sebanding dengan kotak pratinjau.
    val refHeightDp = minOf(cfg.screenWidthDp * 9f / 16f, cfg.screenHeightDp.toFloat()).coerceAtLeast(1f)
    val live = remember { androidx.compose.runtime.mutableLongStateOf(0L) }
    androidx.compose.runtime.LaunchedEffect(karaoke) {
        if (!karaoke) { live.longValue = 0L; return@LaunchedEffect }
        val t0 = androidx.compose.runtime.withFrameNanos { it }
        while (true) androidx.compose.runtime.withFrameNanos { live.longValue = ((it - t0) / 1_000_000L) % PREVIEW_CYCLE_MS }
    }
    val family = when (style.font) {
        com.localify.app.domain.video.SubtitleFont.SANS -> androidx.compose.ui.text.font.FontFamily.SansSerif
        com.localify.app.domain.video.SubtitleFont.SERIF -> androidx.compose.ui.text.font.FontFamily.Serif
        com.localify.app.domain.video.SubtitleFont.MONO -> androidx.compose.ui.text.font.FontFamily.Monospace
        com.localify.app.domain.video.SubtitleFont.CASUAL -> androidx.compose.ui.text.font.FontFamily.Cursive
    }
    val samples = remember {
        listOf(
            PREVIEW_JA.joinToString("") to previewWords(PREVIEW_JA, 500L),
            PREVIEW_KO.joinToString("") to previewWords(PREVIEW_KO, 800L)
        )
    }
    BoxWithConstraints(
        Modifier.padding(horizontal = 10.dp, vertical = 4.dp).fillMaxWidth().then(if (wide) Modifier.height(150.dp) else Modifier.aspectRatio(16f / 9f))
            .clip(RoundedCornerShape(8.dp)).background(Color.White)
    ) {
        val scale = maxHeight.value / refHeightDp
        Column(Modifier.align(Alignment.BottomCenter).padding(bottom = maxHeight * (style.bottomPercent / 100f), start = 8.dp, end = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            // Urutan sama dengan lapisan video: subtitle kedua di atas, lalu teks utama (dan Romaji sesuai gayanya).
            SubtitleLineText("Sample translation · Contoh terjemahan", emptyList(), live, 0L, style, family, scale * 0.85f, 1f)
            samples.forEach { (text, allWords) ->
                val words = if (karaoke) allWords else emptyList()
                val romaji = if (romajiStyle == RomajiStyle.OFF) null else remember(text, words, kanjiReader) { SubtitleRomaji.view(text, words, kanjiReader) }
                if (romajiStyle == RomajiStyle.REPLACE && romaji != null) {
                    SubtitleLineText(romaji.first, romaji.second, live, 0L, style, family, scale, 1f, renderer)
                } else {
                    SubtitleLineText(text, words, live, 0L, style, family, scale, 1f, renderer)
                    if (romajiStyle == RomajiStyle.BELOW && romaji != null) SubtitleLineText(romaji.first, romaji.second, live, 0L, style, family, scale * 0.8f, 0.9f, renderer)
                }
            }
        }
    }
    Text(
        "Contoh Jepang dan Korea; tidak mengubah subtitle video.",
        Modifier.padding(horizontal = 14.dp, vertical = 2.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}
