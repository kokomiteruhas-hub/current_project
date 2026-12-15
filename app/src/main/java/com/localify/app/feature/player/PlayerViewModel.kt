package com.localify.app.feature.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localify.app.domain.model.PlaybackState
import com.localify.app.domain.repository.LibraryRepository
import com.localify.app.domain.repository.PlaybackController
import com.localify.app.domain.usecase.SetFavoriteUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class PlayerViewModel @Inject constructor(
    private val controller: PlaybackController,
    library: LibraryRepository,
    private val setFavoriteUseCase: SetFavoriteUseCase
) : ViewModel() {
    val state: StateFlow<PlaybackState> = controller.state
    val favoriteIds: StateFlow<Set<String>> = library.observeFavoriteIds()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    init { controller.connect() }

    fun togglePlayPause() = controller.togglePlayPause()
    fun next() = controller.next()
    fun setSpeed(speed: Float) = controller.setSpeed(speed)
    fun setSleepTimer(minutes: Int) = controller.setSleepTimer(minutes)
    fun sleepAtEndOfTrack() = controller.sleepAtEndOfTrack()
    fun cancelSleepTimer() = controller.cancelSleepTimer()
    fun previous() = controller.previous()
    fun seekTo(positionMs: Long) = controller.seekTo(positionMs)

    // Geser bilah waktu Sedang Diputar. Video: dijeda selama geser, seek TEPAT saat lepas, lanjut hanya bila sebelumnya memutar.
    // Musik: tetap memutar selama geser (tanpa seek berulang); satu seekTo saat lepas.
    private var scrubWasPlaying: Boolean? = null
    fun scrubStart(isVideo: Boolean) {
        if (!isVideo || scrubWasPlaying != null) return
        val was = controller.isPlayWhenReady()
        scrubWasPlaying = was
        if (was) controller.pause()
    }
    fun scrubEnd(positionMs: Long, isVideo: Boolean) {
        val was = scrubWasPlaying
        scrubWasPlaying = null
        if (isVideo) com.localify.app.playback.SeekHints.set(com.localify.app.domain.video.SeekReason.SCRUB)
        controller.seekTo(positionMs)
        if (was == true) controller.resume()
    }
    fun scrubCancel() { val was = scrubWasPlaying ?: return; scrubWasPlaying = null; if (was) controller.resume() }
    fun setFavorite(songId: String, favorite: Boolean) {
        viewModelScope.launch { setFavoriteUseCase(songId, favorite) }
    }
    fun toggleShuffle() = controller.toggleShuffle()
    fun cycleRepeat() = controller.cycleRepeat()
    fun skipTo(index: Int) = controller.skipToQueueItem(index)
    fun removeFromQueue(index: Int) = controller.removeFromQueue(index)
}
