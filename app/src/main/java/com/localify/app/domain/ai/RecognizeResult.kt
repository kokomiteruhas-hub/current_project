package com.localify.app.domain.ai

enum class RecognizeError {
    ENGINE_UNAVAILABLE,
    MODEL_MISSING,
    MODEL_LOAD_FAILED,
    BUSY,
    CANCELLED,
    FAILED
}

sealed interface RecognizeResult {
    class Ok(val segments: List<RawSegment>, val elapsedMs: Long) : RecognizeResult
    data class Failed(val error: RecognizeError) : RecognizeResult
}
