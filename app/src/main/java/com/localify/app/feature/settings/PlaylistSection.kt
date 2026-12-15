package com.localify.app.feature.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.FilterChip
import com.localify.app.core.design.ListItem
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localify.app.domain.playlist.CoverStyle
import com.localify.app.domain.playlist.PlaylistRepeat
import com.localify.app.feature.playlist.VideoPlaylistViewModel

/** Pengaturan Playlist Video. Tidak menduplikasi kontrol global: Ulang di sini hanya berlaku saat sesi playlist baru dimulai ("Ikuti pemutar" = tidak mengubah). */
@Composable
fun PlaylistSection(vm: VideoPlaylistViewModel = hiltViewModel()) {
    val s by vm.settings.collectAsStateWithLifecycle()
    Column {
        ChipRow("Default Cover Style", "Gaya cover playlist yang belum punya cover khusus. Cover khusus per playlist tidak berubah.") {
            CoverStyle.globalOptions.forEach { o -> FilterChip(s.coverStyle == o, { vm.setCoverStyle(o) }, { Text(o.label) }) }
        }
        ListItem(
            headlineContent = { Text("Putar otomatis berikutnya") },
            supportingContent = { Text("Setelah satu video selesai, lanjut ke video berikutnya di playlist. Bila mati, pemutaran berhenti di akhir tiap video (hanya selama sesi playlist).") },
            trailingContent = { Switch(s.autoplayNext, { vm.setAutoplayNext(it) }) }
        )
        ChipRow("Repeat Playlist", "Diterapkan saat Anda memulai playlist (Putar Semua, Acak, atau memilih video). \"Ikuti pemutar\" tidak mengubah tombol ulang pemutar.") {
            PlaylistRepeat.entries.forEach { r -> FilterChip(s.repeat == r, { vm.setRepeat(r) }, { Text(r.label) }) }
        }
    }
}
