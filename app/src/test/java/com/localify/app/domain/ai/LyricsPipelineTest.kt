package com.localify.app.domain.ai

import com.localify.app.domain.audio.AudioDecodeError
import com.localify.app.domain.audio.AudioDecodeResult
import com.localify.app.domain.model.LyricsDocument
import com.localify.app.domain.repository.AiLyricsMeta
import com.localify.app.domain.repository.WriteResult
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsPipelineTest {

    private class Saved(val songId: String, val doc: LyricsDocument, val meta: AiLyricsMeta, val confirmed: Boolean)

    private class Rig(
        var settings: AiSettings = AiSettings(enabled = true),
        var origin: String? = null,
        var decodeResult: AudioDecodeResult = AudioDecodeResult.Ok(FloatArray(16_000)),
        var recognizeResult: RecognizeResult = RecognizeResult.Ok(
            listOf(RawSegment(0, 1000, "Hello"), RawSegment(2000, 3000, "World")), 10
        ),
        var saveResult: WriteResult = WriteResult.WRITTEN
    ) {
        var decodeCalls = 0
        var recognizeCalls = 0
        var lastLanguage: String? = null
        val saves = mutableListOf<Saved>()
        val stages = mutableListOf<PipelineStage>()

        val pipeline = LyricsPipeline(
            decode = { _ -> decodeCalls++; decodeResult },
            recognize = { _, _, lang, progress -> recognizeCalls++; lastLanguage = lang; progress(50); recognizeResult },
            save = { id, doc, meta, confirmed -> saves.add(Saved(id, doc, meta, confirmed)); saveResult },
            existingOrigin = { _ -> origin },
            settings = { settings }
        )

        fun run(confirmed: Boolean = false): PipelineResult = runBlocking {
            pipeline.generate("s1", "content://lagu", confirmed) { stage, _ -> stages.add(stage) }
        }
    }

    @Test fun happyPath_savesDocumentAndReportsStages() {
        val rig = Rig()
        assertEquals(PipelineResult.Saved(2), rig.run())
        assertEquals(listOf(PipelineStage.READING_AUDIO, PipelineStage.RECOGNIZING, PipelineStage.SAVING), rig.stages.distinct())
        val saved = rig.saves.single()
        assertEquals("s1", saved.songId)
        assertEquals(listOf("Hello", "World"), saved.doc.lines.map { it.text })
        assertEquals(ModelCatalog.BASE.id, saved.meta.generator)
        assertNull(saved.meta.language)
        assertEquals("auto", rig.lastLanguage)
    }

    @Test fun explicitLanguage_isPassedToEngineAndMeta() {
        val rig = Rig(settings = AiSettings(enabled = true, defaultLanguage = "ja"))
        rig.run()
        assertEquals("ja", rig.lastLanguage)
        assertEquals("ja", rig.saves.single().meta.language)
    }

    @Test fun disabled_doesNothing() {
        val rig = Rig(settings = AiSettings(enabled = false))
        assertEquals(PipelineResult.Failed(PipelineError.AI_DISABLED), rig.run())
        assertEquals(0, rig.decodeCalls)
    }

    @Test fun protectedLyrics_stopBeforeAnyWork_unlessConfirmed() {
        for (origin in listOf("FILE", "MANUAL_IMPORT", "USER_EDITED")) {
            val rig = Rig(origin = origin)
            assertEquals(PipelineResult.ProtectedLyrics, rig.run())
            assertEquals(0, rig.decodeCalls)
            assertTrue(rig.saves.isEmpty())
        }
        val confirmed = Rig(origin = "FILE")
        assertEquals(PipelineResult.Saved(2), confirmed.run(confirmed = true))
        assertTrue(confirmed.saves.single().confirmed)
        val ai = Rig(origin = "AI_GENERATED")
        assertEquals(PipelineResult.Saved(2), ai.run())
    }

    @Test fun tooLongAudio_isReportedAndEngineNotCalled() {
        val rig = Rig(decodeResult = AudioDecodeResult.Failed(AudioDecodeError.TOO_LONG))
        assertEquals(PipelineResult.Failed(PipelineError.AUDIO_TOO_LONG), rig.run())
        assertEquals(0, rig.recognizeCalls)
    }

    @Test fun missingModel_isReportedAndNothingSaved() {
        val rig = Rig(recognizeResult = RecognizeResult.Failed(RecognizeError.MODEL_MISSING))
        assertEquals(PipelineResult.Failed(PipelineError.MODEL_NOT_INSTALLED), rig.run())
        assertTrue(rig.saves.isEmpty())
    }

    @Test fun onlyNoiseSegments_meansNoLyricsFound() {
        val rig = Rig(recognizeResult = RecognizeResult.Ok(listOf(RawSegment(0, 1000, "[Music]"), RawSegment(1000, 2000, "\u266A")), 5))
        assertEquals(PipelineResult.Failed(PipelineError.NO_LYRICS_FOUND), rig.run())
        assertTrue(rig.saves.isEmpty())
    }

    @Test fun writeOutcomes_areMapped() {
        assertEquals(PipelineResult.Failed(PipelineError.SAVE_FAILED), Rig(saveResult = WriteResult.INVALID).run())
        assertEquals(PipelineResult.ProtectedLyrics, Rig(saveResult = WriteResult.SKIPPED_PROTECTED).run())
    }
}
