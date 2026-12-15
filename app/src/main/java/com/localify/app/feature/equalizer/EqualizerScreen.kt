package com.localify.app.feature.equalizer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localify.app.core.design.Spacing
import com.localify.app.domain.model.AudioEffectsState
import com.localify.app.domain.model.EffectState
import com.localify.app.domain.model.EqualizerStatus
import com.localify.app.domain.playback.AudioEffectLevels
import com.localify.app.domain.playback.SpatialMode
import com.localify.app.domain.playback.SurroundLevel
import com.localify.app.navigation.LocalAppNavigator
import com.localify.app.playback.MonoAudioStatus

/** Halaman penuh Equalizer (dari navigasi). Isi sama dengan jendela, hanya dengan penjelasan lengkap. */
@Composable
fun EqualizerScreen(viewModel: EqualizerViewModel = hiltViewModel()) {
    val navigator = LocalAppNavigator.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = navigator::back) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
            }
            Text("Equalizer", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            MasterSwitch(viewModel)
        }
        EqualizerContent(viewModel, compact = false)
    }
}

/**
 * Equalizer sebagai jendela melayang (dari pemutar musik dan video): tanpa pindah layar. Tinggi mengikuti layar (maks. 92%), lebar maks. 760 dp.
 * Saklar "Efek suara" ada di judul; band berupa lima slider vertikal berdampingan, sehingga seluruh kontrol utama muat tanpa gulir panjang.
 * Layar lebar (lanskap) memakai dua kolom.
 */
@Composable
fun EqualizerDialog(onDismiss: () -> Unit, viewModel: EqualizerViewModel = hiltViewModel()) {
    val maxH = (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * 0.92f).dp
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
    ) {
        com.localify.app.core.window.ImmersiveWindowEffect()
        Surface(
            Modifier.fillMaxWidth(0.96f).widthIn(max = 760.dp).heightIn(max = maxH),
            shape = MaterialTheme.shapes.extraLarge,
            // Permukaan sama dengan lembar menu Lirik (hitam-kelabu tema), tanpa nada elevasi.
            color = com.localify.app.core.window.windowContainer(MaterialTheme.colorScheme.surfaceContainerLow, com.localify.app.domain.ui.WindowRole.SHEET), contentColor = com.localify.app.core.window.windowContent(MaterialTheme.colorScheme.onSurface), tonalElevation = 0.dp
        ) {
            Column {
                Row(Modifier.fillMaxWidth().padding(start = Spacing.md, end = Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
                    Text("Equalizer", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    MasterSwitch(viewModel)
                    IconButton(onClick = onDismiss, modifier = Modifier.size(44.dp)) { Icon(Icons.Default.Close, contentDescription = "Tutup") }
                }
                EqualizerContent(viewModel, compact = true, modifier = Modifier.weight(1f, fill = false))
            }
        }
    }
}

/** Saklar induk "Efek suara": menahan semua efek Localify sementara; pilihan masing-masing tetap tersimpan. */
@Composable
private fun MasterSwitch(viewModel: EqualizerViewModel) {
    val effects by viewModel.effects.collectAsStateWithLifecycle()
    Text("Efek suara", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Switch(checked = effects.master, onCheckedChange = viewModel::setMasterEnabled, modifier = Modifier.padding(horizontal = Spacing.sm))
}

@Composable
private fun EqualizerContent(viewModel: EqualizerViewModel, compact: Boolean, modifier: Modifier = Modifier) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val effects by viewModel.effects.collectAsStateWithLifecycle()
    val mono by viewModel.mono.collectAsStateWithLifecycle()
    val surround by viewModel.surround.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    // Status Mono audio sistem dibaca ulang tiap layar dibuka kembali (pengguna mungkin baru mengubahnya di Pengaturan).
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(owner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) viewModel.refreshMono() }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    val notices: @Composable () -> Unit = {
        if (mono == MonoAudioStatus.ON) Notice(
            "Mono audio sistem AKTIF: kiri-kanan digabung, Spasial tidak terdengar dan suara bisa terasa tipis.", "Buka"
        ) { runCatching { context.startActivity(android.content.Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) } }
        else if (mono == MonoAudioStatus.UNKNOWN && !compact) Notice("Status Mono audio sistem tidak dapat dibaca. Bila suara terasa tipis, periksa Pengaturan > Aksesibilitas > Mono audio.")
        if (effects.master && effects.spatial.available && effects.spatial.enabled && surround != SurroundLevel.OFF) Notice(
            "Spasial dan Spasial 3D menyala bersamaan; pelebaran bisa berlebihan. Pilih salah satu."
        )
    }
    val eqBlock: @Composable (Dp) -> Unit = { bandH -> EqualizerBlock(viewModel, state, effects.master, compact, bandH) }
    val fxBlock: @Composable (Boolean) -> Unit = { single -> EffectsBlock(effects, viewModel, surround, compact, single) }

    // Ukuran sentuh minimum komponen 36 dp (bawaan 48 dp) agar baris saklar, chip, dan tombol lebih ringkas; lebar tetap besar.
    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalMinimumInteractiveComponentSize provides 36.dp) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val bounded = maxHeight < Dp.Infinity
        val wide = bounded && maxWidth >= 600.dp
        // Tinggi slider band mengikuti ruang: dikurangi tinggi bagian lain (judul, preset, label), dibatasi 88..140 dp.
        val chrome = if (wide) 160.dp else 430.dp
        val bandH = if (bounded) (maxHeight - chrome).coerceIn(80.dp, 120.dp) else 120.dp
        // Cukup lebar (lanskap/tablet): tiap efek satu baris (judul, slider, nilai, saklar); sempit: dua baris.
        val paneW = if (wide) maxWidth / 2 else maxWidth
        val single = paneW - Spacing.sm * 2 - Spacing.md * 2 >= 250.dp
        when {
            // Lanskap/lebar: dua kolom, tiap kolom menggulir sendiri bila perlu.
            wide -> Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.sm), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) { notices(); eqBlock(bandH) }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) { fxBlock(single) }
            }
            else -> Column(
                (if (bounded) Modifier.verticalScroll(rememberScrollState()) else Modifier).padding(horizontal = Spacing.sm).padding(bottom = Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) { notices(); eqBlock(bandH); fxBlock(single) }
        }
    }
    }
}

