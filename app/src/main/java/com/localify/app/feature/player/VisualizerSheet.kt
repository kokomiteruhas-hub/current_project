package com.localify.app.feature.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.filled.Close
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localify.app.domain.playback.BarForm
import com.localify.app.domain.playback.BarsDesign
import com.localify.app.domain.playback.BassResolution
import com.localify.app.domain.playback.ColorMode
import com.localify.app.domain.playback.LiveColor
import com.localify.app.domain.playback.PowerSource
import com.localify.app.domain.playback.VisualizerBackground
import com.localify.app.domain.playback.VisualizerIntensity
import com.localify.app.domain.playback.VisualizerPalette
import com.localify.app.domain.playback.VisualizerPlayer
import com.localify.app.domain.playback.VisualizerPosition
import com.localify.app.domain.playback.VisualizerSettings
import com.localify.app.domain.playback.VisualizerSize
import com.localify.app.domain.playback.VisualizerSlot
import com.localify.app.domain.playback.VisualizerStyle
import com.localify.app.domain.playback.effectiveLowPower
import com.localify.app.domain.playback.powerStatusText

/** Tombol kecil bulat untuk membuka panel visualizer; ditempel di sudut sampul atau kotak video. */
@Composable
fun VisualizerChip(onClick: () -> Unit, modifier: Modifier = Modifier) {
    IconButton(onClick = onClick, modifier = modifier.padding(6.dp).size(36.dp).background(Color.Black.copy(alpha = 0.5f), CircleShape)) {
        Icon(Icons.Default.GraphicEq, contentDescription = "Visualizer", tint = Color.White)
    }
}

/**
 * Ikon Visualizer PEMUTAR VIDEO (kotak Sedang Diputar): ketuk = ON/OFF langsung, tahan = pengaturan/pemilihan gaya. Ikon berwarna aktif ([active])
 * mengikuti status sebenarnya. combinedClickable: tahan TIDAK memicu ketuk. Ikon musik tetap [VisualizerChip] (ketuk membuka pengaturan).
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun VideoVisualizerChip(active: Boolean, onToggle: () -> Unit, onLongPress: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier.padding(6.dp).size(36.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.5f))
            .combinedClickable(onClickLabel = "Visualizer hidup/mati", onLongClickLabel = "Pengaturan Visualizer", onClick = onToggle, onLongClick = onLongPress),
        contentAlignment = androidx.compose.ui.Alignment.Center
    ) {
        Icon(Icons.Default.GraphicEq, contentDescription = if (active) "Visualizer hidup" else "Visualizer mati", tint = if (active) MaterialTheme.colorScheme.primary else Color.White)
    }
}

/** Nama gaya yang jelas dalam bahasa Indonesia (nilai tersimpan tidak berubah). */
private fun styleLabel(s: VisualizerStyle) = when (s) {
    VisualizerStyle.OFF -> "Mati"
    VisualizerStyle.BARS -> "Batang"
    VisualizerStyle.WAVEFORM -> "Gelombang"
    VisualizerStyle.CIRCULAR -> "Lingkaran"
    VisualizerStyle.AMBIENT -> "Ambient"
    else -> s.label // 15 gaya tambahan memakai nama pada enum (Spectrum, Fire, Galaxy, dst.)
}

/** Nama "Detail bass" yang mudah dipahami; angka FFT jadi keterangan. Keempat mode tetap sama. */
private fun bassLabel(b: BassResolution) = when (b) {
    BassResolution.FFT_1024 -> "Cepat (1024)"
    BassResolution.FFT_2048 -> "Seimbang (2048)"
    BassResolution.FFT_4096 -> "Detail (4096)"
    BassResolution.COMBINED -> "Gabungan"
}

