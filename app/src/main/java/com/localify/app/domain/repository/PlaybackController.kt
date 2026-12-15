package com.localify.app.domain.repository

import com.localify.app.domain.model.PlaybackState
import com.localify.app.domain.model.Track
import com.localify.app.domain.model.VideoPlayItem
import kotlinx.coroutines.flow.StateFlow

interface PlaybackController {
    val state: StateFlow<PlaybackState>

    /** Menyambungkan ke service pemutar (idempoten). Memulihkan antrean tersimpan. */
    fun connect()

    fun playTracks(tracks: List<Track>, startIndex: Int)
    /** Memutar daftar secara acak (mengaktifkan mode shuffle). */
    fun playShuffled(tracks: List<Track>)
    /** Memutar daftar apa adanya (urutan sudah diatur pemanggil); mematikan mode shuffle pemutar. */
    fun playPrepared(tracks: List<Track>)

    /** Memutar video (antrean homogen: mengganti antrean musik di pemutar; antrean musik tersimpan tidak disentuh). */
    fun playVideos(items: List<VideoPlayItem>, startIndex: Int)

    /** Memutar antrean campur lagu dan video (urutan sudah diatur pemanggil); Next dan otomatis lanjut melintasi keduanya. */
    /**
     * Sesi Shorts (Media Feed): video Shorts diputar di pemutar yang sama TANPA menggantikan playback utama secara permanen. Keadaan utama
     * (antrean, item aktif, posisi, play/jeda, acak, kecepatan, pilihan trek) dicatat dulu; [endShortsSession] memulihkannya persis, atau
     * mengosongkan pemutar bila sebelumnya memang tidak ada playback (tanpa state utama palsu).
     */
    fun beginShortsSession(items: List<VideoPlayItem>, startIndex: Int)
    fun endShortsSession()

    /** Menambahkan video ke AKHIR antrean yang sedang berjalan (Media Feed: video baru yang dimuat); tanpa mengubah item aktif atau posisi. */
    fun appendVideos(items: List<VideoPlayItem>)

    fun playMixed(entries: List<com.localify.app.domain.model.QueueEntry>, startIndex: Int)

    /** Menutup video: berhenti dan mengosongkan antrean video. */
    fun stopVideo()

    /** Audio saja: menonaktifkan trek video (suara lanjut tanpa gambar). */
    fun setAudioOnly(enabled: Boolean)

    /** Menonaktifkan suara video (trek audio dimatikan); false = kembali memutar suara dan memilih trek bawaan. */
    fun setAudioDisabled(disabled: Boolean)

    /** Memuat ulang antrean dengan item yang sama (posisi dan status putar dipertahankan), mis. setelah dekoder diganti. */
    fun reloadCurrent()

    /**
     * Seperti [reloadCurrent] tetapi menghentikan pemutaran dulu supaya renderer di-reset dan dekoder dibuat ulang. Tanpa ini ExoPlayer memakai kembali
     * kodek yang sudah ada untuk format yang sama (hanya flush), sehingga pilihan dekoder baru tidak berlaku. Posisi dan status putar dipertahankan.
     */
    fun reloadCurrentWithNewDecoders()

    /** Audio tambahan untuk video yang sedang diputar (null = lepas). Item dimuat ulang dengan posisi dipulihkan; trek eksternal dipilih otomatis. */
    fun setExternalAudio(audio: com.localify.app.domain.video.ExternalAudio?)

    /** Memilih trek subtitle tertanam lewat [key] ([TextTrackOption.key]); null = mematikan subtitle tertanam. */
    fun selectTextTrack(key: String?)

    /** Memilih trek audio ke-[index] dari [PlaybackState.audioTracks]. */
    fun selectAudioTrack(index: Int)
    fun setSpeed(speed: Float)
    fun setSleepTimer(minutes: Int)
    fun sleepAtEndOfTrack()
    fun cancelSleepTimer()
    fun addToQueue(track: Track)
    fun removeFromQueue(index: Int)
    fun skipToQueueItem(index: Int)
    fun togglePlayPause()

    /** Jeda/lanjut eksplisit (bukan toggle) dan niat putar saat ini (playWhenReady); dipakai geser bilah waktu: video dijeda selama geser, lanjut hanya bila sebelumnya memutar. */
    fun pause()
    fun resume()
    fun isPlayWhenReady(): Boolean
    fun next()
    fun previous()
    /** Item sebelumnya TANPA kebiasaan "ulang item bila sudah diputar > 3 dtk" (dipakai geser Shorts). */
    fun previousItem()
    fun seekTo(positionMs: Long)

    /** Posisi pemutaran saat ini (ms) dibaca langsung dari pemutar, bukan dari state yang diperbarui tiap 500 ms; dipakai ulang A-B. */
    fun currentPositionMs(): Long
    fun toggleShuffle()
    fun cycleRepeat()
}
