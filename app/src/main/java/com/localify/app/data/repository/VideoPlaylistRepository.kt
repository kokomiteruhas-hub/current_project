package com.localify.app.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.localify.app.data.local.SettingKeys
import com.localify.app.data.local.dao.SettingsDao
import com.localify.app.data.local.dao.VideoPlaylistDao
import com.localify.app.data.local.entity.AppSetting
import com.localify.app.data.local.entity.VideoFavoriteEntity
import com.localify.app.data.local.entity.VideoPlaylistEntity
import com.localify.app.domain.playlist.CoverStyle
import com.localify.app.domain.playlist.PlaylistEntry
import com.localify.app.domain.playlist.PlaylistInfo
import com.localify.app.domain.playlist.PlaylistKind
import com.localify.app.domain.playlist.PlaylistRepeat
import com.localify.app.domain.playlist.PlaylistRules
import com.localify.app.domain.playlist.PlaylistSession
import com.localify.app.domain.playlist.PlaylistSettings
import com.localify.app.domain.playlist.PlaylistSort
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton


/**
 * Satu-satunya pintu data Playlist Video: playlist/anggota (Room), favorit video, pengaturan (app_settings), cover khusus (berkas kecil di
 * filesDir), dan sesi playlist aktif (disimpan di app_settings supaya melanjutkan sesi setelah aplikasi ditutup tidak membuat sesi baru).
 * Statistik putar per video TIDAK ada di sini: tetap satu penghitung global di videos.playCount ([com.localify.app.playback.VideoProgressTracker]).
 */
