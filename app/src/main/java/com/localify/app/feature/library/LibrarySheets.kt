package com.localify.app.feature.library

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.EditCalendar
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.localify.app.core.design.Spacing
import com.localify.app.domain.library.FilterSelection
import com.localify.app.domain.library.LibraryFilters
import com.localify.app.domain.library.LibraryTabId
import com.localify.app.domain.library.SortField
import com.localify.app.domain.library.SortSpec
import com.localify.app.domain.library.TabSorts

/**
 * Panel Filter gaya MX: kategori sesuai tab, tiap kategori satu baris pilihan (chip) yang bisa digabung. Perubahan langsung berlaku pada daftar;
 * tombol bawah menampilkan jumlah hasil dan Reset mengosongkan semuanya. Dibuat ringkas: tanpa gulir bila kategorinya sedikit.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FilterSheet(tab: LibraryTabId, selection: FilterSelection, resultCount: Int?, onToggle: (String, String) -> Unit, onReset: () -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        scrimColor = com.localify.app.core.window.windowScrim(),
        containerColor = com.localify.app.core.window.windowContainer(MaterialTheme.colorScheme.surfaceContainerLow, com.localify.app.domain.ui.WindowRole.SHEET)
    ) {
        com.localify.app.core.window.ImmersiveWindowEffect()
        Column(Modifier.padding(horizontal = Spacing.md).padding(bottom = Spacing.md), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Filter ${tab.label}", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                TextButton(onClick = onReset, enabled = LibraryFilters.isActive(selection)) { Text("Reset") }
            }
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                LibraryFilters.groupsFor(tab).forEach { g ->
                    Text(g.label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalArrangement = Arrangement.spacedBy(0.dp)) {
                        g.options.forEach { o ->
                            FilterChip(selected = o.id in selection[g.id].orEmpty(), onClick = { onToggle(g.id, o.id) }, label = { Text(o.label) })
                        }
                    }
                }
            }
            Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                Text(if (resultCount == null) "Selesai" else "Tampilkan $resultCount hasil")
            }
        }
    }
}

/** Ikon tiap kunci urutan di dialog Tampilan (ubin ikon bergaya MX Player). */
private fun SortField.icon(): ImageVector = when (this) {
    SortField.NAME -> Icons.Default.TextFields
    SortField.ARTIST -> Icons.Default.Person
    SortField.ALBUM -> Icons.Default.Album
    SortField.YEAR -> Icons.Default.CalendarToday
    SortField.DATE_ADDED -> Icons.Default.CalendarMonth
    SortField.DATE_MODIFIED -> Icons.Default.EditCalendar
    SortField.DURATION -> Icons.Default.Straighten
    SortField.SIZE -> Icons.Default.SwapHoriz
    SortField.LAST_PLAYED -> Icons.Default.History
    SortField.MOST_PLAYED -> Icons.Default.TrendingUp
    SortField.COUNT -> Icons.Default.Tag
    SortField.ALBUM_COUNT -> Icons.Default.Album
}

/** Satu ubin pilihan: ikon dan label di bawahnya; yang terpilih berwarna aksen. */
@Composable
private fun OptionTile(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        modifier.clip(MaterialTheme.shapes.medium).clickable(onClick = onClick).padding(vertical = Spacing.sm, horizontal = Spacing.xs),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(28.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = tint, textAlign = TextAlign.Center, maxLines = 2)
    }
}

/**
 * Dialog "Tampilan" gaya MX Player: Mode Tampilan (tab Media: Semua/Folder), Tata Letak (Daftar/Kotak), dan Sortir (ubin ikon untuk kunci yang relevan di tab,
 * lalu dua tombol arah dengan label bermakna). Perubahan langsung terlihat di daftar; BATAL mengembalikan ke keadaan saat dialog dibuka, SELESAI menutup.
 * Urutan disimpan per tab. Hanya tampilan yang berubah; isi dan urutan asli playlist tidak berubah.
 */
