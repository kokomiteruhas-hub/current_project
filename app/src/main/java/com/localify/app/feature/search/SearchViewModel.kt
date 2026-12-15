package com.localify.app.feature.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localify.app.domain.model.SearchResults
import com.localify.app.domain.usecase.SearchCatalogUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
@HiltViewModel
class SearchViewModel @Inject constructor(searchCatalog: SearchCatalogUseCase) : ViewModel() {
    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query

    /** Hasil pencarian lokal semua kategori; diperbarui saat mengetik (debounce singkat). */
    val results: StateFlow<SearchResults> = _query
        .debounce(150)
        .flatMapLatest { searchCatalog(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SearchResults())

    fun onQueryChange(value: String) { _query.value = value }
}