/**
 * Pengaturan visualizer sebagai JENDELA (bukan lembar bawah), seperti Equalizer: tinggi mengikuti layar (maks. 92%), lebar maks. 760 dp, latar hanya sedikit
 * digelapkan agar visualizer di belakangnya tetap terlihat, dan pratinjau langsung di dalamnya. Potret: pratinjau menempel di atas, isi menggulir seminimal mungkin;
 * lanskap/layar lebar: dua kolom (dasar di kiri, warna dan tempat di kanan). Pengaturan inti di layar pertama; hal teknis dilipat di "Lanjutan".
 * Pengaturan Musik dan Video terpisah; hemat daya, detail bass, sinkron suara, dan respons dentuman dipakai bersama.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun VisualizerSheet(
    player: VisualizerPlayer, onDismiss: () -> Unit, positionLocked: Boolean = false, artworkPath: String? = null,
    viewModel: VisualizerViewModel = hiltViewModel()
) {
    val s by viewModel.settings(player).collectAsStateWithLifecycle()
    val saver by viewModel.batterySaver.collectAsStateWithLifecycle()
    var more by rememberSaveable { mutableStateOf(false) }
    fun update(n: VisualizerSettings) = viewModel.set(player, n)
    // Nilai ukuran sementara selama slider digeser: pratinjau memakainya, tersimpan di-debounce (lihat SizeSlider).
    var liveSize by remember { mutableStateOf<VisualizerSize?>(null) }
    val sv = liveSize?.let { s.copy(size = it) } ?: s
    // Posisi dikunci bila tata letak yang menentukannya: Batang/Gelombang di Video (otomatis menurut orientasi dan gambar) atau strip di halaman Lirik.
    val posLocked = positionLocked || (player == VisualizerPlayer.VIDEO && (s.style == VisualizerStyle.BARS || s.style == VisualizerStyle.WAVEFORM || com.localify.app.domain.playback.PremiumStyles.usesVideoStrip(s.style)))
    val lowPower = effectiveLowPower(s.powerSource, s.powerManualOn, saver)
    val maxH = (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * 0.92f).dp
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        com.localify.app.core.window.ImmersiveWindowEffect()
        // Latar hanya sedikit digelapkan supaya visualizer di belakang jendela tetap terlihat.
        val window = (androidx.compose.ui.platform.LocalView.current.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window
        androidx.compose.runtime.SideEffect { window?.setDimAmount(0.4f) }
        Surface(Modifier.fillMaxWidth(0.96f).widthIn(max = 760.dp).heightIn(max = maxH), shape = MaterialTheme.shapes.extraLarge, color = com.localify.app.core.window.windowContainer(MaterialTheme.colorScheme.surfaceContainerLow, com.localify.app.domain.ui.WindowRole.OVERLAY), contentColor = com.localify.app.core.window.windowContent(MaterialTheme.colorScheme.onSurface), tonalElevation = 0.dp) {
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalMinimumInteractiveComponentSize provides 36.dp) {
                Column {
                    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (player == VisualizerPlayer.MUSIC) "Visualizer musik" else "Visualizer video",
                            style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f)
                        )
                        if (lowPower) Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer) {
                            Text("Hemat daya", Modifier.padding(horizontal = 10.dp, vertical = 3.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
                        }
                        IconButton(onClick = onDismiss, modifier = Modifier.size(44.dp)) { Icon(Icons.Default.Close, contentDescription = "Tutup") }
                    }
                    val basics: @Composable () -> Unit = {
                        Group("Gaya") {
                            Choices(VisualizerStyle.entries.map { styleLabel(it) }, VisualizerStyle.entries.indexOf(s.style)) {
                                val ns = VisualizerStyle.entries[it]
                                update(s.copy(style = ns, position = VisualizerPosition.resolve(player, ns, s.position)))
                            }
                        }
                        // Gabungan gaya hanya di Video: Ambient (cahaya tepi layar) menyala bersama gaya utama dengan warna yang sama. Musik tetap satu gaya.
                        if (player == VisualizerPlayer.VIDEO && s.style != VisualizerStyle.OFF && s.style != VisualizerStyle.AMBIENT) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("Tambahkan Ambient", style = MaterialTheme.typography.bodyMedium)
                                    Text("Cahaya tepi layar bersama gaya ini; warna ikut pengaturan di bawah.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Switch(checked = s.ambientAlso, onCheckedChange = { update(s.copy(ambientAlso = it)) })
                            }
                        }
                        if (s.style == VisualizerStyle.BARS) Group("Bentuk") {
                            Choices(BarForm.entries.map { it.label }, BarForm.entries.indexOf(BarForm.of(s))) { update(BarForm.entries[it].applyTo(s)) }
                        }
                        if (s.style != VisualizerStyle.OFF && s.position != VisualizerPosition.AROUND && s.position != VisualizerPosition.BACKGROUND && s.position != VisualizerPosition.EDGE) {
                            SizeSlider(s.size, onLive = { liveSize = it }) { update(s.copy(size = it)) }
                        }
                    }
                    val look: @Composable () -> Unit = {
                        if (s.style != VisualizerStyle.OFF) {
                            ColorSection(player, s, showReflection = s.style == VisualizerStyle.BARS && s.design == BarsDesign.AURORA, ::update)
                            PlaceSection(player, s, posLocked, ::update)
                            Row(
                                Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable { more = !more }.padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Lanjutan", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                Icon(if (more) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown, contentDescription = if (more) "Tutup lanjutan" else "Buka lanjutan")
                            }
                            AnimatedVisibility(more) { AdvancedSection(s, saver, ::update) }
                        }
                    }
                    BoxWithConstraints(Modifier.weight(1f, fill = false)) {
                        if (maxWidth >= 600.dp) {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) { Preview(player, sv, artworkPath, 88.dp); basics() }
                                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) { look() }
                            }
                        } else {
                            Column {
                                Preview(player, sv, artworkPath, 96.dp)
                                Column(
                                    Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 14.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) { basics(); look() }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Pratinjau langsung dengan renderer yang sama; tingginya mengikuti slider ukuran sehingga perubahan ukuran, bentuk, dan warna langsung terlihat. */