/** Kartu pembungkus bagian (radius dan jarak seragam). */
@Composable
private fun Card(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceVariant) {
        Column(Modifier.padding(horizontal = Spacing.md, vertical = Spacing.xs)) { content() }
    }
}

@Composable
private fun Notice(text: String, actionLabel: String? = null, onAction: (() -> Unit)? = null) {
    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.secondaryContainer) {
        Row(Modifier.padding(start = Spacing.md, top = 2.dp, bottom = 2.dp, end = Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
            Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
            if (actionLabel != null && onAction != null) TextButton(onClick = onAction) { Text(actionLabel) }
        }
    }
}

/** Equalizer: saklar, preset, reset, preamp otomatis, lima band vertikal, dan "Pertahankan keras suara". */
@Composable
private fun EqualizerBlock(viewModel: EqualizerViewModel, state: com.localify.app.domain.model.EqualizerState, master: Boolean, compact: Boolean, bandH: Dp) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    when (state.status) {
        EqualizerStatus.NotReady -> Card { Text("Putar sebuah lagu terlebih dahulu agar equalizer aktif (efek menempel pada sesi audio pemutar).", color = muted, style = MaterialTheme.typography.bodyMedium) }
        EqualizerStatus.Unsupported -> Card { Text("Equalizer tidak tersedia di perangkat ini (efek audio tidak disediakan oleh driver/perangkat).", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
        EqualizerStatus.Ready -> Card {
            val active = state.enabled && master
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Equalizer", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Preamp " + (if (state.preampDb < 0f) "%.1f dB".format(state.preampDb) else "0 dB"),
                    Modifier.weight(1f).padding(start = Spacing.sm), style = MaterialTheme.typography.labelSmall, color = muted, maxLines = 1
                )
                TextButton(onClick = viewModel::resetBands, contentPadding = PaddingValues(horizontal = Spacing.sm)) { Text(if (compact) "Reset" else "Reset ke datar") }
                Switch(checked = state.enabled, onCheckedChange = viewModel::setEnabled, enabled = master)
            }
            if (state.presets.isNotEmpty()) PresetMenu(state.presets, state.currentPreset, active) { viewModel.usePreset(it) }
            // Lima band berdampingan: nilai dB di atas, slider vertikal, frekuensi di bawah.
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                state.bands.forEach { band ->
                    // Selama digeser, jempol mengikuti jari; nilai yang tampil adalah nilai aktual yang diterima driver (dibaca ulang).
                    var drag by remember(band.index) { mutableStateOf<Float?>(null) }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("%+.1f".format(band.levelMillibel / 100f), style = MaterialTheme.typography.labelMedium, color = if (active) MaterialTheme.colorScheme.primary else muted)
                        VerticalSlider(
                            value = drag ?: band.levelMillibel.toFloat(),
                            onValueChange = { drag = it; viewModel.setBandLevel(band.index, it.toInt()) },
                            onValueChangeFinished = { drag = null; viewModel.commitBands() },
                            valueRange = state.minLevel.toFloat()..state.maxLevel.toFloat(),
                            enabled = active,
                            length = bandH
                        )
                        Text(frequencyLabel(band.centerFreqHz), style = MaterialTheme.typography.labelSmall, color = muted, textAlign = TextAlign.Center)
                    }
                }
            }
            // Satu baris yang bisa diketuk seluruhnya (area sentuh lebar, tinggi ringkas).
            Row(
                Modifier.fillMaxWidth().height(32.dp).clip(MaterialTheme.shapes.small).toggleable(value = state.keepLoudness, enabled = active, role = androidx.compose.ui.semantics.Role.Switch, onValueChange = viewModel::setKeepLoudness),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Pertahankan keras suara", style = MaterialTheme.typography.bodyMedium, color = if (active) MaterialTheme.colorScheme.onSurface else muted)
                    if (!compact) Text("Preamp 3 dB lebih ringan: lebih keras, tetapi lagu yang sudah keras lebih mudah pecah. Tidak dapat menjamin bebas pecah pada efek perangkat sesudahnya.", style = MaterialTheme.typography.bodySmall, color = muted)
                }
                Switch(checked = state.keepLoudness, onCheckedChange = null, enabled = active)
            }
        }
    }
}

