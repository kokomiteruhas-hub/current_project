package com.localify.app.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localify.app.data.diagnostics.DiagnosticsSampler
import com.localify.app.domain.diagnostics.MovingAverage
import com.localify.app.domain.diagnostics.PowerReading
import com.localify.app.domain.diagnostics.RamSnapshot
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** [watts] null = perangkat tidak menyediakan pembacaan arus. */
data class DiagnosticsUi(val ram: RamSnapshot = RamSnapshot(), val watts: Double? = null, val milliAmps: Double? = null, val charging: Boolean = false)

/**
 * Settings -> Data dan penyimpanan -> Diagnostik. Pembacaan tiap 1 detik HANYA selama layar terlihat: alirannya aktif selama ada pengumpul dan berhenti begitu layar ditutup
 * (collectAsStateWithLifecycle), jadi tidak memakai baterai di latar belakang. Daya dan arus = rata-rata 5 pembacaan terakhir.
 */
@HiltViewModel
class DiagnosticsViewModel @Inject constructor(private val sampler: DiagnosticsSampler) : ViewModel() {
    val state: StateFlow<DiagnosticsUi> = flow {
        val avg = MovingAverage(5); val avgMa = MovingAverage(5)
        while (true) {
            val p = sampler.power()
            val w = PowerReading.watts(p.currentRaw, p.voltageMv)
            val ma = PowerReading.milliAmps(p.currentRaw)
            emit(DiagnosticsUi(sampler.ram(), w?.let { avg.add(it) }, ma?.let { avgMa.add(it) }, p.charging))
            delay(1_000L)
        }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(0), DiagnosticsUi())
}
