package com.localify.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.localify.app.data.local.entity.Video
import kotlinx.coroutines.flow.Flow

@Dao
interface VideoDao {
    /** Baris app_settings untuk banyak kunci sekaligus (audio eksternal per video saat menyusun antrean); maks. ~500 kunci per panggilan. */
    @Query("SELECT * FROM app_settings WHERE `key` IN (:keys)")
    suspend fun getSettingsByKeys(keys: List<String>): List<com.localify.app.data.local.entity.AppSetting>

    @Query("UPDATE videos SET uri = :uri, canonicalKey = :key, title = :title WHERE id = :id")
    suspend fun applyRename(id: String, uri: String, key: String?, title: String)

    /** Seperti [applyRename] tetapi juga menyimpan lokasi nyata (volume, path) hasil MediaStore setelah rename. */
    @Query("UPDATE videos SET uri = :uri, canonicalKey = :key, title = :title, volumeName = COALESCE(:volume, volumeName), relativePath = COALESCE(:path, relativePath) WHERE id = :id")
    suspend fun applyRenameWithLocation(id: String, uri: String, key: String?, title: String, volume: String?, path: String?)

    @Query("SELECT * FROM videos WHERE isExcluded = 0 ORDER BY title COLLATE NOCASE")
    fun observeAll(): Flow<List<Video>>

    /** Indeks ringan untuk Media Feed: hanya video tersedia, dapat diputar, tidak dikecualikan, dengan ukuran diketahui. */
    @Query(
        "SELECT id, width, height, durationMs, dateAdded, volumeName, relativePath FROM videos " +
            "WHERE isMissing = 0 AND isExcluded = 0 AND playable = 1 AND width > 0 AND height > 0 AND durationMs > 0"
    )
    suspend fun getFeedIndex(): List<FeedVideoRow>

    /** Varian paling ringan (tanpa string lokasi): dipakai bila tidak ada folder yang diblokir, sehingga tidak membaca/menyalin path ratusan ribu baris. */
    @Query(
        "SELECT id, width, height, durationMs, dateAdded FROM videos " +
            "WHERE isMissing = 0 AND isExcluded = 0 AND playable = 1 AND width > 0 AND height > 0 AND durationMs > 0"
    )
    suspend fun getFeedIndexLite(): List<FeedVideoLiteRow>

    /** Penanda perubahan indeks feed: jumlah dan tanggal tambah terbesar (query agregat, tanpa membaca baris). */
    @Query(
        "SELECT COUNT(*) AS count, COALESCE(MAX(dateAdded), 0) AS maxAdded FROM videos " +
            "WHERE isMissing = 0 AND isExcluded = 0 AND playable = 1 AND width > 0 AND height > 0 AND durationMs > 0"
    )
    suspend fun feedStamp(): FeedStampRow

    /** Hanya video yang ditambahkan SESUDAH [since] (sinkronisasi inkremental indeks feed). */
    @Query(
        "SELECT id, width, height, durationMs, dateAdded, volumeName, relativePath FROM videos " +
            "WHERE isMissing = 0 AND isExcluded = 0 AND playable = 1 AND width > 0 AND height > 0 AND durationMs > 0 AND dateAdded > :since"
    )
    suspend fun getFeedIndexSince(since: Long): List<FeedVideoRow>

    @Query("SELECT * FROM videos WHERE id = :id")
    suspend fun getById(id: String): Video?

    @Query("SELECT * FROM videos WHERE id IN (:ids)")
    suspend fun getByIds(ids: List<String>): List<Video>

    @Query("SELECT * FROM videos WHERE folderId = :folderId")
    suspend fun getByFolder(folderId: Long): List<Video>

    @Query("SELECT * FROM videos WHERE canonicalKey = :key ORDER BY isMissing LIMIT 1")
    suspend fun findByCanonicalKey(key: String): Video?

