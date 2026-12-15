package com.localify.app.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localify.app.domain.repository.FolderRuleRepository
import com.localify.app.domain.repository.KnownDir
import com.localify.app.domain.repository.LibraryScanner
import com.localify.app.domain.repository.RuleItem
import com.localify.app.domain.scanner.FolderRuleMatcher
import com.localify.app.domain.scanner.FolderRulePresets
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class FolderRulesViewModel @Inject constructor(
    private val repository: FolderRuleRepository,
    private val scanner: LibraryScanner
) : ViewModel() {
    val rules: StateFlow<List<RuleItem>> = repository.observeRules()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _presetImpact = MutableStateFlow<Map<String, Int>>(emptyMap())
    /** Perkiraan jumlah lagu yang terdampak tiap preset bila dinyalakan sekarang. */
    val presetImpact: StateFlow<Map<String, Int>> = _presetImpact.asStateFlow()

    private val _preview = MutableStateFlow<Int?>(null)
    /** Jumlah lagu yang akan tersembunyi untuk masukan di dialog Tambah; null = belum/invalid. */
    val preview: StateFlow<Int?> = _preview.asStateFlow()

    private val _dirs = MutableStateFlow<List<KnownDir>>(emptyList())
    val knownDirs: StateFlow<List<KnownDir>> = _dirs.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    init { refreshImpact() }

    fun refreshImpact() {
        viewModelScope.launch {
            _presetImpact.value = FolderRulePresets.ALL.associate { it.key to repository.previewPreset(it.key) }
        }
    }

    fun loadDirs() { viewModelScope.launch { _dirs.value = repository.knownDirs() } }

    fun updatePreview(path: String, scope: Int) {
        val rule = FolderRuleMatcher.createRule(null, path, scope)
        if (rule == null) { _preview.value = null; return }
        viewModelScope.launch { _preview.value = repository.preview(rule) }
    }

    fun add(path: String, scope: Int, onDone: () -> Unit) {
        val rule = FolderRuleMatcher.createRule(null, path, scope)
        if (rule == null) {
            _message.value = "Path tidak valid: jangan kosong dan jangan memuat \"..\"."
            return
        }
        viewModelScope.launch {
            _message.value = if (repository.addRule(rule)) null else "Aturan yang sama sudah ada."
            refreshImpact()
            if (_message.value == null) onDone()
        }
    }

    fun remove(id: Long) {
        viewModelScope.launch {
            repository.removeRule(id)
            // File yang dulu tidak pernah dimasukkan perlu ditemukan lagi.
            scanner.rescanAll()
            refreshImpact()
        }
    }

    fun setPreset(key: String, enabled: Boolean) {
        viewModelScope.launch {
            repository.setPreset(key, enabled)
            if (!enabled) scanner.rescanAll()
            refreshImpact()
        }
    }

    fun clearMessage() { _message.value = null }
}
