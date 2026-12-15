package com.localify.app.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localify.app.data.storage.StorageRepository
import com.localify.app.domain.storage.StorageFormat
import com.localify.app.domain.storage.StorageUsage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class StorageUi(val usage: StorageUsage? = null, val busy: Boolean = false, val message: String? = null)

/** Settings -> Data dan penyimpanan -> Pemakaian penyimpanan. Mengukur di IO dan hanya membersihkan cache (lihat StorageFiles). */
@HiltViewModel
class StorageUsageViewModel @Inject constructor(private val repo: StorageRepository) : ViewModel() {
    private val _state = MutableStateFlow(StorageUi())
    val state: StateFlow<StorageUi> = _state

    init { refresh() }

    fun refresh() { viewModelScope.launch { val u = repo.measure(); _state.update { it.copy(usage = u) } } }

    fun clearThumbs() = clear { repo.clearVideoThumbs() }
    fun clearOtherCache() = clear { repo.clearOtherCache() }

    private fun clear(action: suspend () -> Long) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, message = null) }
        viewModelScope.launch {
            val before = repo.measure().total
            val returned = runCatching { action() }.getOrDefault(0L)
            val u = repo.measure()
            val freed = maxOf(returned, before - u.total) // selisih terukur menjaga pesan benar walau angka kembalian meleset
            _state.update { StorageUi(u, false, if (freed > 0L) "${StorageFormat.bytes(freed)} dibebaskan." else "Tidak ada yang perlu dibersihkan.") }
        }
    }

    fun dismissMessage() { _state.update { it.copy(message = null) } }
}
