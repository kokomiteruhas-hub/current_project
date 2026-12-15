package com.localify.app.data.repository

import com.localify.app.domain.playback.PlayPauseFade
import com.localify.app.data.local.SettingKeys
import com.localify.app.data.local.dao.PlayHistoryDao
import com.localify.app.data.local.dao.SettingsDao
import com.localify.app.data.local.entity.AppSetting
import com.localify.app.domain.model.ListeningStats
import com.localify.app.domain.model.PlayCount
import com.localify.app.domain.repository.SettingsRepository
import com.localify.app.domain.repository.StatsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class LocalStatsRepository @Inject constructor(
    private val dao: PlayHistoryDao,
    private val videoDao: com.localify.app.data.local.dao.VideoPlayHistoryDao
) : StatsRepository {
    /** Lagu dan video digabung: putaran, item unik, perkiraan waktu, dan peringkat teratas (video diberi label "(video)"). */
    override fun observeStats(sinceMs: Long): Flow<ListeningStats> = combine(
        combine(
            dao.observeTotalPlays(sinceMs),
            dao.observeUniqueSongs(sinceMs),
            dao.observeEstimatedMs(sinceMs)
        ) { total, unique, estimated -> Triple(total, unique, estimated) },
        combine(
            videoDao.observeTotalPlays(sinceMs),
            videoDao.observeUniqueVideos(sinceMs),
            videoDao.observeEstimatedMs(sinceMs)
        ) { total, unique, estimated -> Triple(total, unique, estimated) },
        combine(
            dao.observeTopSongs(sinceMs, TOP_LIMIT),
            videoDao.observeTopVideos(sinceMs, TOP_LIMIT),
            dao.observeTopArtists(sinceMs, TOP_LIMIT)
        ) { songs, videos, artists -> Triple(songs, videos, artists) }
    ) { songTotals, videoTotals, tops ->
        ListeningStats(
            totalPlays = songTotals.first + videoTotals.first,
            uniqueSongs = songTotals.second + videoTotals.second,
            estimatedListeningMs = songTotals.third + videoTotals.third,
            topSongs = (tops.first.map { PlayCount(it.name, it.plays) } + tops.second.map { PlayCount(it.name + " (video)", it.plays) })
                .sortedByDescending { it.plays }.take(TOP_LIMIT),
            topArtists = tops.third.map { PlayCount(it.name, it.plays) }
        )
    }

    private companion object {
        const val TOP_LIMIT = 10
    }
}

class LocalSettingsRepository @Inject constructor(private val dao: SettingsDao) : SettingsRepository {
    override fun observeCrossfadeSeconds(): Flow<Int> =
        dao.observe(SettingKeys.CROSSFADE_SECONDS).map { it?.toIntOrNull() ?: 0 }

    override fun observeBluetoothAutoPlay(): Flow<Boolean> =
        dao.observe(SettingKeys.BT_AUTOPLAY).map { it == "1" }

    override suspend fun setBluetoothAutoPlay(enabled: Boolean) {
        dao.put(AppSetting(SettingKeys.BT_AUTOPLAY, if (enabled) "1" else "0"))
    }

    override fun observeMediaStoreEnabled(): Flow<Boolean> =
        dao.observe(SettingKeys.MEDIASTORE_ENABLED).map { it == "1" }

    override suspend fun setMediaStoreEnabled(enabled: Boolean) {
        dao.put(AppSetting(SettingKeys.MEDIASTORE_ENABLED, if (enabled) "1" else "0"))
    }

    override fun observeMediaStoreVideoEnabled(): Flow<Boolean> =
        dao.observe(SettingKeys.MEDIASTORE_VIDEO_ENABLED).map { it == "1" }

    override suspend fun setMediaStoreVideoEnabled(enabled: Boolean) {
        dao.put(AppSetting(SettingKeys.MEDIASTORE_VIDEO_ENABLED, if (enabled) "1" else "0"))
    }

    override fun observeScanIncludeHidden(): Flow<Boolean> =
        dao.observe(SettingKeys.SCAN_INCLUDE_HIDDEN).map { it == "1" }

    override suspend fun setScanIncludeHidden(enabled: Boolean) {
        dao.put(AppSetting(SettingKeys.SCAN_INCLUDE_HIDDEN, if (enabled) "1" else "0"))
    }

    override fun observeVideoViewMode(): Flow<String?> = dao.observe(SettingKeys.VIDEO_VIEW_MODE)

