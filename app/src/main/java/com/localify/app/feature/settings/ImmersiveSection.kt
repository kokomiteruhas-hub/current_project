package com.localify.app.feature.settings

import androidx.compose.foundation.layout.Column
import com.localify.app.core.design.ListItem
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localify.app.domain.ui.ImmersiveSettings

/** Layar penuh imersif: menyembunyikan bar sistem di halaman terpilih (bar muncul sementara dengan geser dari tepi). Layar penuh video selalu imersif. */
@Composable
fun ImmersiveSection(viewModel: ImmersiveViewModel = hiltViewModel()) {
    val s by viewModel.settings.collectAsStateWithLifecycle()
    Column {
        ListItem(
            headlineContent = { Text("Layar penuh imersif") },
            supportingContent = { Text("Sembunyikan bar navigasi Android (dan bar status bila Tampilkan Status Bar dimatikan) di halaman berikut. Bar muncul sementara dengan geser dari tepi layar. Layar penuh video selalu imersif.") }
        )
        ListItem(
            headlineContent = { Text("Tampilkan Status Bar") },
            supportingContent = { Text("Mengatur visibilitas Status Bar pada semua halaman yang tersedia pada mode imersif.") },
            trailingContent = { Switch(s.statusBarImmersive, { viewModel.set(s.copy(statusBarImmersive = it)) }) }
        )
        Row("Sedang Diputar (musik)", s.music) { viewModel.set(s.copy(music = it)) }
        Row("Lirik dan Karaoke", s.lyrics) { viewModel.set(s.copy(lyrics = it)) }
        Row("Your Library (semua tab)", s.library) { viewModel.set(s.copy(library = it)) }
        Row("Home", s.home) { viewModel.set(s.copy(home = it)) }
        Row("Pengaturan", s.settings) { viewModel.set(s.copy(settings = it)) }
    }
}

@Composable
private fun Row(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    ListItem(headlineContent = { Text(title) }, trailingContent = { Switch(checked, onChange) })
}

@dagger.hilt.android.lifecycle.HiltViewModel
class ImmersiveViewModel @javax.inject.Inject constructor(
    private val repository: com.localify.app.domain.repository.SettingsRepository
) : androidx.lifecycle.ViewModel() {
    val settings: kotlinx.coroutines.flow.StateFlow<ImmersiveSettings> = repository.observeImmersive()
        .stateIn(viewModelScope, kotlinx.coroutines.flow.SharingStarted.Eagerly, ImmersiveSettings())

    fun set(s: ImmersiveSettings) { viewModelScope.launch { repository.setImmersive(s) } }
}