/** Slider vertikal (nilai tinggi di atas) dengan area sentuh selebar 48 dp. Hanya tampilan; logika sama dengan slider horizontal. */
@Composable
private fun VerticalSlider(
    value: Float, onValueChange: (Float) -> Unit, onValueChangeFinished: () -> Unit,
    valueRange: ClosedFloatingPointRange<Float>, enabled: Boolean, length: Dp
) {
    Box(Modifier.size(width = 48.dp, height = length)) {
        Slider(
            value = value, onValueChange = onValueChange, onValueChangeFinished = onValueChangeFinished,
            valueRange = valueRange, enabled = enabled,
            modifier = Modifier.fillMaxSize()
                .graphicsLayer { rotationZ = 270f; transformOrigin = TransformOrigin(0f, 0f) }
                .layout { measurable, constraints ->
                    val p = measurable.measure(Constraints(minWidth = constraints.minHeight, maxWidth = constraints.maxHeight, minHeight = constraints.minWidth, maxHeight = constraints.maxWidth))
                    layout(p.height, p.width) { p.place(-p.width, 0) }
                }
        )
    }
}

private fun frequencyLabel(hz: Int): String = if (hz >= 1000) "%.1fk".format(hz / 1000f).replace(".0k", "k") else "$hz"

/** Bass, Spasial, Penguat volume, dan Spasial 3D dalam satu kartu ringkas. */
@Composable
private fun EffectsBlock(effects: AudioEffectsState, viewModel: EqualizerViewModel, surround: SurroundLevel, compact: Boolean, single: Boolean) {
    if (!effects.ready) return
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Card {
        EffectLine(
            "Bass", effects.bass, AudioEffectLevels.percentLabel(effects.bass.value), AudioEffectLevels.STRENGTH_MAX.toFloat(), effects.master,
            if (compact) null else "Filter digital Localify sampai +12 dB, terdengar di semua keluaran. Berdiri sendiri: tidak menyalakan atau mengubah Equalizer. Puncak bass dibatasi khusus pada bagian bass. Bila terdengar kresek, turunkan kekuatan atau matikan Spasial dan Penguat volume.",
            viewModel::setBassEnabled, viewModel::setBassStrength, single = single
        )
        EffectLine(
            "Spasial", effects.spatial, AudioEffectLevels.percentLabel(effects.spatial.value), AudioEffectLevels.STRENGTH_MAX.toFloat(), effects.master,
            if (compact) null else "Melebarkan kesan ruang suara. Paling terasa di headphone.",
            viewModel::setSpatialEnabled, viewModel::setSpatialStrength, single = single
        ) {
            if (effects.spatialModes.size > 1) Row(verticalAlignment = Alignment.CenterVertically) {
                if (single) Spacer(Modifier.width(92.dp))
                SegmentedRow(effects.spatialModes.map { SpatialMode.label(it) }, effects.spatialModes.indexOf(effects.spatialMode), effects.spatial.enabled && effects.master) { viewModel.setSpatialMode(effects.spatialModes[it]) }
            }
        }
        EffectLine(
            "Penguat volume", effects.loudness, AudioEffectLevels.gainLabel(effects.loudness.value), AudioEffectLevels.LOUDNESS_MAX_MB.toFloat(), effects.master,
            if (compact) null else "Menaikkan volume di atas batas biasa (sampai +10 dB). Suara bisa pecah dan terlalu keras bagi telinga dan speaker, jadi mulai dari kecil.",
            viewModel::setLoudnessEnabled, viewModel::setLoudnessGainMb, single = single
        )
        // Spasial 3D (surround virtual Localify): judul dan pilihan tingkat sejajar.
        // Spasial 3D: lebar = judul dan pilihan tingkat sejajar; sempit = judul di atas pilihan.
        val levels: @Composable () -> Unit = {
            SegmentedRow(SurroundLevel.entries.map { it.label }, SurroundLevel.entries.indexOf(surround), effects.master) { viewModel.setSurround(SurroundLevel.entries[it]) }
        }
        if (single) Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Spasial 3D", Modifier.width(92.dp), style = MaterialTheme.typography.labelLarge, maxLines = 1)
            Box(Modifier.weight(1f)) { levels() }
        } else Column {
            Text("Spasial 3D", style = MaterialTheme.typography.titleSmall)
            levels()
        }
        if (!compact) Text("Surround virtual buatan Localify, bukan Dolby Atmos. Paling terasa di headphone; di speaker ponsel lebih halus.", style = MaterialTheme.typography.bodySmall, color = muted)
    }
}

