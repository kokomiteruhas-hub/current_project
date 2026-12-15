package com.localify.app.data.repository

import com.localify.app.data.local.dao.FolderDao
import com.localify.app.data.local.dao.VideoDao
import com.localify.app.data.scanner.VideoFormatChecker
import com.localify.app.data.scanner.VideoThumbnailStore
import com.localify.app.domain.repository.VideoItem
import com.localify.app.domain.repository.VideoRepository
import com.localify.app.domain.model.VideoPlayItem
import com.localify.app.domain.video.FolderMembership
import com.localify.app.domain.video.VideoResume
import com.localify.app.domain.video.PlayabilityResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import javax.inject.Inject

class LocalVideoRepository @Inject constructor(
    private val videoDao: VideoDao,
    private val folderDao: FolderDao,
    private val thumbnails: VideoThumbnailStore,
    private val checker: VideoFormatChecker,
    private val infoReader: com.localify.app.data.scanner.VideoInfoReader,
    private val heatStore: VideoHeatStore,
    private val chapterReader: com.localify.app.data.scanner.VideoChapterReader,
    private val settingsDao: com.localify.app.data.local.dao.SettingsDao
) : VideoRepository {

    /** Audio eksternal untuk banyak video sekaligus (satu query per 500 id, bukan satu per video); hanya id yang punya pengaturan ada di peta. */
    private suspend fun externalAudioMap(ids: Collection<String>): Map<String, com.localify.app.domain.video.ExternalAudio> {
        if (ids.isEmpty()) return emptyMap()
        val keyToId = ids.associateBy { com.localify.app.data.local.SettingKeys.videoExtAudio(it) }
        val out = HashMap<String, com.localify.app.domain.video.ExternalAudio>()
        for (chunk in keyToId.keys.chunked(500)) {
            runCatching { videoDao.getSettingsByKeys(chunk) }.getOrNull().orEmpty().forEach { row ->
                val id = keyToId[row.key] ?: return@forEach
                com.localify.app.domain.video.ExternalAudio.decode(row.value)?.let { out[id] = it }
            }
        }
        return out
    }

    /** Audio eksternal pilihan pengguna untuk video [id] (null = tidak ada). */
    private suspend fun externalAudioOf(id: String): com.localify.app.domain.video.ExternalAudio? =
        com.localify.app.domain.video.ExternalAudio.decode(runCatching { settingsDao.get(com.localify.app.data.local.SettingKeys.videoExtAudio(id)) }.getOrNull())

    /**
     * [VideoItem.folderId] = folder SAF yang ditambahkan pengguna dan melingkupi lokasi video (akar terdalam).
     * Dihitung dari lokasi, bukan dari penanda di baris: video hasil MediaStore tidak punya penanda folder.
     */
    override fun observeVideos(): Flow<List<VideoItem>> = combine(videoDao.observeAll(), folderDao.observeAll()) { videos, folders ->
        val roots = folders.mapNotNull { FolderMembership.rootOf(it.id, it.treeUri) }
        videos.map {
            VideoItem(
                it.id, it.title, it.durationMs, it.width, it.height, it.sizeBytes, it.dateAdded,
                it.folderId ?: FolderMembership.resolve(it.volumeName, it.relativePath, roots),
                it.volumeName, it.relativePath, it.isMissing, it.playable, it.unsupportedReason, it.lastModified, it.mimeType, it.playCount, it.lastPlayedAt, it.lastPositionMs
            )
        }
    }

    // String lokasi di-intern: ratusan ribu baris berbagi segelintir folder, jadi tidak ada salinan string per baris di memori.
    private fun List<com.localify.app.data.local.dao.FeedVideoRow>.toCandidates(): List<com.localify.app.domain.feed.FeedVideoCandidate> {
        val interned = HashMap<String, String>()
        fun s(v: String?) = v?.let { interned.getOrPut(it) { it } }
        return map { com.localify.app.domain.feed.FeedVideoCandidate(it.id, it.width, it.height, it.durationMs, it.dateAdded, s(it.volumeName), s(it.relativePath)) }
    }

    override suspend fun feedIndex() = videoDao.getFeedIndex().toCandidates()
    override suspend fun feedIndexLite() = videoDao.getFeedIndexLite().map { com.localify.app.domain.feed.FeedVideoCandidate(it.id, it.width, it.height, it.durationMs, it.dateAdded, null, null) }
    override suspend fun feedStamp(): Pair<Int, Long> = videoDao.feedStamp().let { it.count to it.maxAdded }
    override suspend fun feedIndexSince(since: Long) = videoDao.getFeedIndexSince(since).toCandidates()

    override suspend fun videoItems(ids: List<String>): List<VideoItem> {
        if (ids.isEmpty()) return emptyList()
        val roots = folderDao.observeAll().first().mapNotNull { FolderMembership.rootOf(it.id, it.treeUri) }
        val byId = ids.distinct().chunked(500).flatMap { videoDao.getByIds(it) }.associateBy { it.id }
        return ids.mapNotNull { byId[it] }.map {
            VideoItem(
                it.id, it.title, it.durationMs, it.width, it.height, it.sizeBytes, it.dateAdded,
                it.folderId ?: FolderMembership.resolve(it.volumeName, it.relativePath, roots),
                it.volumeName, it.relativePath, it.isMissing, it.playable, it.unsupportedReason, it.lastModified, it.mimeType, it.playCount, it.lastPlayedAt, it.lastPositionMs
            )
        }
    }

    override suspend fun thumbnailPath(id: String): String? =
        videoDao.getById(id)?.let { thumbnails.get(it)?.absolutePath }

    override suspend fun checkPlayability(id: String): PlayabilityResult {
        val video = videoDao.getById(id) ?: return PlayabilityResult(false, "Video tidak ditemukan.")
        val result = checker.check(video.uri)
        videoDao.updatePlayability(id, result.playable, result.reason)
        return result
    }

    override suspend fun videoInfo(id: String): List<com.localify.app.domain.video.InfoSection> {
        val video = videoDao.getById(id)
            ?: return listOf(com.localify.app.domain.video.InfoSection("Berkas", listOf(com.localify.app.domain.video.InfoRow("Status", "Video tidak ditemukan."))))
        val result = infoReader.read(video)
        result.playability?.let { videoDao.updatePlayability(id, it.playable, it.reason) }
        return result.sections
    }

    override suspend fun playItems(ids: List<String>, startId: String): Pair<List<VideoPlayItem>, Int>? {
        val byId = ids.distinct().chunked(500).flatMap { videoDao.getByIds(it) }.associateBy { it.id }
        val ext = externalAudioMap(ids.distinct())
        val items = ids.mapNotNull { id ->
            val v = byId[id]?.takeIf { !it.isMissing } ?: return@mapNotNull null
            VideoPlayItem(
                id = v.id, title = v.title, uri = v.uri,
                startPositionMs = if (id == startId) VideoResume.startPosition(v.lastPositionMs, v.durationMs) else 0L,
                externalAudio = ext[v.id]
            )
        }
        val index = items.indexOfFirst { it.id == startId }
        return if (index < 0) null else items to index
    }

    override suspend fun videoPlayItems(ids: List<String>): Map<String, VideoPlayItem> {
        val ext = externalAudioMap(ids.distinct())
        return ids.distinct().chunked(500).flatMap { videoDao.getByIds(it) }.filter { !it.isMissing }.associate { v ->
            v.id to VideoPlayItem(v.id, v.title, v.uri, VideoResume.startPosition(v.lastPositionMs, v.durationMs), ext[v.id])
        }
    }

    override suspend fun replayHeat(id: String): IntArray = runCatching { heatStore.load(id) }.getOrDefault(IntArray(com.localify.app.domain.video.ReplayHeat.BUCKETS))

    override suspend fun chapters(id: String): List<com.localify.app.domain.video.Chapter> =
        videoDao.getById(id)?.let { v -> kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { chapterReader.read(v.uri) } }.orEmpty()

    override fun thumbnailCacheBytes(): Long = thumbnails.sizeBytes()
    override fun clearThumbnails(): Int = thumbnails.clear()
}
