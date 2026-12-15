package com.localify.app.di

import android.net.Uri
import com.localify.app.data.local.LocalifyDatabase
import com.localify.app.data.local.dao.AiJobDao
import com.localify.app.data.repository.LocalAiJobRepository
import com.localify.app.domain.ai.LyricsJobRepository
import com.localify.app.data.ai.AudioDecoder
import com.localify.app.data.ai.WhisperRecognizer
import com.localify.app.domain.ai.AiSettingsRepository
import com.localify.app.domain.ai.LyricsPipeline
import com.localify.app.domain.repository.LyricsRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.first
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AiModule {
    @Provides
    @Singleton
    fun provideLyricsJobRepository(db: LocalifyDatabase, dao: AiJobDao): LyricsJobRepository =
        LocalAiJobRepository(db, dao)
    @Provides
    @Singleton
    fun provideLyricsPipeline(
        decoder: AudioDecoder,
        recognizer: WhisperRecognizer,
        lyrics: LyricsRepository,
        aiSettings: AiSettingsRepository
    ): LyricsPipeline = LyricsPipeline(
        decode = { uri -> decoder.decode(Uri.parse(uri)) },
        recognize = { spec, pcm, language, progress -> recognizer.recognize(spec, pcm, language, progress) },
        save = { songId, document, meta, confirmed -> lyrics.saveAiGenerated(songId, document, meta, confirmed) },
        existingOrigin = { songId -> lyrics.observeOrigin(songId).first() },
        settings = { aiSettings.observe().first() }
    )
}
