package com.localify.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import com.localify.app.data.local.dao.AiJobDao
import com.localify.app.data.local.dao.AlbumDao
import com.localify.app.data.local.dao.ArtistDao
import com.localify.app.data.local.dao.FavoriteDao
import com.localify.app.data.local.dao.FolderDao
import com.localify.app.data.local.dao.FolderRuleDao
import com.localify.app.data.local.entity.FolderRuleEntity
import com.localify.app.data.local.entity.Video
import com.localify.app.data.local.dao.VideoDao
import com.localify.app.data.local.dao.LyricsDao
import com.localify.app.data.local.dao.PlayHistoryDao
import com.localify.app.data.local.dao.PlaylistDao
import com.localify.app.data.local.dao.QueueDao
import com.localify.app.data.local.dao.SettingsDao
import com.localify.app.data.local.dao.SongDao
import com.localify.app.data.local.entity.Album
import com.localify.app.data.local.entity.AiJob
import com.localify.app.data.local.entity.AppSetting
import com.localify.app.data.local.entity.Artist
import com.localify.app.data.local.entity.Favorite
import com.localify.app.data.local.entity.Folder
import com.localify.app.data.local.entity.Lyrics
import com.localify.app.data.local.entity.PlayHistory
import com.localify.app.data.local.entity.Playlist
import com.localify.app.data.local.entity.PlaylistSong
import com.localify.app.data.local.entity.QueueItem
import com.localify.app.data.local.entity.Song

/**
 * Schema v1. Scaffold V1 (0.1.0) tidak pernah dibuild/dirilis, sehingga skema awal
 * difinalkan di versi 1. Setiap perubahan skema SETELAH ini wajib menaikkan versi
 * dan menyediakan Migration (lihat HANDOVER.md > Latest migration).
 */
@Database(
    entities = [
        Song::class, Artist::class, Album::class, Folder::class,
        Playlist::class, PlaylistSong::class, Favorite::class, PlayHistory::class,
        QueueItem::class, Lyrics::class, AppSetting::class, AiJob::class, FolderRuleEntity::class, Video::class,
        com.localify.app.data.local.entity.VideoPlayHistory::class,
        com.localify.app.data.local.entity.SubtitleEntity::class, com.localify.app.data.local.entity.VideoSubtitlePref::class,
        com.localify.app.data.local.entity.VideoSongLink::class,
        com.localify.app.data.local.entity.VideoBookmarkEntity::class,
        com.localify.app.data.local.entity.VideoPlaylistEntity::class,
        com.localify.app.data.local.entity.VideoPlaylistItemEntity::class,
        com.localify.app.data.local.entity.VideoFavoriteEntity::class,
        com.localify.app.data.local.entity.TagOverrideEntity::class,
        com.localify.app.data.local.entity.WatchHistory::class
    ],
    version = 14,
    exportSchema = true
)
abstract class LocalifyDatabase : RoomDatabase() {
    abstract fun songDao(): SongDao
    abstract fun artistDao(): ArtistDao
    abstract fun albumDao(): AlbumDao
    abstract fun folderDao(): FolderDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun favoriteDao(): FavoriteDao
    abstract fun playHistoryDao(): PlayHistoryDao
    abstract fun queueDao(): QueueDao
    abstract fun lyricsDao(): LyricsDao
    abstract fun settingsDao(): SettingsDao
    abstract fun aiJobDao(): AiJobDao
    abstract fun folderRuleDao(): FolderRuleDao
    abstract fun videoDao(): VideoDao
    abstract fun videoPlayHistoryDao(): com.localify.app.data.local.dao.VideoPlayHistoryDao
    abstract fun subtitleDao(): com.localify.app.data.local.dao.SubtitleDao
    abstract fun videoSongLinkDao(): com.localify.app.data.local.dao.VideoSongLinkDao
    abstract fun videoBookmarkDao(): com.localify.app.data.local.dao.VideoBookmarkDao
    abstract fun videoPlaylistDao(): com.localify.app.data.local.dao.VideoPlaylistDao
    abstract fun tagOverrideDao(): com.localify.app.data.local.dao.TagOverrideDao
    abstract fun watchHistoryDao(): com.localify.app.data.local.dao.WatchHistoryDao
}