@Composable
fun ViewSortDialog(
    tab: LibraryTabId, spec: SortSpec, onSort: (SortSpec) -> Unit,
    grid: Boolean?, onGrid: (Boolean) -> Unit,
    density: com.localify.app.domain.video.VideoViewMode? = null, onDensity: (com.localify.app.domain.video.VideoViewMode) -> Unit = {},
    mode: MediaMode?, onMode: (MediaMode) -> Unit,
    onDismiss: () -> Unit
) {
    // Keadaan awal untuk BATAL.
    val initialSpec = androidx.compose.runtime.remember { spec }
    val initialGrid = androidx.compose.runtime.remember { grid }
    val initialMode = androidx.compose.runtime.remember { mode }
    val initialDensity = androidx.compose.runtime.remember { density }
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        androidx.compose.material3.Surface(
            Modifier.fillMaxWidth(0.94f).widthIn(max = 520.dp).heightIn(max = (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * 0.9f).dp),
            shape = MaterialTheme.shapes.extraLarge, tonalElevation = 6.dp
        ) {
            Column {
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = Spacing.md, vertical = Spacing.md)) {
                    if (density != null) {
                        // Tab Media: kepadatan seperti tab Video (Ikon besar/sedang/kecil, Daftar, Rincian) di bawah Mode Tampilan.
                        if (mode != null) {
                            Text("Mode Tampilan", style = MaterialTheme.typography.titleMedium)
                            Row(Modifier.fillMaxWidth().padding(top = Spacing.xs)) {
                                OptionTile(Icons.Default.Description, "Semua", mode == MediaMode.ALL, { onMode(MediaMode.ALL) }, Modifier.weight(1f))
                                OptionTile(Icons.Default.Folder, "Folder", mode == MediaMode.FOLDERS, { onMode(MediaMode.FOLDERS) }, Modifier.weight(1f))
                            }
                        }
                        Text("Tata Letak", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = Spacing.sm))
                        Row(Modifier.fillMaxWidth().padding(top = Spacing.xs)) {
                            com.localify.app.domain.video.VideoViewMode.entries.forEach { m ->
                                OptionTile(
                                    when (m) { com.localify.app.domain.video.VideoViewMode.LIST -> Icons.Default.ViewList; com.localify.app.domain.video.VideoViewMode.DETAILS -> Icons.Default.Description; else -> Icons.Default.GridView },
                                    m.label, density == m, { onDensity(m) }, Modifier.weight(1f)
                                )
                            }
                        }
                        androidx.compose.material3.HorizontalDivider(Modifier.padding(vertical = Spacing.sm))
                    } else if (mode != null || grid != null) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                            if (mode != null) Column(Modifier.weight(if (grid != null) 1f else 1f)) {
                                Text("Mode Tampilan", style = MaterialTheme.typography.titleMedium)
                                Row(Modifier.fillMaxWidth().padding(top = Spacing.xs)) {
                                    OptionTile(Icons.Default.Description, "Semua", mode == MediaMode.ALL, { onMode(MediaMode.ALL) }, Modifier.weight(1f))
                                    OptionTile(Icons.Default.Folder, "Folder", mode == MediaMode.FOLDERS, { onMode(MediaMode.FOLDERS) }, Modifier.weight(1f))
                                }
                            }
                            if (grid != null) Column(Modifier.weight(1f)) {
                                Text("Tata Letak", style = MaterialTheme.typography.titleMedium)
                                Row(Modifier.fillMaxWidth().padding(top = Spacing.xs)) {
                                    OptionTile(Icons.Default.ViewList, "Daftar", !grid, { onGrid(false) }, Modifier.weight(1f))
                                    OptionTile(Icons.Default.GridView, "Kotak", grid, { onGrid(true) }, Modifier.weight(1f))
                                }
                            }
                        }
                        androidx.compose.material3.HorizontalDivider(Modifier.padding(vertical = Spacing.sm))
                    }
                    Text("Sortir", style = MaterialTheme.typography.titleMedium)
                    val fields = TabSorts.fieldsFor(tab)
                    fields.chunked(5).forEach { rowFields ->
                        Row(Modifier.fillMaxWidth().padding(top = Spacing.xs)) {
                            rowFields.forEach { f ->
                                OptionTile(f.icon(), f.label, spec.field == f, { if (spec.field != f) onSort(SortSpec(f, SortSpec.firstDirection(f))) }, Modifier.weight(1f))
                            }
                            // Sel kosong agar ubin baris terakhir tidak melebar.
                            repeat(5 - rowFields.size) { androidx.compose.foundation.layout.Spacer(Modifier.weight(1f)) }
                        }
                    }
                    // Dua tombol arah, label menyesuaikan kunci (mis. Terpendek / Terpanjang).
                    Row(Modifier.fillMaxWidth().padding(top = Spacing.md).clip(MaterialTheme.shapes.small).border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.small)) {
                        listOf(true to spec.field.ascLabel, false to spec.field.descLabel).forEach { (asc, label) ->
                            val sel = spec.ascending == asc
                            Row(
                                Modifier.weight(1f).background(if (sel) MaterialTheme.colorScheme.primaryContainer else androidx.compose.ui.graphics.Color.Transparent)
                                    .clickable { onSort(spec.copy(ascending = asc)) }.padding(vertical = Spacing.sm),
                                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(if (asc) Icons.Default.ArrowUpward else Icons.Default.ArrowDownward, null, Modifier.size(18.dp), tint = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(label, Modifier.padding(start = Spacing.xs), style = MaterialTheme.typography.bodyMedium, color = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.md, vertical = Spacing.xs), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = {
                        onSort(initialSpec); initialGrid?.let(onGrid); initialMode?.let(onMode); initialDensity?.let(onDensity); onDismiss()
                    }) { Text("BATAL") }
                    TextButton(onClick = onDismiss) { Text("SELESAI") }
                }
            }
        }
    }
}

/** Indikator filter aktif: satu chip per pilihan (ketuk untuk melepas) dan tombol Reset. Tidak tampil bila tidak ada filter aktif. */
@Composable
fun ActiveFilters(tab: LibraryTabId, selection: FilterSelection, onToggle: (String, String) -> Unit, onReset: () -> Unit) {
    if (!LibraryFilters.isActive(selection)) return
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Spacing.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            LibraryFilters.activeLabels(tab, selection).forEach { (g, o, label) ->
                AssistChip(onClick = { onToggle(g, o) }, label = { Text(label) }, trailingIcon = { Icon(Icons.Default.Close, "Lepas filter $label", Modifier.size(AssistChipDefaults.IconSize)) })
            }
        }
        TextButton(onClick = onReset) { Text("Reset") }
    }
}