    override suspend fun setVideoViewMode(stored: String) {
        dao.put(AppSetting(SettingKeys.VIDEO_VIEW_MODE, stored))
    }

    override fun observeVideoScaleMode(): Flow<String?> = dao.observe(SettingKeys.VIDEO_SCALE_MODE)

    override fun observeVideoAspect(): Flow<String?> = dao.observe(SettingKeys.VIDEO_ASPECT)

    override suspend fun setVideoScale(mode: String, aspect: String) {
        dao.put(AppSetting(SettingKeys.VIDEO_SCALE_MODE, mode))
        dao.put(AppSetting(SettingKeys.VIDEO_ASPECT, aspect))
    }

    override fun observeHomeHeader(): Flow<com.localify.app.domain.home.HomeHeaderSettings> = combine(
        dao.observe(SettingKeys.HOME_HEADER_ENABLED), dao.observe(SettingKeys.HOME_HEADER_AUTOSLIDE),
        dao.observe(SettingKeys.HOME_HEADER_INTERVAL), dao.observe(SettingKeys.HOME_HEADER_MOTION),
        dao.observe(SettingKeys.HOME_HEADER_SHOW_MIN), dao.observe(SettingKeys.HOME_HEADER_SHOW_MAX), dao.observe(SettingKeys.HOME_HEADER_REST_DAYS),
        dao.observe(SettingKeys.HOME_HEADER_SLOTS), dao.observe(SettingKeys.HOME_HEADER_MIN_VIDEOS), dao.observe(SettingKeys.HOME_HEADER_MIN_SONGS),
        dao.observe(SettingKeys.HOME_HEADER_REFRESH_MIN)
    ) { v -> com.localify.app.domain.home.HomeHeaderSettings.fromStored(v[0], v[1], v[2], v[3], v[4], v[5], v[6], v[7], v[8], v[9], v[10]) }

    override fun observeMediaFeed(): Flow<com.localify.app.domain.feed.MediaFeedSettings> = combine(
        dao.observe(SettingKeys.FEED_ENABLED), dao.observe(SettingKeys.FEED_PREVIEW), dao.observe(SettingKeys.FEED_PREVIEW_SEC),
        dao.observe(SettingKeys.FEED_COMMUNITY), dao.observe(SettingKeys.FEED_MUSIC), dao.observe(SettingKeys.FEED_SHORTS),
        dao.observe(SettingKeys.FEED_RANDOM_PHOTOS), dao.observe(SettingKeys.FEED_AVOID_DUP), dao.observe(SettingKeys.FEED_ORDER),
        dao.observe(SettingKeys.FEED_FILE_INFO), dao.observe(SettingKeys.FEED_MINI_LAYOUT), dao.observe(SettingKeys.FEED_PREVIEW_FPS), dao.observe(SettingKeys.FEED_AUTO_REFRESH)
    ) { v -> com.localify.app.domain.feed.MediaFeedSettings.fromStored(v[0], v[1], v[2], v[3], v[4], v[5], v[6], v[7], v[8], v[9], v[10], v[11], v[12]) }.distinctUntilChanged()

    override suspend fun setMediaFeed(settings: com.localify.app.domain.feed.MediaFeedSettings) {
        fun b(on: Boolean) = if (on) "1" else "0"
        dao.put(AppSetting(SettingKeys.FEED_ENABLED, b(settings.enabled)))
        dao.put(AppSetting(SettingKeys.FEED_PREVIEW, b(settings.previewEnabled)))
        dao.put(AppSetting(SettingKeys.FEED_PREVIEW_SEC, settings.previewSeconds.toString()))
        dao.put(AppSetting(SettingKeys.FEED_COMMUNITY, b(settings.community)))
        dao.put(AppSetting(SettingKeys.FEED_MUSIC, b(settings.music)))
        dao.put(AppSetting(SettingKeys.FEED_SHORTS, b(settings.shorts)))
        dao.put(AppSetting(SettingKeys.FEED_RANDOM_PHOTOS, b(settings.randomPhotos)))
        dao.put(AppSetting(SettingKeys.FEED_AVOID_DUP, b(settings.avoidDuplicates)))
        dao.put(AppSetting(SettingKeys.FEED_ORDER, settings.order.name))
        dao.put(AppSetting(SettingKeys.FEED_FILE_INFO, b(settings.showFileInfo)))
        dao.put(AppSetting(SettingKeys.FEED_MINI_LAYOUT, settings.miniLayout.name))
        dao.put(AppSetting(SettingKeys.FEED_PREVIEW_FPS, settings.previewFps.toString()))
        dao.put(AppSetting(SettingKeys.FEED_AUTO_REFRESH, b(settings.autoRefresh)))
    }

