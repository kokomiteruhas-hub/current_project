package com.localify.app.feature.equalizer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import com.localify.app.domain.model.AudioEffectsState
import com.localify.app.domain.model.EqualizerState
import com.localify.app.domain.repository.EqualizerController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

@HiltViewModel
class EqualizerViewModel @Inject constructor(
    private val controller: EqualizerController,
    private val settings: com.localify.app.domain.repository.SettingsRepository,
    private val systemAudio: com.localify.app.playback.SystemAudioStatus
) : ViewModel() {
    /** Status "Mono audio" sistem (hanya dibaca); diperbarui saat layar dibuka kembali. */
    private val _mono = kotlinx.coroutines.flow.MutableStateFlow(systemAudio.monoAudio())
    val mono: StateFlow<com.localify.app.playback.MonoAudioStatus> = _mono
    fun refreshMono() { _mono.value = systemAudio.monoAudio() }

    /** Spasial 3D (surround virtual buatan Localify; bukan Dolby Atmos). */
    val surround: StateFlow<com.localify.app.domain.playback.SurroundLevel> = settings.observeSurroundLevel()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), com.localify.app.domain.playback.SurroundLevel.OFF)
    fun setSurround(level: com.localify.app.domain.playback.SurroundLevel) { viewModelScope.launch { settings.setSurroundLevel(level) } }

    val state: StateFlow<EqualizerState> = controller.state
    val effects: StateFlow<AudioEffectsState> = controller.effects

    fun setEnabled(enabled: Boolean) = controller.setEnabled(enabled)
    fun setBandLevel(index: Int, levelMillibel: Int) = controller.setBandLevel(index, levelMillibel)
    fun usePreset(index: Int) = controller.usePreset(index)
    fun resetBands() = controller.resetBands()
    fun commitBands() = controller.commitBands()
    fun setMasterEnabled(enabled: Boolean) = controller.setMasterEnabled(enabled)
    fun setKeepLoudness(enabled: Boolean) = controller.setKeepLoudness(enabled)

    fun setBassEnabled(enabled: Boolean) = controller.setBassEnabled(enabled)
    fun setBassStrength(strength: Int) = controller.setBassStrength(strength)
    fun setSpatialEnabled(enabled: Boolean) = controller.setSpatialEnabled(enabled)
    fun setSpatialStrength(strength: Int) = controller.setSpatialStrength(strength)
    fun setSpatialMode(mode: Int) = controller.setSpatialMode(mode)
    fun setLoudnessEnabled(enabled: Boolean) = controller.setLoudnessEnabled(enabled)
    fun setLoudnessGainMb(gainMillibel: Int) = controller.setLoudnessGainMb(gainMillibel)
}
