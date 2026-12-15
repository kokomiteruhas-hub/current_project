package com.localify.app.data.repository

import com.localify.app.data.local.dao.SubtitleDao
import com.localify.app.data.local.dao.VideoDao
import com.localify.app.data.local.entity.SubtitleEntity
import com.localify.app.data.local.entity.VideoSubtitlePref
import com.localify.app.domain.repository.ImportedSubtitle
import com.localify.app.domain.repository.SubtitleRepository
import com.localify.app.domain.repository.SubtitleSelection
import com.localify.app.domain.video.SubtitleCue
import com.localify.app.domain.video.SubtitleParser
import com.localify.app.data.local.entity.VideoSongLink
import com.localify.app.domain.repository.LYRICS_SUBTITLE_KEY
import com.localify.app.domain.repository.LinkedSong
import com.localify.app.domain.repository.SongSuggestion
import com.localify.app.domain.video.LyricsCues
import com.localify.app.domain.video.SongCandidate
import com.localify.app.domain.video.VideoSongMatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class LocalSubtitleRepository @Inject constructor(
    private val dao: SubtitleDao,
    private val videoDao: VideoDao,
    private val linkDao: com.localify.app.data.local.dao.VideoSongLinkDao,
    private val songDao: com.localify.app.data.local.dao.SongDao,
    private val lyrics: com.localify.app.domain.repository.LyricsRepository,
    private val settingsDao: com.localify.app.data.local.dao.SettingsDao
) : SubtitleRepository {
    override suspend fun mediaKeyOf(videoId: String): String = videoDao.getById(videoId)?.canonicalKey ?: videoId

    override fun observeImported(mediaKey: String): Flow<List<ImportedSubtitle>> =
        dao.observeFor(mediaKey).map { rows -> rows.map { ImportedSubtitle(it.id, it.name, it.format) } }

    override fun observeSelection(mediaKey: String): Flow<SubtitleSelection> =
        dao.observePref(mediaKey).map { p -> p?.let { SubtitleSelection(it.subtitleId, it.embeddedKey, it.offsetMs, it.enabled) } ?: SubtitleSelection() }

    override suspend fun import(mediaKey: String, name: String, text: String): Long? {
        val parsed = SubtitleParser.parse(text)
        if (parsed.isEmpty()) return null
        val id = dao.insert(SubtitleEntity(mediaKey = mediaKey, name = name, format = SubtitleParser.detect(text).stored, content = text))
        val old = dao.getPref(mediaKey)
        dao.putPref(VideoSubtitlePref(mediaKey, subtitleId = id, embeddedKey = null, offsetMs = old?.offsetMs ?: 0L, enabled = true))
        return id
    }

    override suspend fun loadCues(subtitleId: Long): List<SubtitleCue> =
        dao.get(subtitleId)?.let { e -> SubtitleParser.parse(e.content) }.orEmpty()

    override suspend fun select(mediaKey: String, subtitleId: Long?, embeddedKey: String?, enabled: Boolean) {
        val old = dao.getPref(mediaKey)
        dao.putPref(VideoSubtitlePref(mediaKey, subtitleId, embeddedKey, old?.offsetMs ?: 0L, enabled))
    }

    override suspend fun setOffset(mediaKey: String, offsetMs: Long) {
        val old = dao.getPref(mediaKey) ?: VideoSubtitlePref(mediaKey)
        dao.putPref(old.copy(offsetMs = offsetMs.coerceIn(-MAX_OFFSET_MS, MAX_OFFSET_MS)))
    }

    override suspend fun delete(mediaKey: String, subtitleId: Long) {
        dao.delete(subtitleId)
        val pref = dao.getPref(mediaKey)
        if (pref?.subtitleId == subtitleId) dao.putPref(pref.copy(subtitleId = null))
        if (settingsDao.get(com.localify.app.domain.video.SecondarySubtitle.settingKey(mediaKey)) == com.localify.app.domain.video.SecondarySubtitle.encodeImported(subtitleId)) setSecondary(mediaKey, null)
    }

    private suspend fun songByKey(key: String): com.localify.app.data.local.entity.Song? =
        songDao.findByCanonicalKey(key) ?: songDao.getById(key)

    override fun observeLinkedSong(mediaKey: String): Flow<LinkedSong?> =
        linkDao.observeFor(mediaKey).map { links ->
            val key = links.firstOrNull { it.status == STATUS_LINKED }?.songKey ?: return@map null
            val song = songByKey(key)?.takeIf { !it.isMissing } ?: return@map null
            val doc = lyrics.observe(song.id).first()
            LinkedSong(key, song.title, null, doc?.isSynced == true)
        }

    override suspend fun suggestSong(videoId: String, mediaKey: String): SongSuggestion? {
        val existing = linkDao.getFor(mediaKey)
        if (existing.any { it.status == STATUS_LINKED }) return null
        val video = videoDao.getById(videoId) ?: return null
        val rejected = existing.filter { it.status == STATUS_REJECTED }.map { it.songKey }.toSet()
        val songs = songDao.getCandidates().map { SongCandidate(it.key, it.title, it.artistName, it.durationMs) }
        return VideoSongMatcher.suggest(video.title, video.durationMs, songs, rejected)?.let { SongSuggestion(it.key, it.title, it.artist) }
    }

    override suspend fun linkSong(mediaKey: String, songKey: String) {
        linkDao.deleteLinked(mediaKey)
        linkDao.put(VideoSongLink(mediaKey, songKey, STATUS_LINKED))
        val old = dao.getPref(mediaKey)
        dao.putPref(VideoSubtitlePref(mediaKey, null, LYRICS_SUBTITLE_KEY, old?.offsetMs ?: 0L, true))
    }

    override suspend fun rejectSong(mediaKey: String, songKey: String) {
        linkDao.put(VideoSongLink(mediaKey, songKey, STATUS_REJECTED))
    }

    override suspend fun unlinkSong(mediaKey: String) {
        linkDao.deleteLinked(mediaKey)
        val pref = dao.getPref(mediaKey)
        if (pref?.embeddedKey == LYRICS_SUBTITLE_KEY) dao.putPref(pref.copy(embeddedKey = null))
    }

    override suspend fun searchSongs(query: String): List<SongSuggestion> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return emptyList()
        return songDao.getCandidates().asSequence()
            .filter { it.title.lowercase().contains(q) || it.artistName?.lowercase()?.contains(q) == true }
            .sortedBy { it.title.lowercase() }.take(30)
            .map { SongSuggestion(it.key, it.title, it.artistName) }.toList()
    }

    override suspend fun lyricsCues(songKey: String): List<SubtitleCue> {
        val song = songByKey(songKey) ?: return emptyList()
        return LyricsCues.fromDocument(lyrics.observe(song.id).first())
    }

    override fun observeSecondary(mediaKey: String): Flow<String?> = settingsDao.observe(com.localify.app.domain.video.SecondarySubtitle.settingKey(mediaKey))

    override suspend fun setSecondary(mediaKey: String, value: String?) {
        val key = com.localify.app.domain.video.SecondarySubtitle.settingKey(mediaKey)
        if (value == null) settingsDao.delete(key) else settingsDao.put(com.localify.app.data.local.entity.AppSetting(key, value))
    }

    private companion object {
        const val STATUS_LINKED = "linked"
        const val STATUS_REJECTED = "rejected"
        const val MAX_OFFSET_MS = 60_000L }
}