    override fun observeVideoGestures(): Flow<com.localify.app.domain.video.VideoGestureSettings> = combine(
        dao.observe(SettingKeys.VIDEO_GESTURE_SEEK), dao.observe(SettingKeys.VIDEO_GESTURE_BRIGHTNESS), dao.observe(SettingKeys.VIDEO_GESTURE_VOLUME),
        dao.observe(SettingKeys.VIDEO_GESTURE_DOUBLE_TAP), dao.observe(SettingKeys.VIDEO_GESTURE_ZOOM), dao.observe(SettingKeys.VIDEO_SEEK_SENSITIVITY),
        dao.observe(SettingKeys.VIDEO_GESTURE_SUBTITLE), dao.observe(SettingKeys.VIDEO_GESTURE_EXIT)
    ) { v -> com.localify.app.domain.video.VideoGestureSettings.fromStored(v[0], v[1], v[2], v[3], v[4], v[5], v[6], v[7]) }

    override suspend fun setVideoGestures(settings: com.localify.app.domain.video.VideoGestureSettings) {
        fun b(on: Boolean) = if (on) "1" else "0"
        dao.put(AppSetting(SettingKeys.VIDEO_GESTURE_SEEK, b(settings.seek)))
        dao.put(AppSetting(SettingKeys.VIDEO_GESTURE_BRIGHTNESS, b(settings.brightness)))
        dao.put(AppSetting(SettingKeys.VIDEO_GESTURE_VOLUME, b(settings.volume)))
        dao.put(AppSetting(SettingKeys.VIDEO_GESTURE_DOUBLE_TAP, b(settings.doubleTap)))
        dao.put(AppSetting(SettingKeys.VIDEO_GESTURE_ZOOM, b(settings.zoom)))
        dao.put(AppSetting(SettingKeys.VIDEO_SEEK_SENSITIVITY, settings.seekSensitivity.stored.toString()))
        dao.put(AppSetting(SettingKeys.VIDEO_GESTURE_SUBTITLE, b(settings.subtitle)))
        dao.put(AppSetting(SettingKeys.VIDEO_GESTURE_EXIT, b(settings.exitTap)))
    }

    override fun observeVideoStereoMode(): Flow<Int> = dao.observe(SettingKeys.VIDEO_STEREO_MODE).map { it?.toIntOrNull() ?: 0 }
    override suspend fun setVideoStereoMode(mode: Int) { dao.put(AppSetting(SettingKeys.VIDEO_STEREO_MODE, mode.toString())) }
    override fun observeVideoAudioSw(): Flow<Boolean> = dao.observe(SettingKeys.VIDEO_AUDIO_SW).map { it == "1" }
    override suspend fun setVideoAudioSw(enabled: Boolean) { dao.put(AppSetting(SettingKeys.VIDEO_AUDIO_SW, if (enabled) "1" else "0")) }
    override fun observeVideoDecoderSw(): Flow<Boolean> = dao.observe(SettingKeys.VIDEO_DECODER_SW).map { it == "1" }
    override suspend fun setVideoDecoderSw(enabled: Boolean) { dao.put(AppSetting(SettingKeys.VIDEO_DECODER_SW, if (enabled) "1" else "0")) }
    override fun observeVideoAudioSync(videoId: String): Flow<Int> = dao.observe(SettingKeys.videoAudioSync(videoId)).map { it?.toIntOrNull() ?: 0 }
    override suspend fun setVideoAudioSync(videoId: String, ms: Int) {
        val v = com.localify.app.domain.audio.AudioSync.clamp(ms)
        if (v == 0) dao.delete(SettingKeys.videoAudioSync(videoId)) else dao.put(AppSetting(SettingKeys.videoAudioSync(videoId), v.toString()))
    }

    override fun observeVideoExternalAudio(videoId: String): Flow<com.localify.app.domain.video.ExternalAudio?> =
        dao.observe(SettingKeys.videoExtAudio(videoId)).map { com.localify.app.domain.video.ExternalAudio.decode(it) }