/**
 * Satu efek. Sempit ([single] = false): judul + nilai + saklar pada satu baris, slider di bawahnya. Lebar (lanskap/tablet): semuanya satu baris
 * (judul, slider, nilai, saklar). Area sentuh slider 32 dp.
 */
@Composable
private fun EffectLine(
    title: String, state: EffectState, valueLabel: String, max: Float, master: Boolean, description: String?,
    onEnabled: (Boolean) -> Unit, onValue: (Int) -> Unit, single: Boolean = false, extra: @Composable () -> Unit = {}
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val on = state.enabled && master
    val canSlide = state.available && state.adjustable
    Column(Modifier.fillMaxWidth()) {
        if (single && canSlide) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.width(92.dp), style = MaterialTheme.typography.labelLarge, maxLines = 1)
                Slider(value = state.value.toFloat(), onValueChange = { onValue(it.toInt()) }, valueRange = 0f..max, enabled = on, modifier = Modifier.weight(1f).height(32.dp))
                Text(valueLabel, Modifier.width(48.dp), style = MaterialTheme.typography.labelLarge, color = if (on) MaterialTheme.colorScheme.primary else muted, textAlign = TextAlign.End)
                Switch(checked = state.enabled && state.available, onCheckedChange = onEnabled, enabled = state.available && master, modifier = Modifier.padding(start = Spacing.xs))
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                if (canSlide) Text(valueLabel, Modifier.padding(end = Spacing.sm), style = MaterialTheme.typography.labelLarge, color = if (on) MaterialTheme.colorScheme.primary else muted)
                Switch(checked = state.enabled && state.available, onCheckedChange = onEnabled, enabled = state.available && master)
            }
            if (canSlide) Slider(value = state.value.toFloat(), onValueChange = { onValue(it.toInt()) }, valueRange = 0f..max, enabled = on, modifier = Modifier.height(32.dp))
        }
        if (description != null) Text(description, style = MaterialTheme.typography.bodySmall, color = muted)
        when {
            !state.available -> Text("Tidak tersedia di perangkat ini.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            !state.adjustable -> Text("Di perangkat ini hanya bisa hidup atau mati, tanpa pengaturan kekuatan.", style = MaterialTheme.typography.bodySmall, color = muted)
            else -> extra()
        }
    }
}

/** Pilihan preset sebagai satu tombol menu (bukan deretan chip yang terpotong): "Preset: Flat". Kustom bila belum ada preset terpilih. */
@Composable
private fun PresetMenu(presets: List<String>, current: Int, enabled: Boolean, onSelect: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth()) {
        OutlinedButton(
            onClick = { open = true }, enabled = enabled, modifier = Modifier.fillMaxWidth().height(36.dp),
            contentPadding = PaddingValues(horizontal = Spacing.md)
        ) {
            Text("Preset: " + (presets.getOrNull(current) ?: "Kustom"), Modifier.weight(1f), maxLines = 1)
            Icon(Icons.Default.ArrowDropDown, contentDescription = null)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) { com.localify.app.core.window.ImmersivePopupEffect()
            presets.forEachIndexed { i, name -> DropdownMenuItem(text = { Text(name) }, onClick = { open = false; onSelect(i) }) }
        }
    }
}

/** Pilihan tunggal berukuran sama yang mengisi lebar (tidak digulir, tidak terpotong): dipakai untuk mode Spasial dan tingkat Spasial 3D. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SegmentedRow(labels: List<String>, selected: Int, enabled: Boolean, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    Row(modifier.fillMaxWidth().height(32.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        labels.forEachIndexed { i, label ->
            val sel = i == selected
            Surface(
                onClick = { onSelect(i) }, enabled = enabled, modifier = Modifier.weight(1f).fillMaxHeight(), shape = MaterialTheme.shapes.small,
                color = if (sel) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                border = BorderStroke(1.dp, if (sel) Color.Transparent else MaterialTheme.colorScheme.outlineVariant)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        label, style = MaterialTheme.typography.labelMedium, maxLines = 1,
                        color = if (!enabled) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f) else if (sel) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
