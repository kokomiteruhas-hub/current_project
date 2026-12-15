package com.localify.app.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localify.app.domain.repository.BatchPlan
import com.localify.app.domain.repository.BatchResult
import com.localify.app.domain.repository.KnownDir
import com.localify.app.domain.repository.LyricsBatchRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class LyricsAccessViewModel @Inject constructor(
    private val repository: LyricsBatchRepository
) : ViewModel() {
    private val _folders = MutableStateFlow<List<KnownDir>>(emptyList())
    val folders: StateFlow<List<KnownDir>> = _folders.asStateFlow()

    private val _plan = MutableStateFlow<BatchPlan?>(null)
    val plan: StateFlow<BatchPlan?> = _plan.asStateFlow()

    private val _result = MutableStateFlow<BatchResult?>(null)
    val result: StateFlow<BatchResult?> = _result.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    fun refresh() { viewModelScope.launch { _folders.value = repository.foldersNeedingAccess() } }

    fun preview(uris: List<String>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _busy.value = true
            _result.value = null
            _plan.value = repository.plan(uris)
            _busy.value = false
        }
    }

    fun confirm() {
        val p = _plan.value ?: return
        viewModelScope.launch {
            _busy.value = true
            _result.value = repository.apply(p)
            _plan.value = null
            _busy.value = false
        }
    }

    fun dismissPlan() { _plan.value = null }
    fun dismissResult() { _result.value = null }
}