    override suspend fun setVideoExternalAudio(videoId: String, audio: com.localify.app.domain.video.ExternalAudio?) {
        if (audio == null) dao.delete(SettingKeys.videoExtAudio(videoId))
        else dao.put(AppSetting(SettingKeys.videoExtAudio(videoId), audio.encode()))
    }

    override fun observeImmersive(): Flow<com.localify.app.domain.ui.ImmersiveSettings> = combine(
        combine(
            dao.observe(SettingKeys.IMMERSIVE_MUSIC), dao.observe(SettingKeys.IMMERSIVE_LYRICS), dao.observe(SettingKeys.IMMERSIVE_LIBRARY),
            dao.observe(SettingKeys.IMMERSIVE_HOME), dao.observe(SettingKeys.IMMERSIVE_SETTINGS)
        ) { m, l, b, h, s -> com.localify.app.domain.ui.ImmersiveSettings(music = m != "0", lyrics = l == "1", library = b == "1", home = h == "1", settings = s == "1") },
        dao.observe(SettingKeys.STATUS_BAR_SEARCH_STUDIO)
    ) { base, sb -> base.copy(statusBarImmersive = sb != "0") } // bawaan ON (belum pernah disimpan = tampil)

    override suspend fun setImmersive(settings: com.localify.app.domain.ui.ImmersiveSettings) {
        dao.put(AppSetting(SettingKeys.IMMERSIVE_MUSIC, if (settings.music) "1" else "0"))
        dao.put(AppSetting(SettingKeys.IMMERSIVE_LYRICS, if (settings.lyrics) "1" else "0"))
        dao.put(AppSetting(SettingKeys.IMMERSIVE_LIBRARY, if (settings.library) "1" else "0"))
        dao.put(AppSetting(SettingKeys.IMMERSIVE_HOME, if (settings.home) "1" else "0"))
        dao.put(AppSetting(SettingKeys.IMMERSIVE_SETTINGS, if (settings.settings) "1" else "0"))
        dao.put(AppSetting(SettingKeys.STATUS_BAR_SEARCH_STUDIO, if (settings.statusBarImmersive) "1" else "0"))
    }

    override suspend fun getFeaturedHistory(): String? = dao.observe(SettingKeys.HOME_FEATURED_HISTORY).first()

    override suspend fun setFeaturedHistory(value: String) {
        dao.put(AppSetting(SettingKeys.HOME_FEATURED_HISTORY, value))
    }

    private class VisKeys(val style: String, val intensity: String, val variant: String, val pos: String, val size: String, val bg: String, val opacity: String,
        val design: String, val colorMode: String, val palette: String, val hue: String)

    private fun visKeys(p: com.localify.app.domain.playback.VisualizerPlayer) = when (p) {
        com.localify.app.domain.playback.VisualizerPlayer.MUSIC -> VisKeys(
            SettingKeys.VISUALIZER_STYLE, SettingKeys.VISUALIZER_INTENSITY, SettingKeys.VIS_MUSIC_VARIANT, SettingKeys.VIS_MUSIC_POSITION,
            SettingKeys.VIS_MUSIC_SIZE, SettingKeys.VIS_MUSIC_BG, SettingKeys.VIS_MUSIC_OPACITY,
            SettingKeys.VIS_MUSIC_DESIGN, SettingKeys.VIS_MUSIC_COLOR_MODE, SettingKeys.VIS_MUSIC_PALETTE, SettingKeys.VIS_MUSIC_HUE
        )
        com.localify.app.domain.playback.VisualizerPlayer.VIDEO -> VisKeys(
            SettingKeys.VIS_VIDEO_STYLE, SettingKeys.VIS_VIDEO_INTENSITY, SettingKeys.VIS_VIDEO_VARIANT, SettingKeys.VIS_VIDEO_POSITION,
            SettingKeys.VIS_VIDEO_SIZE, SettingKeys.VIS_VIDEO_BG, SettingKeys.VIS_VIDEO_OPACITY,
            SettingKeys.VIS_VIDEO_DESIGN, SettingKeys.VIS_VIDEO_COLOR_MODE, SettingKeys.VIS_VIDEO_PALETTE, SettingKeys.VIS_VIDEO_HUE
        )
    }

