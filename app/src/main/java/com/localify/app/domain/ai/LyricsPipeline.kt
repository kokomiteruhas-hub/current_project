package com.localify.app.domain.ai

import com.localify.app.domain.audio.AudioDecodeError
import com.localify.app.domain.lyrics.LyricsOrigin
import com.localify.app.domain.audio.AudioDecodeResult
import com.localify.app.domain.model.LyricsDocument
import com.localify.app.domain.repository.AiLyricsMeta
import com.localify.app.domain.repository.WriteResult

enum class PipelineStage { READING_AUDIO, RECOGNIZING, SAVING }

enum class PipelineError {
    AI_DISABLED,
    MODEL_NOT_INSTALLED,
    ENGINE_UNAVAILABLE,
    AUDIO_UNREADABLE,
    AUDIO_TOO_LONG,
    CANCELLED,
    BUSY,
    RECOGNITION_FAILED,
    NO_LYRICS_FOUND,
    SAVE_FAILED
}

sealed interface PipelineResult {
    data class Saved(val lineCount: Int) : PipelineResult
    /** Lagu sudah punya lirik FILE / MANUAL_IMPORT / USER_EDITED dan belum ada izin mengganti. */
    data object ProtectedLyrics : PipelineResult
    data class Failed(val error: PipelineError) : PipelineResult
}

/**
 * Alur utuh pembuatan lirik AI untuk satu lagu: baca audio, kenali, rapikan, simpan.
 * Bagian-bagiannya disuntikkan sebagai fungsi agar mudah dites; modul AI tidak menyentuh DAO.
 * Penulisan database hanya terjadi di langkah terakhir, jadi pembatalan tidak meninggalkan data setengah jadi.
 */
class LyricsPipeline(
    private val decode: suspend (audioUri: String) -> AudioDecodeResult,
    private val recognize: suspend (AiModelSpec, FloatArray, String, (Int) -> Unit) -> RecognizeResult,
    private val save: suspend (String, LyricsDocument, AiLyricsMeta, Boolean) -> WriteResult,
    private val existingOrigin: suspend (songId: String) -> String?,
    private val settings: suspend () -> AiSettings
) {
    suspend fun generate(
        songId: String,
        audioUri: String,
        confirmedReplace: Boolean = false,
        onProgress: (PipelineStage, Int) -> Unit = { _, _ -> }
    ): PipelineResult {
        val s = settings()
        if (!s.enabled) return PipelineResult.Failed(PipelineError.AI_DISABLED)
        val spec = ModelCatalog.byId(s.activeModelId) ?: return PipelineResult.Failed(PipelineError.MODEL_NOT_INSTALLED)

        val origin = existingOrigin(songId)
        if (origin != null && origin != LyricsOrigin.AI_GENERATED && !confirmedReplace) return PipelineResult.ProtectedLyrics

        onProgress(PipelineStage.READING_AUDIO, 0)
        val pcm = when (val d = decode(audioUri)) {
            is AudioDecodeResult.Ok -> d.pcm
            is AudioDecodeResult.Failed -> return PipelineResult.Failed(mapAudio(d.error))
        }

        onProgress(PipelineStage.RECOGNIZING, 0)
        val segments = when (val r = recognize(spec, pcm, s.defaultLanguage) { onProgress(PipelineStage.RECOGNIZING, it.coerceIn(0, 100)) }) {
            is RecognizeResult.Ok -> r.segments
            is RecognizeResult.Failed -> return PipelineResult.Failed(mapRecognize(r.error))
        }

        val document = LyricsPostProcessor.toDocument(segments)
        if (document.lines.isEmpty()) return PipelineResult.Failed(PipelineError.NO_LYRICS_FOUND)

        onProgress(PipelineStage.SAVING, 100)
        val meta = AiLyricsMeta(
            language = s.defaultLanguage.takeIf { it != "auto" },
            generator = spec.id,
            timingQuality = TIMING_ESTIMATED
        )
        return when (save(songId, document, meta, confirmedReplace)) {
            WriteResult.WRITTEN -> PipelineResult.Saved(document.lines.size)
            WriteResult.SKIPPED_PROTECTED -> PipelineResult.ProtectedLyrics
            WriteResult.INVALID -> PipelineResult.Failed(PipelineError.SAVE_FAILED)
        }
    }

    private fun mapAudio(e: AudioDecodeError): PipelineError = when (e) {
        AudioDecodeError.TOO_LONG -> PipelineError.AUDIO_TOO_LONG
        AudioDecodeError.CANCELLED -> PipelineError.CANCELLED
        else -> PipelineError.AUDIO_UNREADABLE
    }

    private fun mapRecognize(e: RecognizeError): PipelineError = when (e) {
        RecognizeError.ENGINE_UNAVAILABLE -> PipelineError.ENGINE_UNAVAILABLE
        RecognizeError.MODEL_MISSING -> PipelineError.MODEL_NOT_INSTALLED
        RecognizeError.BUSY -> PipelineError.BUSY
        RecognizeError.CANCELLED -> PipelineError.CANCELLED
        RecognizeError.MODEL_LOAD_FAILED, RecognizeError.FAILED -> PipelineError.RECOGNITION_FAILED
    }

    private companion object {
        /** Waktu per kata berasal dari perkiraan whisper.cpp (bukan penyelarasan paksa). Hanya disimpan bila lirik punya waktu per kata. */
        const val TIMING_ESTIMATED = "ESTIMATED"
    }
}
