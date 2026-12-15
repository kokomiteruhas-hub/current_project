package com.localify.app.domain.playback

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Penanda "frame video pertama sudah tergambar" dari ExoPlayer di service (satu proses dengan UI). Dinaikkan tiap `onRenderedFirstFrame`; UI (geser Shorts)
 * menunggu kenaikannya setelah pindah item supaya video baru menggantikan thumbnail tetangga tanpa kilatan frame lama atau layar kosong.
 */
object VideoFirstFrame {
    private val _seq = MutableStateFlow(0L)
    val seq: StateFlow<Long> = _seq
    fun notifyRendered() { _seq.value = _seq.value + 1 }
}