@Singleton
class VideoPlaylistRepository @Inject constructor(
    private val dao: VideoPlaylistDao,
    private val settingsDao: SettingsDao,
    @ApplicationContext private val context: Context
) {
    private val sessionMutex = Mutex()
    private val _session = MutableStateFlow<PlaylistSession?>(null)
    private var sessionLoaded = false

    /** Sesi aktif (null = tidak ada). Hanya valid setelah [loadSession]. */
    val session: StateFlow<PlaylistSession?> = _session

    // --- Pengaturan ---
    fun observeSettings(): Flow<PlaylistSettings> = combine(
        settingsDao.observe(SettingKeys.VPL_COVER_STYLE), settingsDao.observe(SettingKeys.VPL_AUTOPLAY_NEXT), settingsDao.observe(SettingKeys.VPL_REPEAT)
    ) { cover, auto, rep ->
        PlaylistSettings(
            coverStyle = CoverStyle.fromStored(cover)?.takeIf { it != CoverStyle.CUSTOM } ?: CoverStyle.FIRST_THUMBNAIL,
            autoplayNext = auto != "0",
            repeat = PlaylistRepeat.fromStored(rep)
        )
    }.distinctUntilChanged()

    suspend fun getSettings(): PlaylistSettings = PlaylistSettings(
        CoverStyle.fromStored(settingsDao.get(SettingKeys.VPL_COVER_STYLE))?.takeIf { it != CoverStyle.CUSTOM } ?: CoverStyle.FIRST_THUMBNAIL,
        settingsDao.get(SettingKeys.VPL_AUTOPLAY_NEXT) != "0", PlaylistRepeat.fromStored(settingsDao.get(SettingKeys.VPL_REPEAT))
    )

    fun observeCardOrder(): Flow<List<Long>> = settingsDao.observe(SettingKeys.VPL_CARD_ORDER).map { com.localify.app.domain.playlist.CardOrder.decode(it) }.distinctUntilChanged()
    suspend fun setCardOrder(ids: List<Long>) = settingsDao.put(AppSetting(SettingKeys.VPL_CARD_ORDER, com.localify.app.domain.playlist.CardOrder.encode(ids)))

    suspend fun setCoverStyle(style: CoverStyle) = settingsDao.put(AppSetting(SettingKeys.VPL_COVER_STYLE, style.stored))
    suspend fun setAutoplayNext(on: Boolean) = settingsDao.put(AppSetting(SettingKeys.VPL_AUTOPLAY_NEXT, if (on) "1" else "0"))
    suspend fun setRepeat(r: PlaylistRepeat) = settingsDao.put(AppSetting(SettingKeys.VPL_REPEAT, r.stored))

    // --- Playlist ---
    /** Menjamin lima playlist bawaan ada (migrasi sudah menyemai; ini pengaman untuk instalasi baru). */
    suspend fun ensureSystem() {
        val now = System.currentTimeMillis()
        PlaylistKind.entries.filter { it.isSystem }.forEach { k ->
            if (dao.getBySystemKey(k.key!!) == null) dao.insertPlaylist(VideoPlaylistEntity(name = k.title, systemKey = k.key, createdAt = now))
        }
    }

    private fun VideoPlaylistEntity.toInfo(): PlaylistInfo {
        val kind = PlaylistKind.fromKey(systemKey)
        return PlaylistInfo(
            id, kind, if (kind.isSystem) kind.title else name, CoverStyle.fromStored(coverMode), coverPath,
            sortMode?.let { PlaylistSort.fromStored(it) } ?: PlaylistSort.defaultFor(kind), sessionsStarted, sessionsCompleted
        )
    }

    fun observePlaylists(): Flow<List<PlaylistInfo>> = dao.observePlaylists().map { l -> l.map { it.toInfo() }.sortedWith(compareBy({ !it.kind.isSystem }, { it.kind.ordinal }, { it.id })) }.distinctUntilChanged()
    fun observePlaylist(id: Long): Flow<PlaylistInfo?> = dao.observePlaylist(id).map { it?.toInfo() }.distinctUntilChanged()

    /** Anggota manual semua playlist dalam satu aliran (Home). */
    fun observeAllItems(): Flow<Map<Long, List<PlaylistEntry>>> = dao.observeAllItems().map { l ->
        l.groupBy({ it.playlistId }, { PlaylistEntry(it.videoId, it.position, it.addedAt) })
    }

    fun observeItems(id: Long): Flow<List<PlaylistEntry>> = dao.observeItems(id).map { l -> l.map { PlaylistEntry(it.videoId, it.position, it.addedAt) } }.distinctUntilChanged()

    suspend fun create(name: String): Long = dao.insertPlaylist(VideoPlaylistEntity(name = name.trim().ifEmpty { "Playlist baru" }.take(MAX_NAME)))

    suspend fun rename(id: Long, name: String) { val n = name.trim().take(MAX_NAME); if (n.isNotEmpty()) dao.rename(id, n) }

    suspend fun delete(id: Long) {
        val old = dao.getPlaylist(id) ?: return
        if (old.systemKey != null) return
        dao.deletePlaylist(id) // hanya baris playlist + anggota (CASCADE); berkas video tidak disentuh
        old.coverPath?.let { runCatching { File(it).delete() } }
        if (_session.value?.playlistId == id) clearSession()
    }

    suspend fun setSort(id: Long, sort: PlaylistSort) = dao.setSort(id, sort.stored)

    suspend fun addVideos(id: Long, videoIds: List<String>): Int = dao.addVideos(id, videoIds, System.currentTimeMillis())
    suspend fun removeVideos(id: Long, videoIds: List<String>) = dao.removeVideos(id, videoIds)

    /** Menyimpan urutan manual: hanya baris yang berubah ditulis, dalam satu transaksi. */
    suspend fun applyOrder(id: Long, oldOrder: List<String>, newOrder: List<String>) {
        val changes = PlaylistRules.positionChanges(oldOrder, newOrder)
        if (changes.isNotEmpty()) dao.applyPositions(id, changes)
    }

    // --- Cover ---
    suspend fun setCoverMode(id: Long, mode: CoverStyle?) = dao.setCoverMode(id, mode?.stored)

    /** Menyalin gambar pilihan pengguna (diperkecil, maks. [COVER_MAX_PX] px) ke penyimpanan aplikasi; berkas lama diganti. False bila gagal dibaca. */
    suspend fun importCover(id: Long, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            val longest = maxOf(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
            var sample = 1
            while (longest / (sample * 2) >= COVER_MAX_PX) sample *= 2
            val bmp = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) } ?: return@runCatching false
            val dir = File(context.filesDir, "playlist_covers").apply { mkdirs() }
            val file = File(dir, "p${id}_${System.currentTimeMillis()}.jpg")
            file.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 88, it) }
            bmp.recycle()
            val old = dao.getPlaylist(id)?.coverPath
            dao.setCover(id, CoverStyle.CUSTOM.stored, file.absolutePath)
            if (old != null && old != file.absolutePath) runCatching { File(old).delete() }
            true
        }.getOrDefault(false)
    }

    // --- Favorit video ---
    fun observeFavorites(): Flow<Map<String, Long>> = dao.observeFavorites().map { l -> l.associate { it.videoId to it.addedAt } }.distinctUntilChanged()
    suspend fun setFavorite(videoId: String, favorite: Boolean) {
        if (favorite) dao.addFavorite(VideoFavoriteEntity(videoId)) else dao.removeFavorite(videoId)
    }

    /** Favorit khusus Shorts: anggota disimpan di playlist bawaan SHORTS_FAVORITES (dibuat bila belum ada). */
    suspend fun setShortsFavorite(videoId: String, favorite: Boolean) {
        val key = PlaylistKind.SHORTS_FAVORITES.key!!
        val id = (dao.getBySystemKey(key)?.id) ?: run {
            dao.insertPlaylist(VideoPlaylistEntity(name = PlaylistKind.SHORTS_FAVORITES.title, systemKey = key, createdAt = System.currentTimeMillis()))
            dao.getBySystemKey(key)?.id
        } ?: return
        if (favorite) dao.addVideos(id, listOf(videoId), System.currentTimeMillis()) else dao.removeVideos(id, listOf(videoId))
    }

    // --- Sesi ---
    suspend fun loadSession(): PlaylistSession? = sessionMutex.withLock {
        if (!sessionLoaded) {
            _session.value = PlaylistSession.decode(settingsDao.get(SettingKeys.VPL_ACTIVE_SESSION))
            sessionLoaded = true
        }
        _session.value
    }

    /** Pengguna memulai pemutaran lewat playlist: sesi baru (menggantikan sesi aktif yang belum selesai) dan +1 sesi dimulai. */
    suspend fun startSession(playlistId: Long, queue: List<String>, startIndex: Int) = sessionMutex.withLock {
        val s = PlaylistSession.start(playlistId, System.currentTimeMillis(), queue, startIndex) ?: return@withLock
        dao.incrementStarted(playlistId)
        settingsDao.put(AppSetting(SettingKeys.VPL_ACTIVE_SESSION, s.encode()))
        _session.value = s; sessionLoaded = true
    }

    /** Video [id] selesai alami dalam sesi aktif; bila semua wajib selesai, sesi selesai (+1) dan ditutup. Mengembalikan true bila sesi selesai. */
    suspend fun markVideoCompleted(id: String): Boolean = update { it.withCompleted(id) }

    /** Video [id] dilewati karena tidak bisa diputar (tidak menghalangi sesi selesai). */
    suspend fun markVideoSkipped(id: String): Boolean = update { it.withSkipped(id) }

    private suspend fun update(f: (PlaylistSession) -> PlaylistSession): Boolean = sessionMutex.withLock {
        val cur = _session.value ?: return@withLock false
        val next = f(cur)
        if (next == cur) return@withLock false
        if (next.isComplete) {
            dao.incrementCompleted(next.playlistId)
            settingsDao.delete(SettingKeys.VPL_ACTIVE_SESSION)
            _session.value = null
            true
        } else {
            settingsDao.put(AppSetting(SettingKeys.VPL_ACTIVE_SESSION, next.encode()))
            _session.value = next
            false
        }
    }

    private suspend fun clearSession() = sessionMutex.withLock {
        settingsDao.delete(SettingKeys.VPL_ACTIVE_SESSION); _session.value = null
    }

    companion object {
        const val MAX_NAME = 80
        const val COVER_MAX_PX = 800
    }
}
