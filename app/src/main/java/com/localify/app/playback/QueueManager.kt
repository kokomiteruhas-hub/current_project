package com.localify.app.playback

import androidx.room.withTransaction
import com.localify.app.data.local.LocalifyDatabase
import com.localify.app.data.local.dao.QueueDao
import com.localify.app.data.local.dao.SettingsDao
import com.localify.app.data.local.dao.SongDao
import com.localify.app.data.local.entity.AppSetting
import com.localify.app.data.local.entity.QueueItem
import com.localify.app.data.repository.toDomain
import com.localify.app.domain.model.Track
import javax.inject.Inject
import javax.inject.Singleton

class SavedQueue(
    val tracks: List<Track>,
    val index: Int,
    val positionMs: Long,
    val shuffle: Boolean = false,
    /** Nilai Player.REPEAT_MODE_*. */
    val repeatMode: Int = 0
)

/** Menyimpan/memulihkan antrean pemutaran di Room (tabel queue_items + app_settings). */
@Singleton
class QueueManager @Inject constructor(
    private val db: LocalifyDatabase,
    private val queueDao: QueueDao,
    private val songDao: SongDao,
    private val settingsDao: SettingsDao
) {
    suspend fun save(songIds: List<String>, index: Int, positionMs: Long, shuffle: Boolean, repeatMode: Int) {
        db.withTransaction {
            queueDao.clear()
            if (songIds.isNotEmpty()) {
                queueDao.insertAll(songIds.mapIndexed { i, id -> QueueItem(songId = id, position = i) })
            }
            settingsDao.put(AppSetting(KEY_INDEX, index.toString()))
            settingsDao.put(AppSetting(KEY_POSITION, positionMs.toString()))
            settingsDao.put(AppSetting(KEY_SHUFFLE, if (shuffle) "1" else "0"))
            settingsDao.put(AppSetting(KEY_REPEAT, repeatMode.toString()))
        }
    }

    /** Mode ulang disimpan terpisah dari antrean: berlaku global, juga saat yang diputar hanya video (antrean musik tidak ditimpa). */
    suspend fun saveRepeat(repeatMode: Int) { settingsDao.put(AppSetting(KEY_REPEAT, repeatMode.toString())) }

    /** Media terakhir yang dibuka (jenis + antrean video). Terpisah dari antrean musik: antrean musik di database tidak ditimpa video. */
    suspend fun saveLastMedia(s: com.localify.app.domain.video.LastMedia.Snapshot) {
        db.withTransaction {
            settingsDao.put(AppSetting(KEY_LAST_KIND, s.kind))
            if (s.kind == com.localify.app.domain.video.LastMedia.KIND_VIDEO) {
                settingsDao.put(AppSetting(KEY_LAST_VIDEO_IDS, s.videoIds.joinToString("\n")))
                settingsDao.put(AppSetting(KEY_LAST_VIDEO_INDEX, s.videoIndex.toString()))
            }
        }
    }

    suspend fun loadLastMedia(): com.localify.app.domain.video.LastMedia.Snapshot? {
        val kind = settingsDao.get(KEY_LAST_KIND) ?: return null
        if (kind != com.localify.app.domain.video.LastMedia.KIND_VIDEO) return com.localify.app.domain.video.LastMedia.Snapshot(kind, emptyList(), 0)
        val ids = settingsDao.get(KEY_LAST_VIDEO_IDS).orEmpty().split('\n').filter { it.isNotBlank() }
        if (ids.isEmpty()) return null
        return com.localify.app.domain.video.LastMedia.Snapshot(kind, ids, settingsDao.get(KEY_LAST_VIDEO_INDEX)?.toIntOrNull() ?: 0)
    }

    suspend fun loadRepeat(): Int = settingsDao.get(KEY_REPEAT)?.toIntOrNull() ?: 0

    suspend fun load(): SavedQueue? {
        val items = queueDao.getAll()
        if (items.isEmpty()) return null
        val rows = items.map { it.songId }.distinct().chunked(500)
            .flatMap { songDao.getRowsByIds(it) }.associateBy { it.id }
        val savedIndex = settingsDao.get(KEY_INDEX)?.toIntOrNull() ?: 0
        val currentId = items.getOrNull(savedIndex)?.songId
        val tracks = items.mapNotNull { rows[it.songId]?.toDomain() }.filterNot { it.isMissing }
        if (tracks.isEmpty()) return null
        val index = tracks.indexOfFirst { it.id == currentId }.coerceAtLeast(0)
        val position = settingsDao.get(KEY_POSITION)?.toLongOrNull() ?: 0L
        val shuffle = settingsDao.get(KEY_SHUFFLE) == "1"
        val repeat = settingsDao.get(KEY_REPEAT)?.toIntOrNull() ?: 0
        return SavedQueue(tracks, index, position, shuffle, repeat)
    }

    private companion object {
        const val KEY_INDEX = "queue_index"
        const val KEY_POSITION = "queue_position_ms"
        const val KEY_SHUFFLE = "queue_shuffle"
        const val KEY_REPEAT = "queue_repeat"
        const val KEY_LAST_KIND = "last_media_kind"
        const val KEY_LAST_VIDEO_IDS = "last_video_queue"
        const val KEY_LAST_VIDEO_INDEX = "last_video_index"
    }
}