    /** IGNORE (bukan REPLACE): baris yang sudah ada tidak pernah dihapus/ditimpa lewat insert. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(item: Video): Long

    /**
     * Pembaruan hasil pindai. SENGAJA tidak menyentuh lastPositionMs, isExcluded, dan sourceFlags (data pengguna dan
     * aturan): upsert penuh akan menimpanya (risiko R-2).
     */
    @Query(
        "UPDATE videos SET title = :title, mimeType = :mimeType, durationMs = :durationMs, width = :width, height = :height, " +
            "sizeBytes = :sizeBytes, lastModified = :lastModified, isMissing = 0, canonicalKey = :canonicalKey, " +
            "volumeName = :volumeName, relativePath = :relativePath, playable = 1, unsupportedReason = NULL, thumbnailPath = NULL " +
            "WHERE id = :id"
    )
    suspend fun updateScanned(
        id: String, title: String, mimeType: String?, durationMs: Long, width: Int, height: Int,
        sizeBytes: Long, lastModified: Long, canonicalKey: String?, volumeName: String?, relativePath: String?
    )

    @Query("SELECT id, mediaStoreId, title, uri, sizeBytes FROM videos WHERE id IN (:ids)")
    suspend fun storeIdsOf(ids: List<String>): List<StoreIdRow>

    @Query("UPDATE videos SET isMissing = 1 WHERE id IN (:ids)")
    suspend fun markMissing(ids: List<String>)

    @Query("UPDATE videos SET isExcluded = :excluded WHERE id IN (:ids)")
    suspend fun setExcluded(ids: List<String>, excluded: Boolean)

    @Query("SELECT id, uri, canonicalKey, mediaStoreId, sourceFlags, isMissing FROM videos")
    suspend fun getMergeRows(): List<MergeRow>

    @Query("UPDATE videos SET mediaStoreId = :mediaStoreId, sourceFlags = :flags, isMissing = CASE WHEN :restore THEN 0 ELSE isMissing END WHERE id = :id")
    suspend fun linkMediaStore(id: String, mediaStoreId: Long, flags: Int, restore: Boolean)

    @Query("UPDATE videos SET sourceFlags = :flags WHERE id = :id")
    suspend fun setSourceFlags(id: String, flags: Int)

    /** File khusus-MediaStore kini juga terlihat lewat SAF: tambah bit SAF (1) dan pastikan tidak hilang. */
    @Query("UPDATE videos SET sourceFlags = sourceFlags | 1, isMissing = 0 WHERE id = :id")
    suspend fun markSeenBySaf(id: String)

    /** Akar SAF lama sudah hilang: baris yang sama dialihkan ke lokasi SAF baru (id tetap, data pengguna utuh). */
    @Query("UPDATE videos SET uri = :uri, folderId = :folderId, sourceFlags = sourceFlags | 1, isMissing = 0 WHERE id = :id")
    suspend fun relinkToSaf(id: String, uri: String, folderId: Long)

    @Query("SELECT id, volumeName, relativePath, isExcluded FROM videos")
    suspend fun getLocations(): List<LocationRow>
@Query("SELECT volumeName AS volumeName, relativePath AS relativePath, COUNT(*) AS trackCount FROM videos WHERE volumeName IS NOT NULL AND relativePath IS NOT NULL AND relativePath != '' GROUP BY volumeName, relativePath")    suspend fun getKnownDirs(): List<DirRow>

    /** Lokasi/metadata baris tertentu untuk rekonsiliasi dengan hasil MediaStore (satu query per paket id). */
    @Query("SELECT id, volumeName, relativePath, canonicalKey, title, sizeBytes, lastModified FROM videos WHERE id IN (:ids)")
    suspend fun getLocationRows(ids: List<String>): List<VideoLocationRow>

    /** Perbarui lokasi baris yang cocok dengan MediaStore: id, uri, sourceFlags, lastPositionMs, isExcluded, isMissing TIDAK disentuh. */
    @Query(
        "UPDATE videos SET volumeName = :volume, relativePath = :path, canonicalKey = COALESCE(:newKey, canonicalKey), title = COALESCE(:title, title), " +
            "sizeBytes = :size, lastModified = :modified, thumbnailPath = CASE WHEN :contentChanged THEN NULL ELSE thumbnailPath END WHERE id = :id"
    )
    suspend fun refreshFromStore(id: String, volume: String?, path: String?, newKey: String?, title: String?, size: Long, modified: Long, contentChanged: Boolean)

