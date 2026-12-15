package com.localify.app.feature.stats

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import com.localify.app.core.design.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localify.app.core.design.Spacing
import com.localify.app.core.design.components.SectionHeader
import com.localify.app.domain.model.PlayCount
import com.localify.app.navigation.LocalAppNavigator

@Composable
fun StatisticsScreen(viewModel: StatisticsViewModel = hiltViewModel()) {
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val period by viewModel.period.collectAsStateWithLifecycle()
    val navigator = LocalAppNavigator.current
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    com.localify.app.core.window.ImmersivePageEffect(com.localify.app.domain.ui.ImmersivePage.SETTINGS) // sub-halaman Pengaturan ikut saklar immersive Pengaturan
    val endPad = if (com.localify.app.core.window.rememberImmersiveHidden()) com.localify.app.core.window.ImmersiveBackSpace else androidx.compose.ui.unit.Dp.Hairline // ruang untuk tombol Kembali immersive

    LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = endPad)) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = navigator::back) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                }
                Text("Statistik mendengarkan", style = MaterialTheme.typography.titleLarge)
            }
        }
        item {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = Spacing.md),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                StatsPeriod.entries.forEach {
                    FilterChip(selected = period == it, onClick = { viewModel.setPeriod(it) }, label = { Text(it.label) })
                }
            }
        }
        if (stats.totalPlays == 0) {
            item {
                Text(
                    "Belum ada riwayat putar pada periode ini.",
                    Modifier.padding(Spacing.md),
                    color = muted
                )
            }
        } else {
            item { StatLine("Total putaran", "${stats.totalPlays}") }
            item { StatLine("Lagu berbeda diputar", "${stats.uniqueSongs}") }
            item { StatLine("Perkiraan waktu dengar", formatListening(stats.estimatedListeningMs)) }
            item {
                Text(
                    "Perkiraan = jumlah putaran x durasi lagu (bukan waktu dengar sebenarnya). " +
                        "Satu putaran dihitung saat lagu mulai diputar.",
                    Modifier.padding(horizontal = Spacing.md),
                    style = MaterialTheme.typography.bodySmall,
                    color = muted
                )
            }
            if (stats.topSongs.isNotEmpty()) {
                item { SectionHeader("Lagu teratas") }
                itemsIndexed(stats.topSongs, key = { i, _ -> "song-$i" }) { i, item -> RankRow(i + 1, item) }
            }
            if (stats.topArtists.isNotEmpty()) {
                item { SectionHeader("Artis teratas") }
                itemsIndexed(stats.topArtists, key = { i, _ -> "artist-$i" }) { i, item -> RankRow(i + 1, item) }
            }
        }
    }
}

@Composable
private fun StatLine(label: String, value: String) {
    ListItem(headlineContent = { Text(label) }, trailingContent = { Text(value, style = MaterialTheme.typography.titleMedium) })
}

@Composable
private fun RankRow(rank: Int, item: PlayCount) {
    ListItem(
        headlineContent = { Text(item.name, maxLines = 1) },
        leadingContent = { Text("$rank", style = MaterialTheme.typography.titleMedium) },
        trailingContent = { Text("${item.plays}x") }
    )
}

private fun formatListening(ms: Long): String {
    val totalMinutes = ms / 60_000
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return if (hours > 0) "$hours jam $minutes mnt" else "$minutes mnt"
}
