package com.localify.app.di

import com.localify.app.data.ai.LocalAiSettingsRepository
import com.localify.app.data.repository.LocalCatalogRepository
import com.localify.app.data.repository.LocalDiscoveryRepository
import com.localify.app.data.repository.LocalLyricsRepository
import com.localify.app.data.repository.LocalSettingsRepository
import com.localify.app.data.repository.LocalStatsRepository
import com.localify.app.data.repository.LocalLibraryRepository
import com.localify.app.data.repository.LocalPlaylistRepository
import com.localify.app.data.repository.LocalScanRepository
import com.localify.app.data.scanner.ScanCoordinator
import com.localify.app.domain.ai.AiSettingsRepository
import com.localify.app.domain.repository.LibraryScanner
import com.localify.app.domain.repository.PlaybackController
import com.localify.app.domain.repository.PlaylistRepository
import com.localify.app.playback.EqualizerManager
import com.localify.app.playback.PlayerManager
import com.localify.app.domain.repository.ScanRepository
import com.localify.app.domain.repository.CatalogRepository
import com.localify.app.domain.repository.DiscoveryRepository
import com.localify.app.domain.repository.EqualizerController
import com.localify.app.domain.repository.LyricsRepository
import com.localify.app.domain.repository.SettingsRepository
import com.localify.app.domain.repository.StatsRepository
import com.localify.app.domain.repository.LibraryRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {
    @Binds @Singleton
    abstract fun bindVideoDimsSource(impl: com.localify.app.data.scanner.MediaExtractorDimsSource): com.localify.app.data.scanner.VideoDimsSource

    @Binds @Singleton
    abstract fun bindLibraryRepository(impl: LocalLibraryRepository): LibraryRepository

    @Binds @Singleton
    abstract fun bindCatalogRepository(impl: LocalCatalogRepository): CatalogRepository

    @Binds @Singleton
    abstract fun bindPlaylistRepository(impl: LocalPlaylistRepository): PlaylistRepository

    @Binds @Singleton
    abstract fun bindScanRepository(impl: LocalScanRepository): ScanRepository

    @Binds @Singleton
    abstract fun bindFolderRuleRepository(impl: com.localify.app.data.repository.LocalFolderRuleRepository): com.localify.app.domain.repository.FolderRuleRepository

    @Binds @Singleton
    abstract fun bindBookmarkRepository(impl: com.localify.app.data.repository.LocalBookmarkRepository): com.localify.app.domain.repository.BookmarkRepository

    @Binds @Singleton
    abstract fun bindSubtitleRepository(impl: com.localify.app.data.repository.LocalSubtitleRepository): com.localify.app.domain.repository.SubtitleRepository

    @Binds @Singleton
    abstract fun bindVideoRepository(impl: com.localify.app.data.repository.LocalVideoRepository): com.localify.app.domain.repository.VideoRepository

    @Binds @Singleton
    abstract fun bindLyricsBatchRepository(impl: com.localify.app.data.repository.LocalLyricsBatchRepository): com.localify.app.domain.repository.LyricsBatchRepository

    @Binds @Singleton
    abstract fun bindLibraryScanner(impl: ScanCoordinator): LibraryScanner

    @Binds @Singleton
    abstract fun bindPlaybackController(impl: PlayerManager): PlaybackController

    @Binds @Singleton
    abstract fun bindLyricsRepository(impl: LocalLyricsRepository): LyricsRepository

    @Binds @Singleton
    abstract fun bindDiscoveryRepository(impl: LocalDiscoveryRepository): DiscoveryRepository

    @Binds @Singleton
    abstract fun bindStatsRepository(impl: LocalStatsRepository): StatsRepository

    @Binds @Singleton
    abstract fun bindSettingsRepository(impl: LocalSettingsRepository): SettingsRepository

    @Binds @Singleton
    abstract fun bindEqualizerController(impl: EqualizerManager): EqualizerController

    @Binds @Singleton
    abstract fun bindAiSettingsRepository(impl: LocalAiSettingsRepository): AiSettingsRepository
}