    /** Pengaturan tampilan terpisah per pemutar; kepekaan dentuman dan penyelarasan waktu satu untuk keduanya (soal suara, bukan tampilan). */
    override fun observeVisualizer(player: com.localify.app.domain.playback.VisualizerPlayer): Flow<com.localify.app.domain.playback.VisualizerSettings> {
        val k = visKeys(player)
        return combine(
            listOf(
                dao.observe(k.style), dao.observe(k.intensity), dao.observe(SettingKeys.VISUALIZER_DELAY_MS), dao.observe(SettingKeys.VISUALIZER_THUMP),
                dao.observe(k.variant), dao.observe(k.pos), dao.observe(k.size), dao.observe(k.bg), dao.observe(k.opacity),
                dao.observe(SettingKeys.VISUALIZER_BASS_RES),
                dao.observe(k.design), dao.observe(k.colorMode), dao.observe(k.palette), dao.observe(k.hue),
                dao.observe(SettingKeys.VIS_REFLECTION), dao.observe(SettingKeys.VIS_POWER_SOURCE), dao.observe(SettingKeys.VIS_POWER_MANUAL),
                dao.observe(SettingKeys.VIS_VIDEO_AMBIENT_ALSO)
            )
        ) { a ->
            val style = com.localify.app.domain.playback.VisualizerStyle.fromStored(a[0])
            com.localify.app.domain.playback.VisualizerSettings(
                style = style,
                intensity = com.localify.app.domain.playback.VisualizerIntensity.fromStored(a[1]),
                delayMs = com.localify.app.domain.playback.VisualizerSettings.parseDelay(a[2]),
                thump = com.localify.app.domain.playback.VisualizerIntensity.fromStored(a[3]),
                variant = com.localify.app.domain.playback.BarsVariant.fromStored(a[4]),
                position = com.localify.app.domain.playback.VisualizerPosition.resolve(player, style, com.localify.app.domain.playback.VisualizerPosition.fromStoredOrNull(a[5])),
                size = com.localify.app.domain.playback.VisualizerSize.fromStored(a[6]),
                background = com.localify.app.domain.playback.VisualizerBackground.fromStored(a[7]),
                opacityPct = com.localify.app.domain.playback.VisualizerSettings.parseOpacity(a[8]),
                bassRes = com.localify.app.domain.playback.BassResolution.fromStored(a[9]),
                design = com.localify.app.domain.playback.BarsDesign.fromStored(a[10]),
                colorMode = com.localify.app.domain.playback.ColorMode.resolve(player, a[11]),
                palette = com.localify.app.domain.playback.VisualizerPalette.fromStored(a[12]),
                manualHue = com.localify.app.domain.playback.VisualizerSettings.parseHue(a[13]),
                // Pantulan hanya Musik; bawaan aktif ("0" = dimatikan pengguna).
                reflection = player == com.localify.app.domain.playback.VisualizerPlayer.MUSIC && a[14] != "0",
                powerSource = com.localify.app.domain.playback.PowerSource.fromStored(a[15]),
                powerManualOn = a[16] == "1",
                // Gabungan gaya hanya di Video; Musik selalu satu gaya.
                ambientAlso = player == com.localify.app.domain.playback.VisualizerPlayer.VIDEO && a[17] == "1"
            )
        }
    }

    override suspend fun setVisualizer(player: com.localify.app.domain.playback.VisualizerPlayer, settings: com.localify.app.domain.playback.VisualizerSettings) {
        val k = visKeys(player)
        dao.put(AppSetting(k.style, settings.style.stored))
        dao.put(AppSetting(k.intensity, settings.intensity.stored))
        dao.put(AppSetting(k.variant, settings.variant.stored))
        dao.put(AppSetting(k.pos, settings.position.stored))
        dao.put(AppSetting(k.size, settings.size.stored))
        dao.put(AppSetting(k.bg, settings.background.stored))
        dao.put(AppSetting(k.opacity, settings.opacityPct.toString()))
        dao.put(AppSetting(SettingKeys.VISUALIZER_DELAY_MS, settings.delayMs.toString()))
        dao.put(AppSetting(SettingKeys.VISUALIZER_THUMP, settings.thump.stored))
        dao.put(AppSetting(SettingKeys.VISUALIZER_BASS_RES, settings.bassRes.stored))
        dao.put(AppSetting(k.design, settings.design.stored))
        dao.put(AppSetting(k.colorMode, settings.colorMode.stored))
        dao.put(AppSetting(k.palette, settings.palette.stored))
        dao.put(AppSetting(k.hue, settings.manualHue.toString()))
        // Pantulan dan mode hemat hanya diubah dari pemutar yang memilikinya / sekali global; Video tidak boleh menimpa pantulan Musik.
        if (player == com.localify.app.domain.playback.VisualizerPlayer.MUSIC) dao.put(AppSetting(SettingKeys.VIS_REFLECTION, if (settings.reflection) "1" else "0"))
        if (player == com.localify.app.domain.playback.VisualizerPlayer.VIDEO) dao.put(AppSetting(SettingKeys.VIS_VIDEO_AMBIENT_ALSO, if (settings.ambientAlso) "1" else "0"))
        dao.put(AppSetting(SettingKeys.VIS_POWER_SOURCE, settings.powerSource.stored))
        dao.put(AppSetting(SettingKeys.VIS_POWER_MANUAL, if (settings.powerManualOn) "1" else "0"))
    }

