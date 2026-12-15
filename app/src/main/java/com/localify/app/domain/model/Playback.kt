package com.localify.app.domain.model

enum class RepeatMode {
    OFF, ALL, ONE;

    fun next(): RepeatMode = when (this) { OFF -> ALL; ALL -> ONE; ONE -> OFF }
}

/** Status timer tidur. */
sealed interface SleepTimer {
    data object Off : SleepTimer
    data class Countdown(val remainingMs: Long) : SleepTimer
    data object EndOfTrack : SleepTimer
}

/** Satu-satunya sumber kebenaran status pemutaran; semua UI mengamati state ini. */
data class PlaybackState(
    val current: Track? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val queue: List<Track> = emptyList(),
    val currentIndex: Int = -1,
    val hasNext: Boolean = false,
    val hasPrevious: Boolean = false,
    val speed: Float = 1f,
    val sleepTimer: SleepTimer = SleepTimer.Off,
    val error: String? = null,
    /** Item saat ini adalah video (Phase 9.3); UI video dipakai, bukan Now Playing musik. */
    val isVideo: Boolean = false,
    /** Ukuran bingkai video (piksel), rasio piksel, rotasi yang belum diterapkan, dan MIME trek video aktif. */
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
    val videoPixelRatio: Float = 1f,
    val videoRotation: Int = 0,
    val videoMime: String? = null,
    /** Mode audio saja: trek video dinonaktifkan, suara lanjut tanpa gambar. */
    val audioOnly: Boolean = false,
    val audioTracks: List<AudioTrackOption> = emptyList(),
    /** Trek subtitle tertanam di video dan baris yang sedang tampil darinya (dari pemutar; offset tidak berlaku). */
    val textTracks: List<TextTrackOption> = emptyList(),
    val embeddedCues: List<String> = emptyList(),
    /** false bila pemutar melaporkan item ini tidak bisa di-seek (berkas tanpa indeks waktu); lihat SeekAvailability. */
    val canSeek: Boolean = true
)

/** Satu video yang akan diputar. [startPositionMs] dipakai bila video ini yang dimulai (lanjut dari posisi terakhir). */
data class VideoPlayItem(
    val id: String, val title: String, val uri: String, val startPositionMs: Long = 0L,
    /** Audio tambahan pilihan pengguna untuk video ini (null = tidak ada). */
    val externalAudio: com.localify.app.domain.video.ExternalAudio? = null
)

/** Satu trek subtitle tertanam. [key] stabil (bahasa|label) untuk disimpan sebagai pilihan per video. */
data class TextTrackOption(val index: Int, val key: String, val label: String, val selected: Boolean)

/** Satu pilihan trek audio video. [index] = urutan di daftar [PlaybackState.audioTracks]. */
data class AudioTrackOption(val index: Int, val label: String, val selected: Boolean)

/** Satu entri antrean campur: lagu atau video, dalam urutan yang dilihat pengguna. */
sealed interface QueueEntry {
    data class Song(val track: Track) : QueueEntry
    data class Video(val item: VideoPlayItem, val playable: Boolean = true) : QueueEntry
}