@Composable
private fun Preview(player: VisualizerPlayer, s: VisualizerSettings, artworkPath: String?, height: androidx.compose.ui.unit.Dp = 120.dp) {
    Box(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).height(height)
            .clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        if (s.style == VisualizerStyle.OFF) {
            Text("Visualizer mati", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            VisualizerOverlay(
                player = player, slot = VisualizerSlot.BELOW_COVER, playing = true, fallbackColor = MaterialTheme.colorScheme.primary,
                artworkPath = artworkPath, preview = true,
                heightOverride = s.size.stripDp.coerceIn(40f, (height.value - 16f).coerceAtLeast(40f)).dp, modifier = Modifier.padding(horizontal = 10.dp)
            )
        }
    }
}

@Composable
private fun Group(title: String, trailing: String? = null, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            if (trailing != null) Text(trailing, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
        content()
    }
}

/** Pilihan tunggal yang membungkus ke baris berikutnya (tidak digulir ke samping, jadi tidak ada pilihan yang terpotong). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Choices(items: List<String>, selected: Int, enabled: Boolean = true, onSelect: (Int) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        items.forEachIndexed { i, label -> FilterChip(selected == i, { onSelect(i) }, { Text(label) }, enabled = enabled) }
    }
}

/**
 * Ukuran sebagai slider (0..100, langkah [VisualizerSize.STEP]): 0 = Kecil, sekitar 50 = Sedang, 75 = Besar lama, 100 = maksimum baru. Berlaku langsung
 * dan tersimpan; ukuran efektif dibatasi tata letak bila ruang kurang. Nilai lokal dipakai selama digeser agar jempol tidak melompat.
 */