    private fun visLastKey(p: com.localify.app.domain.playback.VisualizerPlayer) =
        if (p == com.localify.app.domain.playback.VisualizerPlayer.MUSIC) SettingKeys.VIS_MUSIC_LAST_STYLE else SettingKeys.VIS_VIDEO_LAST_STYLE

    override fun observeVisualizerLastStyle(player: com.localify.app.domain.playback.VisualizerPlayer): Flow<com.localify.app.domain.playback.VisualizerStyle?> =
        dao.observe(visLastKey(player)).map { v -> v?.let { com.localify.app.domain.playback.VisualizerStyle.fromStored(it) }?.takeIf { it != com.localify.app.domain.playback.VisualizerStyle.OFF } }

    override suspend fun setVisualizerLastStyle(player: com.localify.app.domain.playback.VisualizerPlayer, style: com.localify.app.domain.playback.VisualizerStyle) {
        if (style != com.localify.app.domain.playback.VisualizerStyle.OFF) dao.put(AppSetting(visLastKey(player), style.stored))
    }

    override suspend fun setVisualizerStyle(player: com.localify.app.domain.playback.VisualizerPlayer, style: com.localify.app.domain.playback.VisualizerStyle) {
        dao.put(AppSetting(visKeys(player).style, style.stored))
    }

    override fun observeSurroundLevel(): Flow<com.localify.app.domain.playback.SurroundLevel> =
        dao.observe(SettingKeys.FX_SURROUND_LEVEL).map { com.localify.app.domain.playback.SurroundLevel.fromStored(it) }

    override suspend fun setSurroundLevel(level: com.localify.app.domain.playback.SurroundLevel) {
        dao.put(AppSetting(SettingKeys.FX_SURROUND_LEVEL, level.stored))
    }

    override fun observeReplayGain(): Flow<com.localify.app.domain.audio.ReplayGainSettings> = combine(
        dao.observe(SettingKeys.REPLAYGAIN_MODE), dao.observe(SettingKeys.REPLAYGAIN_HEADROOM)
    ) { m, h -> com.localify.app.domain.audio.ReplayGainSettings.fromStored(m, h) }

    override suspend fun setReplayGain(settings: com.localify.app.domain.audio.ReplayGainSettings) {
        dao.put(AppSetting(SettingKeys.REPLAYGAIN_MODE, settings.mode.stored))
        dao.put(AppSetting(SettingKeys.REPLAYGAIN_HEADROOM, settings.headroomDb.toString()))
    }

    override fun observeVideoSeek(): Flow<com.localify.app.domain.video.VideoSeekSettings> = combine(
        dao.observe(SettingKeys.VIDEO_SEEK_EXACT), dao.observe(SettingKeys.VIDEO_SKIP_SECONDS)
    ) { e, s -> com.localify.app.domain.video.VideoSeekSettings.fromStored(e, s) }

    override suspend fun setVideoSeek(settings: com.localify.app.domain.video.VideoSeekSettings) {
        dao.put(AppSetting(SettingKeys.VIDEO_SEEK_EXACT, if (settings.exact) "1" else "0"))
        dao.put(AppSetting(SettingKeys.VIDEO_SKIP_SECONDS, settings.skipSeconds.toString()))
    }

    override fun observeSubtitleStyle(): Flow<com.localify.app.domain.video.SubtitleStyle> = combine(
        dao.observe(SettingKeys.SUBTITLE_SIZE), dao.observe(SettingKeys.SUBTITLE_COLOR),
        dao.observe(SettingKeys.SUBTITLE_BG), dao.observe(SettingKeys.SUBTITLE_BOTTOM), dao.observe(SettingKeys.SUBTITLE_FONT)
    ) { s, c, b, m, f -> com.localify.app.domain.video.SubtitleStyle.fromStored(s, c, b, m, f) }

