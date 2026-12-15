package com.localify.app.domain.repository

import com.localify.app.domain.video.PlayabilityResult
import kotlinx.coroutines.flow.Flow

/** Video di library (Phase 9.1). Tidak ada pemutaran di sini: pemutar terpadu dikerjakan di 9.3. */
data class VideoItem(
    val id: String,
    val title: String,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val sizeBytes: Long,
    val dateAdded: Long,
    val folderId: Long?,
    val volumeName: String?,
    val relativePath: String?,
    val isMissing: Boolean,
    val playable: Boolean,
    val unsupportedReason: String?,
    val lastModified: Long = 0L,
    val mimeType: String? = null,
    val playCount: Int = 0,
    val lastPlayedAt: Long = 0L,
    /** Posisi putar terakhir (0 = belum ditonton atau sudah selesai); dipakai playlist Lanjutkan Menonton. */
    val lastPositionMs: Long = 0L
)

interface VideoRepository {
    fun observeVideos(): Flow<List<VideoItem>>

    /** Indeks ringan Media Feed (id, ukuran, tanggal, lokasi). Dibaca sekali per penyusunan feed, bukan seluruh daftar video. */
    suspend fun feedIndex(): List<com.localify.app.domain.feed.FeedVideoCandidate> = emptyList()

    /** Penanda perubahan indeks (jumlah, tanggal tambah terbesar) dan video yang ditambahkan sesudah [since]: sinkronisasi inkremental. */
    /** Indeks tanpa lokasi (hemat) untuk kasus tanpa folder terblokir. */
    suspend fun feedIndexLite(): List<com.localify.app.domain.feed.FeedVideoCandidate> = emptyList()
    suspend fun feedStamp(): Pair<Int, Long> = 0 to 0L
    suspend fun feedIndexSince(since: Long): List<com.localify.app.domain.feed.FeedVideoCandidate> = emptyList()

    /** Data lengkap video menurut id (urutan mengikuti [ids]; yang tidak ada dilewati). */
    suspend fun videoItems(ids: List<String>): List<VideoItem> = emptyList()

    /** Path thumbnail di cache (dibuat bila belum ada); null bila gagal dibuat. */
    suspend fun thumbnailPath(id: String): String?

    /** Memeriksa codec trek sebenarnya dan menyimpan hasilnya (tidak memutar apa pun). */
    suspend fun checkPlayability(id: String): PlayabilityResult

    /**
     * Item pemutar untuk [ids] (urutan dipertahankan; video hilang atau tidak ada dilewati). Posisi awal (lanjut dari
     * posisi terakhir) hanya untuk [startId]. Mengembalikan daftar dan indeks [startId]; null bila tidak ada yang bisa diputar.
     */
    suspend fun playItems(ids: List<String>, startId: String): Pair<List<com.localify.app.domain.model.VideoPlayItem>, Int>?

    /** Informasi lengkap video (berkas, trek, metadata, dukungan dekoder); juga memperbarui status dapat-diputar. */
    suspend fun videoInfo(id: String): List<com.localify.app.domain.video.InfoSection>

    /** Item putar untuk [ids] (dengan posisi lanjut tiap video); id yang tidak ada atau hilang tidak ikut. Dipakai antrean campur. */
    suspend fun videoPlayItems(ids: List<String>): Map<String, com.localify.app.domain.model.VideoPlayItem>

    /** Hitungan "sering diulang" per bagian video (100 bagian); semua nol bila belum ada. */
    suspend fun replayHeat(id: String): IntArray

    /** Bab (chapter) dari berkas video; kosong bila tidak ada atau tidak terbaca. */
    suspend fun chapters(id: String): List<com.localify.app.domain.video.Chapter>

    fun thumbnailCacheBytes(): Long

    /** Hapus semua thumbnail (aman: dibuat ulang saat dibutuhkan). Mengembalikan jumlah berkas. */
    fun clearThumbnails(): Int
}