@Composable
private fun SizeSlider(size: VisualizerSize, onLive: (VisualizerSize?) -> Unit, onChange: (VisualizerSize) -> Unit) {
    // Nilai thumb = state lokal (satu-satunya sumber selama drag). Slider memakai `steps` bawaan sehingga thumb, label, dan nilai tersimpan selalu kelipatan STEP
    // (tidak ada lompatan saat dilepas). Penyimpanan di-debounce (bukan tiap langkah: satu simpan menulis belasan kunci dan memancarkan ulang seluruh pengaturan),
    // pratinjau mengikuti nilai lokal lewat [onLive]. Emisi pengaturan yang basi setelah dilepas diabaikan sampai nilai yang kita tulis kembali (atau batas waktu).
    var value by remember { mutableStateOf(size.pct.toFloat()) }
    var dragging by remember { mutableStateOf(false) }
    var inFlight by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(size.pct) {
        if (dragging) return@LaunchedEffect
        val f = inFlight
        if (f != null) { if (size.pct == f) { inFlight = null; onLive(null) }; return@LaunchedEffect }
        value = size.pct.toFloat()
    }
    LaunchedEffect(inFlight) {
        if (inFlight == null) return@LaunchedEffect
        kotlinx.coroutines.delay(1000) // gema tak kunjung datang: percayai pengaturan tersimpan
        inFlight = null; onLive(null); value = size.pct.toFloat()
    }
    val pending = value.toInt()
    LaunchedEffect(pending, dragging) {
        if (!dragging || pending == size.pct) return@LaunchedEffect
        kotlinx.coroutines.delay(180) // debounce saat drag: simpan hanya setelah jari berhenti sejenak
        inFlight = pending; onChange(VisualizerSize(pending))
    }
    Group("Ukuran", VisualizerSize(pending).label) {
        Slider(
            value = value,
            onValueChange = { dragging = true; value = it; onLive(VisualizerSize(it.toInt())) },
            onValueChangeFinished = {
                dragging = false
                val p = value.toInt()
                if (p != size.pct) { inFlight = p; onChange(VisualizerSize(p)) } // simpan nilai akhir seketika
                else onLive(null)
            },
            valueRange = 0f..100f,
            steps = 100 / VisualizerSize.STEP - 1
        )
    }
}

/** Warna: mode (Palet, Dari sampul, Manual), sampel palet berwarna atau slider hue, dan Pantulan (hanya Kapsul di Musik). */
@Composable
private fun ColorSection(player: VisualizerPlayer, s: VisualizerSettings, showReflection: Boolean, update: (VisualizerSettings) -> Unit) {
    val modes = ColorMode.options(player)
    Group("Warna") {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Choices(modes.map { it.label }, modes.indexOf(s.colorMode)) { update(s.copy(colorMode = modes[it])) }
            when (s.colorMode) {
                ColorMode.PALETTE, ColorMode.COVER -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        VisualizerPalette.entries.forEach { p ->
                            val sel = s.palette == p
                            Box(
                                Modifier.size(36.dp).clip(CircleShape)
                                    .background(Brush.linearGradient(listOf(Color(p.low.r, p.low.g, p.low.b), Color(p.high.r, p.high.g, p.high.b))))
                                    .border(BorderStroke(if (sel) 3.dp else 1.dp, if (sel) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outlineVariant), CircleShape)
                                    .clickable { update(s.copy(palette = p)) }
                            )
                        }
                    }
                    Text(
                        if (s.colorMode == ColorMode.COVER) "Di atas sampul memakai warna sampul; di tempat lain memakai palet ${s.palette.label}."
                        else "Palet ${s.palette.label}",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                ColorMode.DYNAMIC -> Text(
                    "Warna berganti sendiri selama pemutaran (satu putaran penuh tiap ${LiveColor.CYCLE_S.toInt()} detik).",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                ColorMode.FREQUENCY -> {
                    // Pita contoh: frekuensi rendah (kiri) = merah sampai tinggi (kanan) = ungu, urutan spektrum cahaya tampak.
                    Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(Brush.horizontalGradient(List(10) { Color.hsv(LiveColor.spectrumHue(it / 9f), 0.85f, 0.95f) })))
                    Text(
                        "Warna mengikuti frekuensi suara yang dominan: bass = merah, nada tinggi = ungu.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                ColorMode.MANUAL -> {
                    var hue by remember(s.manualHue) { mutableStateOf(s.manualHue.toFloat()) }
                    Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(Brush.horizontalGradient(List(7) { Color.hsv(it * 60f, 0.85f, 0.95f) })))
                    Slider(value = hue, onValueChange = { hue = it }, valueRange = 0f..359f, onValueChangeFinished = { update(s.copy(manualHue = hue.toInt())) })
                }
            }
            if (showReflection && player == VisualizerPlayer.MUSIC) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Pantulan", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Switch(checked = s.reflection, onCheckedChange = { update(s.copy(reflection = it)) })
                }
            }
        }
    }
}