    override suspend fun setSubtitleStyle(style: com.localify.app.domain.video.SubtitleStyle) {
        dao.put(AppSetting(SettingKeys.SUBTITLE_SIZE, style.sizeSp.toString()))
        dao.put(AppSetting(SettingKeys.SUBTITLE_COLOR, style.color.stored))
        dao.put(AppSetting(SettingKeys.SUBTITLE_BG, style.background.stored))
        dao.put(AppSetting(SettingKeys.SUBTITLE_BOTTOM, style.bottomPercent.toString()))
        dao.put(AppSetting(SettingKeys.SUBTITLE_FONT, style.font.stored))
    }

    override fun observeFeaturedBlockedFolders(): Flow<Set<String>> =
        dao.observe(SettingKeys.FEATURED_BLOCKED_FOLDERS).map { com.localify.app.domain.home.FeaturedFolderRules.decode(it) }

    override suspend fun setFeaturedFolderAllowed(key: String, allowed: Boolean) {
        val current = com.localify.app.domain.home.FeaturedFolderRules.decode(dao.get(SettingKeys.FEATURED_BLOCKED_FOLDERS))
        val next = com.localify.app.domain.home.FeaturedFolderRules.with(current, key, allowed)
        dao.put(AppSetting(SettingKeys.FEATURED_BLOCKED_FOLDERS, com.localify.app.domain.home.FeaturedFolderRules.encode(next)))
    }

    override suspend fun setHomeHeader(settings: com.localify.app.domain.home.HomeHeaderSettings) {
        dao.put(AppSetting(SettingKeys.HOME_HEADER_ENABLED, if (settings.enabled) "1" else "0"))
        dao.put(AppSetting(SettingKeys.HOME_HEADER_AUTOSLIDE, if (settings.autoSlide) "1" else "0"))
        dao.put(AppSetting(SettingKeys.HOME_HEADER_INTERVAL, settings.intervalSec.toString()))
        dao.put(AppSetting(SettingKeys.HOME_HEADER_MOTION, settings.motion.stored))
        dao.put(AppSetting(SettingKeys.HOME_HEADER_SHOW_MIN, settings.showMin.toString()))
        dao.put(AppSetting(SettingKeys.HOME_HEADER_SHOW_MAX, settings.showMax.toString()))
        dao.put(AppSetting(SettingKeys.HOME_HEADER_REST_DAYS, settings.restDays.toString()))
        dao.put(AppSetting(SettingKeys.HOME_HEADER_SLOTS, settings.slotCount.toString()))
        dao.put(AppSetting(SettingKeys.HOME_HEADER_MIN_VIDEOS, settings.minVideos.toString()))
        dao.put(AppSetting(SettingKeys.HOME_HEADER_MIN_SONGS, settings.minSongs.toString()))
        dao.put(AppSetting(SettingKeys.HOME_HEADER_REFRESH_MIN, settings.refreshAfterMin.toString()))
    }

    override fun observeVideoSortKey(): Flow<String?> = dao.observe(SettingKeys.VIDEO_SORT_KEY)

    override fun observeVideoSortDescending(): Flow<Boolean> = dao.observe(SettingKeys.VIDEO_SORT_DESC).map { it == "1" }

    override suspend fun setVideoSort(stored: String, descending: Boolean) {
        dao.put(AppSetting(SettingKeys.VIDEO_SORT_KEY, stored))
        dao.put(AppSetting(SettingKeys.VIDEO_SORT_DESC, if (descending) "1" else "0"))
    }

    override fun observePlayPauseFadeMs(): Flow<Int> =
        dao.observe(SettingKeys.PLAY_PAUSE_FADE_MS).map { PlayPauseFade.clampMs(it?.toIntOrNull() ?: 0) }

    override suspend fun setPlayPauseFadeMs(ms: Int) {
        dao.put(AppSetting(SettingKeys.PLAY_PAUSE_FADE_MS, PlayPauseFade.clampMs(ms).toString()))
    }

    override suspend fun setCrossfadeSeconds(seconds: Int) {
        dao.put(AppSetting(SettingKeys.CROSSFADE_SECONDS, seconds.coerceAtLeast(0).toString()))
    }
}
