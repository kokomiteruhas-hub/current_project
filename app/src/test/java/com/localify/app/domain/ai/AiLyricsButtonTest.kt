package com.localify.app.domain.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class AiLyricsButtonTest {

    private fun job(status: AiJobStatus, progress: Int = 0, error: String? = null) =
        LyricsJob(1L, "s", "m", null, status, progress, 1, error, 1L, null)

    private fun state(
        origin: String? = null,
        enabled: Boolean = true,
        installed: Boolean = true,
        job: LyricsJob? = null
    ) = AiLyricsButton.from(origin, enabled, installed, job)

    @Test fun protectedOrigins_needConfirmation() {
        for (o in listOf("FILE", "MANUAL_IMPORT", "USER_EDITED")) {
            assertEquals(o, AiLyricsButtonState.Available(regenerate = true, needsConfirm = true), state(origin = o))
        }
    }

    @Test fun activeJob_showsProgress() {
        assertEquals(AiLyricsButtonState.InProgress(0, true), state(job = job(AiJobStatus.QUEUED)))
        assertEquals(AiLyricsButtonState.InProgress(42, false), state(job = job(AiJobStatus.RUNNING, 42)))
        assertEquals(AiLyricsButtonState.InProgress(100, false), state(job = job(AiJobStatus.RUNNING, 250)))
    }

    @Test fun activeJob_beatsEverything() {
        assertEquals(
            AiLyricsButtonState.InProgress(10, false),
            state(origin = "FILE", enabled = false, installed = false, job = job(AiJobStatus.RUNNING, 10))
        )
    }

    @Test fun aiOff_disables() {
        assertEquals(AiLyricsButtonState.Disabled(AiDisabledReason.AI_OFF), state(enabled = false))
    }

    @Test fun modelMissing_disables() {
        assertEquals(AiLyricsButtonState.Disabled(AiDisabledReason.MODEL_MISSING), state(installed = false))
    }

    @Test fun noLyrics_available() {
        assertEquals(AiLyricsButtonState.Available(false), state())
    }

    @Test fun aiLyrics_offersRegenerate() {
        assertEquals(AiLyricsButtonState.Available(true), state(origin = "AI_GENERATED"))
    }

    @Test fun failedJob_showsReason() {
        assertEquals(
            AiLyricsButtonState.Failed("Lagu lebih dari 15 menit, terlalu panjang."),
            state(job = job(AiJobStatus.FAILED, error = "AUDIO_TOO_LONG"))
        )
    }

    @Test fun doneOrCancelled_isAvailable() {
        assertEquals(AiLyricsButtonState.Available(true), state(origin = "AI_GENERATED", job = job(AiJobStatus.DONE)))
        assertEquals(AiLyricsButtonState.Available(false), state(job = job(AiJobStatus.CANCELLED)))
    }

    @Test fun aiOff_disablesEvenForProtectedOrigins() {
        assertEquals(AiLyricsButtonState.Disabled(AiDisabledReason.AI_OFF), state(origin = "FILE", enabled = false))
        assertEquals(AiLyricsButtonState.Disabled(AiDisabledReason.MODEL_MISSING), state(origin = "USER_EDITED", installed = false))
    }

    @Test fun failedJob_stillShownForProtectedOrigins() {
        assertEquals(
            AiLyricsButtonState.Failed("Lirik gagal disimpan."),
            state(origin = "FILE", job = job(AiJobStatus.FAILED, error = "SAVE_FAILED"))
        )
    }

    @Test fun disabled_beatsFailed() {
        assertEquals(AiLyricsButtonState.Disabled(AiDisabledReason.AI_OFF), state(enabled = false, job = job(AiJobStatus.FAILED, error = "SAVE_FAILED")))
    }

    @Test fun errorText_coversEveryKnownCode() {
        val codes = PipelineError.values().map { it.name } +
            listOf(LyricsQueueRunner.ERR_SONG_MISSING, LyricsQueueRunner.ERR_PROTECTED_LYRICS, BlockReason.NOT_ENOUGH_SPACE.name)
        for (c in codes) assertNotEquals(c, AiLyricsButton.GENERIC_ERROR, AiLyricsButton.errorText(c))
        assertEquals(AiLyricsButton.GENERIC_ERROR, AiLyricsButton.errorText(null))
        assertEquals(AiLyricsButton.GENERIC_ERROR, AiLyricsButton.errorText("KODE_ASING"))
    }
}
