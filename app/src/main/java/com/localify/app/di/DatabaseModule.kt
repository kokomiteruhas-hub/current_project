package com.localify.app.di

import android.content.Context
import androidx.room.Room
import com.localify.app.data.local.LocalifyDatabase
import com.localify.app.data.local.dao.AlbumDao
import com.localify.app.data.local.dao.ArtistDao
import com.localify.app.data.local.dao.FavoriteDao
import com.localify.app.data.local.dao.FolderDao
import com.localify.app.data.local.dao.PlaylistDao
import com.localify.app.data.local.dao.AiJobDao
import com.localify.app.data.local.dao.LyricsDao
import com.localify.app.data.local.dao.PlayHistoryDao
import com.localify.app.data.local.dao.QueueDao
import com.localify.app.data.local.dao.SettingsDao
import com.localify.app.data.local.dao.SongDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    // Tidak memakai fallbackToDestructiveMigration: data pengguna tidak boleh hilang.
    @Provides @Singleton
    fun provideDatabase(@ApplicationContext context: Context): LocalifyDatabase =
        Room.databaseBuilder(context, LocalifyDatabase::class.java, "localify.db").addMigrations(com.localify.app.data.local.MIGRATION_1_2, com.localify.app.data.local.MIGRATION_2_3, com.localify.app.data.local.MIGRATION_3_4, com.localify.app.data.local.MIGRATION_4_5, com.localify.app.data.local.MIGRATION_5_6, com.localify.app.data.local.MIGRATION_6_7, com.localify.app.data.local.MIGRATION_7_8, com.localify.app.data.local.MIGRATION_8_9, com.localify.app.data.local.MIGRATION_9_10, com.localify.app.data.local.MIGRATION_10_11, com.localify.app.data.local.MIGRATION_11_12, com.localify.app.data.local.MIGRATION_12_13, com.localify.app.data.local.MIGRATION_13_14).build()

    @Provides fun provideSongDao(db: LocalifyDatabase): SongDao = db.songDao()
    @Provides fun providePlaylistDao(db: LocalifyDatabase): PlaylistDao = db.playlistDao()
    @Provides fun provideFavoriteDao(db: LocalifyDatabase): FavoriteDao = db.favoriteDao()
    @Provides fun provideArtistDao(db: LocalifyDatabase): ArtistDao = db.artistDao()
    @Provides fun provideAlbumDao(db: LocalifyDatabase): AlbumDao = db.albumDao()
    @Provides fun provideFolderDao(db: LocalifyDatabase): FolderDao = db.folderDao()
    @Provides fun providePlayHistoryDao(db: LocalifyDatabase): PlayHistoryDao = db.playHistoryDao()
    @Provides fun provideLyricsDao(db: LocalifyDatabase): LyricsDao = db.lyricsDao()
    @Provides fun provideAiJobDao(db: LocalifyDatabase): AiJobDao = db.aiJobDao()
    @Provides fun provideQueueDao(db: LocalifyDatabase): QueueDao = db.queueDao()
    @Provides fun provideFolderRuleDao(db: LocalifyDatabase): com.localify.app.data.local.dao.FolderRuleDao = db.folderRuleDao()
    @Provides fun provideVideoDao(db: LocalifyDatabase): com.localify.app.data.local.dao.VideoDao = db.videoDao()
    @Provides fun provideVideoPlayHistoryDao(db: LocalifyDatabase): com.localify.app.data.local.dao.VideoPlayHistoryDao = db.videoPlayHistoryDao()
    @Provides fun provideSubtitleDao(db: LocalifyDatabase): com.localify.app.data.local.dao.SubtitleDao = db.subtitleDao()
    @Provides fun provideVideoSongLinkDao(db: LocalifyDatabase): com.localify.app.data.local.dao.VideoSongLinkDao = db.videoSongLinkDao()
    @Provides fun provideVideoBookmarkDao(db: LocalifyDatabase): com.localify.app.data.local.dao.VideoBookmarkDao = db.videoBookmarkDao()
    @Provides fun provideTagOverrideDao(db: LocalifyDatabase): com.localify.app.data.local.dao.TagOverrideDao = db.tagOverrideDao()
    @Provides fun provideVideoPlaylistDao(db: LocalifyDatabase): com.localify.app.data.local.dao.VideoPlaylistDao = db.videoPlaylistDao()
    @Provides fun provideWatchHistoryDao(db: LocalifyDatabase): com.localify.app.data.local.dao.WatchHistoryDao = db.watchHistoryDao()
    @Provides fun provideSettingsDao(db: LocalifyDatabase): SettingsDao = db.settingsDao()
}
