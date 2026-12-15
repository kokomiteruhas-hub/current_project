package com.localify.app.feature.settings

import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localify.app.data.ai.ModelManager
import com.localify.app.domain.ai.AiModelSpec
import com.localify.app.domain.ai.AiSettings
import com.localify.app.domain.ai.AiSettingsRepository
import com.localify.app.domain.ai.ModelCatalog
import com.localify.app.domain.ai.ModelInstallResult
import com.localify.app.domain.ai.ModelStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AiLyricsSettingsViewModel @Inject constructor(
    private val aiSettings: AiSettingsRepository,
    private val models: ModelManager,
    @ApplicationContext context: Context
) : ViewModel() {

    val settings: StateFlow<AiSettings> = aiSettings.observe()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AiSettings())

    /** RAM total yang dilaporkan perangkat (byte), untuk peringatan model small; null bila tidak terbaca. */
    val totalRamBytes: Long? = runCatching {
        val info = ActivityManager.MemoryInfo()
        (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(info)
        info.totalMem.takeIf { it > 0 }
    }.getOrNull()

    private val _installedIds = MutableStateFlow<Set<String>>(emptySet())
    val installedIds: StateFlow<Set<String>> = _installedIds.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    init { refresh() }

    private fun refresh() {
        viewModelScope.launch(Dispatchers.IO) {
            _installedIds.value = ModelCatalog.all
                .filter { models.status(it) == ModelStatus.INSTALLED }
                .map { it.id }
                .toSet()
        }
    }

    fun setEnabled(enabled: Boolean) { viewModelScope.launch { aiSettings.setEnabled(enabled) } }

    fun useModel(spec: AiModelSpec) { viewModelScope.launch { aiSettings.setActiveModel(spec.id) } }

    fun setLanguage(language: String) { viewModelScope.launch { aiSettings.setDefaultLanguage(language) } }

    fun setChargingOnly(enabled: Boolean) { viewModelScope.launch { aiSettings.setChargingOnly(enabled) } }

    fun setPauseOnThermal(enabled: Boolean) { viewModelScope.launch { aiSettings.setPauseOnThermal(enabled) } }

    fun importModel(spec: AiModelSpec, uri: Uri) {
        if (_busy.value) return
        viewModelScope.launch {
            _busy.value = true
            val result = models.import(spec, uri)
            if (result == ModelInstallResult.INSTALLED) aiSettings.setActiveModel(spec.id)
            _message.value = messageFor(spec, result)
            _busy.value = false
            refresh()
        }
    }

    fun deleteModel(spec: AiModelSpec) {
        if (_busy.value) return
        viewModelScope.launch {
            _busy.value = true
            val ok = models.delete(spec)
            _message.value = if (ok) "Model " + spec.displayName + " dihapus. Lirik tidak ikut terhapus."
            else "Model gagal dihapus."
            _busy.value = false
            refresh()
        }
    }

    fun clearMessage() { _message.value = null }

    private fun messageFor(spec: AiModelSpec, result: ModelInstallResult): String = when (result) {
        ModelInstallResult.INSTALLED -> "Model " + spec.displayName + " terpasang."
        ModelInstallResult.NOT_ENOUGH_SPACE -> "Ruang penyimpanan tidak cukup untuk model ini."
        ModelInstallResult.SIZE_MISMATCH -> "Ukuran file tidak cocok. Pilih file " + spec.fileName + " yang benar."
        ModelInstallResult.HASH_MISMATCH -> "File rusak atau bukan model yang benar (pemeriksaan SHA-256 gagal)."
        ModelInstallResult.IO_ERROR -> "File tidak bisa dibaca."
    }
}
