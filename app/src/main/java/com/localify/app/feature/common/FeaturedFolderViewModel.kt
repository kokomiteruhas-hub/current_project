package com.localify.app.feature.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localify.app.domain.repository.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Daftar folder yang diblokir dari rekomendasi header, dibaca dan diubah dari Your Library. */
@HiltViewModel
class FeaturedFolderViewModel @Inject constructor(private val settings: SettingsRepository) : ViewModel() {
    val blocked: StateFlow<Set<String>> = settings.observeFeaturedBlockedFolders()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    fun setAllowed(key: String, allowed: Boolean) {
        viewModelScope.launch { settings.setFeaturedFolderAllowed(key, allowed) }
    }
}

/**
 * Dialog kecil "tampilkan isi folder di rekomendasi". Aturan berlaku untuk seluruh isi folder termasuk subfoldernya;
 * [parentBlocked] bila folder induk yang melarang (saklar tetap bisa diubah, tetapi efeknya baru terlihat setelah induk diizinkan).
 */
@Composable
fun FeaturedFolderDialog(
    folderName: String,
    allowed: Boolean,
    parentBlocked: Boolean,
    onChange: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    com.localify.app.core.window.ImmersiveAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(folderName, maxLines = 2) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Tampilkan di rekomendasi", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                    Switch(checked = allowed, onCheckedChange = onChange)
                }
                Text(
                    "Bila dimatikan, semua file di folder ini dan subfoldernya tidak akan muncul di header rekomendasi Home.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (parentBlocked) Text(
                    "Folder induk sudah dimatikan, jadi isi folder ini tetap tidak muncul sampai induknya diizinkan.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 4.dp)
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Selesai") } }
    )
}
