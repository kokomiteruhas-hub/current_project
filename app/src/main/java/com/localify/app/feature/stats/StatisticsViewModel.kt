package com.localify.app.feature.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localify.app.domain.model.ListeningStats
import com.localify.app.domain.repository.StatsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

enum class StatsPeriod(val label: String, val days: Int?) {
    Week("7 hari", 7), Month("30 hari", 30), All("Semua", null);

    fun sinceMs(nowMs: Long): Long = days?.let { nowMs - it * 24L * 60 * 60 * 1000 } ?: 0L
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class StatisticsViewModel @Inject constructor(repository: StatsRepository) : ViewModel() {
    private val _period = MutableStateFlow(StatsPeriod.Week)
    val period: StateFlow<StatsPeriod> = _period

    val stats: StateFlow<ListeningStats> = _period
        .flatMapLatest { repository.observeStats(it.sinceMs(System.currentTimeMillis())) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ListeningStats())

    fun setPeriod(period: StatsPeriod) { _period.value = period }
}
