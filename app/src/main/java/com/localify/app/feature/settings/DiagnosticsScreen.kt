package com.localify.app.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localify.app.core.design.Spacing
import com.localify.app.core.window.windowTint
import com.localify.app.domain.diagnostics.PowerReading
import com.localify.app.domain.storage.StorageFormat
import com.localify.app.domain.ui.WindowRole
import com.localify.app.navigation.LocalAppNavigator

/** Warna "aplikasi lain" (kuning/oranye) tetap, agar mudah dibedakan dari Localify di tema apa pun; sisanya dari MaterialTheme. */
private val OtherAppsColor = Color(0xFFFFA726)

/**
 * Settings -> Data dan penyimpanan -> Diagnostik. Dua kartu: RAM perangkat (biru = Localify, oranye = aplikasi lain, abu-abu = bebas) dan perkiraan daya perangkat (arus baterai x
 * tegangan). Hanya memantau Localify dan perangkat; diperbarui tiap detik selama layar terbuka. Warna kartu/teks dari MaterialTheme (Theme Studio).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DiagnosticsScreen(viewModel: DiagnosticsViewModel = hiltViewModel()) {
    val navigator = LocalAppNavigator.current
    val ui by viewModel.state.collectAsStateWithLifecycle()
    com.localify.app.core.window.ImmersivePageEffect(com.localify.app.domain.ui.ImmersivePage.SETTINGS)
    val endPad = if (com.localify.app.core.window.rememberImmersiveHidden()) com.localify.app.core.window.ImmersiveBackSpace else androidx.compose.ui.unit.Dp.Hairline
    val cs = MaterialTheme.colorScheme
    val card = cs.surfaceContainer.windowTint(WindowRole.SHEET)
    val ram = ui.ram
    var showMa by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(true) } // ketuk kartu daya: mA <-> W
    val track = cs.onSurface.copy(alpha = 0.18f) // jalur bar dan kotak legenda "sisa": dari warna tema, terlihat di terang maupun gelap

    Column(Modifier.verticalScroll(rememberScrollState())) {
        Row(Modifier.padding(Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { navigator.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali") }
            Text("Diagnostik", style = MaterialTheme.typography.titleLarge)
        }
        Column(Modifier.padding(start = Spacing.md, end = Spacing.md, bottom = endPad), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(card).padding(16.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("RAM perangkat", style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                    Text(if (ram.totalBytes <= 0L) "…" else "${StorageFormat.bytes(ram.usedBytes)} dari ${StorageFormat.bytes(ram.totalBytes)}", style = MaterialTheme.typography.titleMedium)
                }
                Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 10.dp).height(12.dp).clip(RoundedCornerShape(6.dp)).background(track)) {
                    val a = ram.fraction(ram.appBytes); val o = ram.fraction(ram.otherBytes)
                    Segment(a, cs.primary); Segment(o, OtherAppsColor); Segment(1f - a - o, Color.Transparent)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Legend("Localify ${StorageFormat.bytes(ram.appBytes)}", cs.primary)
                    Legend("Aplikasi lain ${StorageFormat.bytes(ram.otherBytes)}", OtherAppsColor)
                    Legend("Bebas ${StorageFormat.bytes(ram.freeBytes)}", track)
                }
            }
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(card).clickable { showMa = !showMa }.padding(16.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(if (ui.charging) "Daya masuk baterai (perkiraan)" else "Daya perangkat (perkiraan)", style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                    Text((if (showMa) ui.milliAmps?.let { PowerReading.formatMa(it) } else ui.watts?.let { PowerReading.format(it) }) ?: "Tidak tersedia", style = MaterialTheme.typography.titleMedium)
                }
                Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 10.dp).height(12.dp).clip(RoundedCornerShape(6.dp)).background(track)) {
                    val f = if (showMa) ui.milliAmps?.let { PowerReading.barFractionMa(it) } else ui.watts?.let { PowerReading.barFraction(it) }
                    f?.let { Segment(it, cs.primary); Segment(1f - it, Color.Transparent) }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Legend("Pemakaian sekarang", cs.primary); Legend(if (showMa) "Skala sampai ${PowerReading.MAX_MA.toInt()} mA" else "Skala sampai ${PowerReading.MAX_WATTS.toInt()} W", track)
                }
            }
            Text(
                "Ketuk kartu daya untuk berganti mA dan W. Dihitung dari arus dan tegangan baterai, rata-rata 5 detik" + (if (ui.charging) ". Saat mengisi daya, angkanya adalah arus bersih yang masuk ke baterai" else "") +
                    ", jadi hanya perkiraan dan tidak per aplikasi. Data diperbarui selama layar ini terbuka.",
                style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun RowScope.Segment(fraction: Float, color: Color) {
    if (fraction > 0.0001f) Box(Modifier.weight(fraction).height(12.dp).background(color))
}

@Composable
private fun Legend(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(RoundedCornerShape(2.dp)).background(color))
        Text(label, Modifier.padding(start = 5.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
