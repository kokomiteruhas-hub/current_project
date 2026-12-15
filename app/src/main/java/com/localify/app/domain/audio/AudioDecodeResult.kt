package com.localify.app.domain.audio

enum class AudioDecodeError {
    CANNOT_OPEN,
    NO_AUDIO_TRACK,
    UNSUPPORTED_FORMAT,
    TOO_LONG,
    CANCELLED,
    DECODE_FAILED
}

sealed interface AudioDecodeResult {
    /** [pcm] = mono 16 kHz desimal [-1, 1), siap diberikan ke mesin pengenal. */
    class Ok(val pcm: FloatArray) : AudioDecodeResult {
        val durationMs: Long get() = pcm.size * 1000L / Mono16kConverter.TARGET_RATE
    }

    data class Failed(val error: AudioDecodeError) : AudioDecodeResult
}
