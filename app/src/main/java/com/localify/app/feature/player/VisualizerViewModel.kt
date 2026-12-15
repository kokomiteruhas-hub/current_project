package com.localify.app.feature.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localify.app.domain.playback.VisualizerPlayer
import com.localify.app.domain.playback.VisualizerSettings
import com.localify.app.domain.repository.SettingsRepository
import com.localify.app.playback.SpectrumTapProcessor
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Menghubungkan visualizer di pemutar (musik, video kotak, video layar penuh) dengan sadapan audio dan pengaturannya. Pengaturan tampilan
 * Musik dan Video terpisah; kepekaan dentuman dan penyelarasan waktu dipakai bersama. Sadapan dihitung per pemakai (retain/release)
 * sehingga dua visualizer yang tampil bersamaan tidak saling mematikan.
 */
@HiltViewModel
class VisualizerViewModel @Inject constructor(
    private val tap: SpectrumTapProcessor,
    private val repo: SettingsRepository,
    private val saver: BatterySaverMonitor
) : ViewModel() {
    /** Status Battery Saver; dikumpulkan hanya selagi ada pengamat (receiver dilepas otomatis). */
    val batterySaver: StateFlow<Boolean> = saver.state.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), saver.current())

    private val music: StateFlow<VisualizerSettings> = repo.observeVisualizer(VisualizerPlayer.MUSIC)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), VisualizerSettings())
    private val video: StateFlow<VisualizerSettings> = repo.observeVisualizer(VisualizerPlayer.VIDEO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), VisualizerSettings())

    fun settings(player: VisualizerPlayer): StateFlow<VisualizerSettings> = if (player == VisualizerPlayer.MUSIC) music else video

    fun set(player: VisualizerPlayer, s: VisualizerSettings) {
        viewModelScope.launch {
            repo.setVisualizer(player, s)
            // Video: gaya aktif yang dipilih di pengaturan menjadi gaya yang dinyalakan kembali oleh ketukan ikon.
            if (player == VisualizerPlayer.VIDEO) repo.setVisualizerLastStyle(player, s.style)
        }
    }

    /**
     * Ketuk ikon Visualizer pemutar VIDEO: ON <-> OFF langsung (tanpa membuka pengaturan). Hanya GAYA yang ditulis; field tampilan lain tidak disentuh.
     * Gaya yang aktif dicatat sebelum dimatikan sehingga ON berikutnya memakai gaya yang sama ([com.localify.app.domain.playback.VisualizerToggle]).
     */
    private val toggleLock = kotlinx.coroutines.sync.Mutex()

    fun toggleVideo() {
        viewModelScope.launch {
            toggleLock.lock()
            try {
            val cur = repo.observeVisualizer(VisualizerPlayer.VIDEO).first().style
            if (cur != com.localify.app.domain.playback.VisualizerStyle.OFF) repo.setVisualizerLastStyle(VisualizerPlayer.VIDEO, cur)
            repo.setVisualizerStyle(VisualizerPlayer.VIDEO, com.localify.app.domain.playback.VisualizerToggle.next(cur, repo.observeVisualizerLastStyle(VisualizerPlayer.VIDEO).first()))
            } finally { toggleLock.unlock() } // ketukan beruntun diproses berurutan (tidak membaca status yang sama dua kali)
        }
    }

    fun retain() = tap.retain()
    fun release() = tap.release()
    val sampleRate: Int get() = tap.sampleRate
    fun snapshot(dest: FloatArray): Boolean = tap.snapshot(dest)
}
