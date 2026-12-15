package com.localify.app.domain.ai

import com.localify.app.domain.lyrics.LyricsOrigin

enum class AiDisabledReason { AI_OFF, MODEL_MISSING }

sealed interface AiLyricsButtonState {
    /** Tidak dipakai lagi oleh [AiLyricsButton.from] (lirik buatan manusia kini memakai needsConfirm); dipertahankan sebagai keadaan awal. */
    data object Hidden : AiLyricsButtonState
    data class Disabled(val reason: AiDisabledReason) : AiLyricsButtonState
    /** [needsConfirm]: lirik saat ini dari file/impor/suntingan, jadi mengganti butuh konfirmasi pengguna. */
    data class Available(val regenerate: Boolean, val needsConfirm: Boolean = false) : AiLyricsButtonState
    data class InProgress(val percent: Int, val waiting: Boolean) : AiLyricsButtonState
    data class Failed(val message: String) : AiLyricsButtonState
}

/** Aturan tampilan tombol "Buat lirik (AI)" di Now Playing. */
object AiLyricsButton {
    const val GENERIC_ERROR = "Gagal membuat lirik."

    fun from(
        origin: String?,
        aiEnabled: Boolean,
        modelInstalled: Boolean,
        latestJob: LyricsJob?
    ): AiLyricsButtonState {
        if (latestJob != null && (latestJob.status == AiJobStatus.QUEUED || latestJob.status == AiJobStatus.RUNNING)) {
            return AiLyricsButtonState.InProgress(
                percent = latestJob.progress.coerceIn(0, 100),
                waiting = latestJob.status == AiJobStatus.QUEUED
            )
        }
        if (!aiEnabled) return AiLyricsButtonState.Disabled(AiDisabledReason.AI_OFF)
        if (!modelInstalled) return AiLyricsButtonState.Disabled(AiDisabledReason.MODEL_MISSING)
        if (latestJob != null && latestJob.status == AiJobStatus.FAILED) {
            return AiLyricsButtonState.Failed(errorText(latestJob.error))
        }
        val human = origin != null && origin != LyricsOrigin.AI_GENERATED
        return AiLyricsButtonState.Available(regenerate = origin != null, needsConfirm = human)
    }

    /** Menerjemahkan kode alasan gagal (kolom error antrean) menjadi kalimat untuk pengguna. */
    fun errorText(code: String?): String = when (code) {
        LyricsQueueRunner.ERR_SONG_MISSING -> "File lagu tidak ditemukan."
        LyricsQueueRunner.ERR_PROTECTED_LYRICS -> "Lagu ini sudah punya lirik dari file atau suntinganmu, jadi tidak diganti."
        BlockReason.NOT_ENOUGH_SPACE.name -> "Ruang penyimpanan kurang."
        PipelineError.AI_DISABLED.name -> "Lirik AI dimatikan di Pengaturan."
        PipelineError.MODEL_NOT_INSTALLED.name -> "Model AI belum terpasang."
        PipelineError.ENGINE_UNAVAILABLE.name -> "Mesin AI tidak bisa dipakai di perangkat ini."
        PipelineError.AUDIO_UNREADABLE.name -> "File lagu tidak bisa dibaca."
        PipelineError.AUDIO_TOO_LONG.name -> "Lagu lebih dari 15 menit, terlalu panjang."
        PipelineError.CANCELLED.name -> "Dibatalkan."
        PipelineError.BUSY.name -> "Mesin AI sedang sibuk."
        PipelineError.RECOGNITION_FAILED.name -> "Pengenalan suara gagal."
        PipelineError.NO_LYRICS_FOUND.name -> "Tidak ada lirik yang terdeteksi (mungkin lagu instrumental)."
        PipelineError.SAVE_FAILED.name -> "Lirik gagal disimpan."
        else -> GENERIC_ERROR
    }
}