/** Tempat: posisi (redup bila ditentukan tata letak) dan latar. */
@Composable
private fun PlaceSection(player: VisualizerPlayer, s: VisualizerSettings, posLocked: Boolean, update: (VisualizerSettings) -> Unit) {
    val posOptions = VisualizerPosition.options(player, s.style)
    if (posOptions.size > 1) Group(if (posLocked) "Posisi · otomatis menurut layar" else "Posisi") {
        Choices(posOptions.map { it.labelFor(player) }, posOptions.indexOf(s.position), enabled = !posLocked) { update(s.copy(position = posOptions[it])) }
    }
    Group("Latar") {
        Choices(VisualizerBackground.entries.map { it.label }, VisualizerBackground.entries.indexOf(s.background)) { update(s.copy(background = VisualizerBackground.entries[it])) }
    }
}

/** Pengaturan lanjutan: tampilan batang, kepekaan gerak, sinkron suara, hemat daya, dan detail bass. */
@Composable
private fun AdvancedSection(s: VisualizerSettings, batterySaver: Boolean, update: (VisualizerSettings) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        val op = VisualizerSettings.OPACITY_OPTIONS
        Group("Transparansi") { Choices(op.map { "$it%" }, op.indexOf(s.opacityPct)) { update(s.copy(opacityPct = op[it])) } }
        Group("Kekuatan gerak") { Choices(VisualizerIntensity.entries.map { it.label }, VisualizerIntensity.entries.indexOf(s.intensity)) { update(s.copy(intensity = VisualizerIntensity.entries[it])) } }
        Group("Respons dentuman") { Choices(VisualizerIntensity.entries.map { it.label }, VisualizerIntensity.entries.indexOf(s.thump)) { update(s.copy(thump = VisualizerIntensity.entries[it])) } }
        val dl = VisualizerSettings.DELAY_OPTIONS
        Group("Sinkron suara") {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Choices(dl.map { "$it ms" }, dl.indexOf(s.delayMs)) { update(s.copy(delayMs = dl[it])) }
                Text("Naikkan bila gerak visualizer mendahului musik.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Group("Hemat daya") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Choices(PowerSource.entries.map { it.label }, PowerSource.entries.indexOf(s.powerSource)) { update(s.copy(powerSource = PowerSource.entries[it])) }
                if (s.powerSource == PowerSource.MANUAL) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Aktifkan hemat daya", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Switch(checked = s.powerManualOn, onCheckedChange = { update(s.copy(powerManualOn = it)) })
                    }
                }
                Text(powerStatusText(s.powerSource, s.powerManualOn, batterySaver), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Group("Detail bass") {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Choices(BassResolution.entries.map { bassLabel(it) }, BassResolution.entries.indexOf(s.bassRes)) { update(s.copy(bassRes = BassResolution.entries[it])) }
                Text("Detail lebih tinggi memperjelas nada bass tetapi sedikit lebih lambat bereaksi.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (s.bassRes != BassResolution.DEFAULT) TextButton(onClick = { update(s.copy(bassRes = BassResolution.DEFAULT)) }) { Text("Kembalikan ke bawaan") }
            }
        }
    }
}
