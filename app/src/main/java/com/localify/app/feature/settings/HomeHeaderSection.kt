package com.localify.app.feature.settings

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.clickable
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import com.localify.app.core.design.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.localify.app.core.design.Spacing
import com.localify.app.domain.home.HeaderMotion
import com.localify.app.domain.home.HomeHeaderSettings

/** Pengaturan header rekomendasi di Home, dikelompokkan: Tampilan, Isi rekomendasi, Rotasi dan istirahat, Penyegaran. */
@Composable
fun HomeHeaderSection(settings: HomeHeaderSettings, onChange: (HomeHeaderSettings) -> Unit) {
    Column {
        ListItem(
            headlineContent = { Text("Tampilkan header rekomendasi") },
            supportingContent = { Text("Slide besar di paling atas Home: lagu dan video pilihan.") },
            trailingContent = { Switch(settings.enabled, { onChange(settings.copy(enabled = it)) }) }
        )
        if (settings.enabled) {
            SubHeader("Tampilan")
            ListItem(
                headlineContent = { Text("Geser otomatis") },
                supportingContent = { Text("Pindah ke slide berikutnya sendiri bila didiamkan.") },
                trailingContent = { Switch(settings.autoSlide, { onChange(settings.copy(autoSlide = it)) }) }
            )
            if (settings.autoSlide) ChipRow("Jeda antar slide") {
                HomeHeaderSettings.INTERVALS.forEach { s ->
                    FilterChip(settings.intervalSec == s, { onChange(settings.copy(intervalSec = s)) }, { Text("$s detik") })
                }
            }
            ChipRow("Gerak gambar (zoom dan goyang)") {
                HeaderMotion.entries.forEach { m ->
                    FilterChip(settings.motion == m, { onChange(settings.copy(motion = m)) }, { Text(m.label) })
                }
            }

            SubHeader("Isi rekomendasi")
            ChipRow("Jumlah slot", "Berapa rekomendasi di header (5 sampai 10).") {
                Options(HomeHeaderSettings.SLOT_OPTIONS.map { "$it slot" to it }, settings.slotCount) { onChange(settings.copy(slotCount = it).normalized()) }
            }
            ChipRow("Minimal video", "Video yang selalu ada di antara slot. Satu video lebih dari 5 menit tetap diutamakan bila ada.") {
                Options(HomeHeaderSettings.MIN_VIDEO_OPTIONS.filter { it <= settings.slotCount }.map { "$it video" to it }, settings.minVideos) {
                    onChange(settings.copy(minVideos = it).normalized())
                }
            }
            ChipRow("Minimal lagu", "Lagu bersampul yang selalu ada di antara slot.") {
                Options(HomeHeaderSettings.MIN_SONG_OPTIONS.filter { it <= settings.slotCount - settings.minVideos }.map { "$it lagu" to it }, settings.minSongs) {
                    onChange(settings.copy(minSongs = it).normalized())
                }
            }

            SubHeader("Rotasi dan istirahat")
            ChipRow("Batas tampil minimal", "Tiap item tampil sebanyak angka tetap di antara batas minimal dan maksimal, lalu istirahat.") {
                Options(HomeHeaderSettings.SHOW_MIN_OPTIONS.map { "$it kali" to it }, settings.showMin) {
                    onChange(settings.copy(showMin = it, showMax = maxOf(settings.showMax, it)))
                }
            }
            ChipRow("Batas tampil maksimal", "Batas atas; tidak bisa lebih kecil dari batas minimal.") {
                Options(HomeHeaderSettings.SHOW_MAX_OPTIONS.map { "$it kali" to it }, settings.showMax) {
                    onChange(settings.copy(showMax = it, showMin = minOf(settings.showMin, it)))
                }
            }
            ChipRow("Lama istirahat", "Berapa lama item tidak muncul lagi setelah mencapai batasnya. Pilih cepat atau ketik sendiri.") {
                Options(
                    HomeHeaderSettings.REST_DAY_OPTIONS.map { "$it hari" to it }, settings.restDays,
                    custom = CustomValue("Lama istirahat (hari)", "hari", HomeHeaderSettings.REST_DAY_RANGE) { "$it hari" }
                ) { onChange(settings.copy(restDays = it)) }
            }

            SubHeader("Penyegaran")
            ChipRow("Segarkan setelah di latar", "Pilihan baru hanya bila aplikasi sudah selama ini di latar. Minimize sebentar tidak mengacak ulang. Pilih cepat atau ketik sendiri.") {
                Options(
                    HomeHeaderSettings.REFRESH_OPTIONS.map { refreshLabel(it) to it }, settings.refreshAfterMin,
                    custom = CustomValue("Segarkan setelah (menit, 0 = hanya saat dibuka ulang)", "menit", HomeHeaderSettings.REFRESH_RANGE) { refreshLabel(it) }
                ) { onChange(settings.copy(refreshAfterMin = it)) }
            }
        }
    }
}

@Composable
internal fun SubHeader(text: String) {
    Text(
        text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = Spacing.md, end = Spacing.md, top = Spacing.md, bottom = 2.dp)
    )
}

/** Pengaturan nilai bebas: chip "Lainnya" membuka kotak ketik angka dalam [range]. */
private class CustomValue(val title: String, val unit: String, val range: IntRange, val label: (Int) -> String)

/** Chip pilihan cepat; bila ada [custom], ditambah chip "Lainnya" (terpilih dan berlabel nilainya bila nilai bukan salah satu pilihan cepat). */
@Composable
private fun Options(options: List<Pair<String, Int>>, current: Int, custom: CustomValue? = null, onSelect: (Int) -> Unit) {
    options.forEach { (label, v) -> FilterChip(current == v, { onSelect(v) }, { Text(label) }) }
    if (custom != null) {
        var editing by remember { mutableStateOf(false) }
        val isCustom = options.none { it.second == current }
        FilterChip(isCustom, { editing = true }, { Text(if (isCustom) custom.label(current) else "Lainnya…") })
        if (editing) CustomValueDialog(custom, current, { editing = false }) { onSelect(it); editing = false }
    }
}

@Composable
private fun CustomValueDialog(custom: CustomValue, current: Int, onDismiss: () -> Unit, onConfirm: (Int) -> Unit) {
    var text by remember { mutableStateOf(current.toString()) }
    val value = text.toIntOrNull()?.takeIf { it in custom.range }
    com.localify.app.core.window.ImmersiveAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(custom.title) },
        text = {
            androidx.compose.material3.OutlinedTextField(
                text, { s -> text = s.filter { it.isDigit() }.take(5) }, singleLine = true,
                label = { Text("${custom.range.first}–${custom.range.last} ${custom.unit}") },
                isError = value == null,
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number)
            )
        },
        confirmButton = { TextButton(onClick = { value?.let(onConfirm) }, enabled = value != null) { Text("Simpan") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )
}

@Composable
internal fun ChipRow(title: String, hint: String? = null, chips: @Composable () -> Unit) {
    Column(Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm)) {
        Text(title, style = MaterialTheme.typography.bodyMedium)
        if (hint != null) Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(
            Modifier.padding(top = 6.dp).horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) { chips() }
    }
}

private fun refreshLabel(min: Int): String = when {
    min <= 0 -> "Hanya saat dibuka ulang"
    min < 60 -> "$min menit"
    min % 60 == 0 -> "${min / 60} jam"
    else -> "$min menit"
}