    /** Halaman baris terlihat berikutnya (kursor id) untuk validasi keberadaan fisik. */
    @Query("SELECT id, uri FROM videos WHERE isMissing = 0 AND isExcluded = 0 AND id > :afterId ORDER BY id LIMIT :limit")
    suspend fun getVisibleRefsAfter(afterId: String, limit: Int): List<VideoRef>

    /** Halaman baris yang berkasnya masih ada (termasuk excluded) untuk koreksi ukuran tampil; kursor id. */
    @Query("SELECT id, uri FROM videos WHERE isMissing = 0 AND id > :afterId ORDER BY id LIMIT :limit")
    suspend fun getNonMissingRefsAfter(afterId: String, limit: Int): List<VideoRef>

    @Query("SELECT id, uri FROM videos WHERE id IN (:ids) AND isMissing = 0")
    suspend fun getRefsByIds(ids: List<String>): List<VideoRef>

    /** Pindah di pohon SAF: baris yang sama dialihkan ke uri/lokasi baru (id dan data pengguna tetap). */
    @Query("UPDATE videos SET uri = :uri, folderId = :folderId, isMissing = 0, sourceFlags = sourceFlags | 1 WHERE id = :id")
    suspend fun relinkMoved(id: String, uri: String, folderId: Long)

    @Query("SELECT id, sizeBytes, lastModified, canonicalKey FROM videos WHERE isMissing = 1 AND sizeBytes > 0 AND lastModified > 0 AND (sourceFlags & 1) != 0")
    suspend fun getMissingSafRows(): List<MissingMoveRow>

    @Query("SELECT id FROM videos WHERE isMissing = 0 AND isExcluded = 0")
    suspend fun getVisibleIds(): List<String>

    /** Koreksi ukuran tampil (PAR). Hanya width/height, dan hanya bila nilainya berbeda; kolom lain tidak disentuh. */
    @Query("UPDATE videos SET width = :width, height = :height WHERE id = :id AND (width != :width OR height != :height)")
    suspend fun updateDisplaySize(id: String, width: Int, height: Int): Int

    @Query("UPDATE videos SET playable = :playable, unsupportedReason = :reason WHERE id = :id")
    suspend fun updatePlayability(id: String, playable: Boolean, reason: String?)

    @Query("UPDATE videos SET thumbnailPath = :path WHERE id = :id")
    suspend fun updateThumbnailPath(id: String, path: String?)

    /** Video mulai diputar: hitungan putar +1 dan waktu putar terakhir (Room v5). Tidak menyentuh kolom lain. */
    @Query("UPDATE videos SET playCount = playCount + 1, lastPlayedAt = :now WHERE id = :id")
    suspend fun markPlayed(id: String, now: Long)

    /** Posisi putar terakhir (dipakai pemutar di 9.3). */
    @Query("UPDATE videos SET lastPositionMs = :positionMs WHERE id = :id")
    suspend fun updatePosition(id: String, positionMs: Long)
}

/** Baris indeks ringan Media Feed (lihat [VideoDao.getFeedIndex]). */
data class FeedVideoRow(val id: String, val width: Int, val height: Int, val durationMs: Long, val dateAdded: Long, val volumeName: String?, val relativePath: String?)

data class FeedStampRow(val count: Int, val maxAdded: Long)

data class FeedVideoLiteRow(val id: String, val width: Int, val height: Int, val durationMs: Long, val dateAdded: Long)

data class VideoLocationRow(val id: String, val volumeName: String?, val relativePath: String?, val canonicalKey: String?, val title: String, val sizeBytes: Long, val lastModified: Long)
data class VideoRef(val id: String, val uri: String)
data class MissingMoveRow(val id: String, val sizeBytes: Long, val lastModified: Long, val canonicalKey: String?)
