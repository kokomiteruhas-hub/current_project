package com.localify.app.domain.repository

import com.localify.app.domain.video.SubtitleCue
import kotlinx.coroutines.flow.Flow

/** Subtitle impor milik satu video (tanpa isi; isi dimuat terpisah). */
data class ImportedSubtitle(val id: Long, val name: String, val format: String)

/**
 * Pilihan subtitle satu video: subtitle impor ([subtitleId]) atau trek tertanam ([embeddedKey]), offset waktu (hanya impor),
 * dan apakah menyala. Keduanya null dengan [enabled] true = ikut pilihan otomatis pemutar.
 */
data class SubtitleSelection(val subtitleId: Long? = null, val embeddedKey: String? = null, val offsetMs: Long = 0L, val enabled: Boolean = true)

/** Lagu yang tertaut ke video; [synced] false = lirik tanpa waktu (tidak bisa jadi subtitle). */
data class LinkedSong(val songKey: String, val title: String, val artist: String?, val synced: Boolean)

/** Usulan lagu untuk video (belum dikonfirmasi). */
data class SongSuggestion(val songKey: String, val title: String, val artist: String?)

/** Penanda pilihan "lirik lagu tertaut" di [SubtitleSelection.embeddedKey] (bukan kunci trek tertanam). */
const val LYRICS_SUBTITLE_KEY = "lyrics"

interface SubtitleRepository {
    /** Kunci media video (kunci kanonik, atau id bila belum ada) tempat subtitle dan pilihan diikat. */
    suspend fun mediaKeyOf(videoId: String): String

    fun observeImported(mediaKey: String): Flow<List<ImportedSubtitle>>
    fun observeSelection(mediaKey: String): Flow<SubtitleSelection>

    /** Mengurai dan menyimpan teks subtitle; mengembalikan id, atau null bila tidak ada baris yang valid. Otomatis memilihnya. */
    suspend fun import(mediaKey: String, name: String, text: String): Long?

    suspend fun loadCues(subtitleId: Long): List<SubtitleCue>
    suspend fun select(mediaKey: String, subtitleId: Long?, embeddedKey: String?, enabled: Boolean)
    suspend fun setOffset(mediaKey: String, offsetMs: Long)
    suspend fun delete(mediaKey: String, subtitleId: Long)

    /** Lagu tertaut (dikonfirmasi) milik video, null bila belum ada atau lagunya tidak lagi tersedia. */
    fun observeLinkedSong(mediaKey: String): Flow<LinkedSong?>

    /** Usulan lagu otomatis; null bila tidak ada yang cocok, sudah tertaut, atau semua usulan pernah ditolak. */
    suspend fun suggestSong(videoId: String, mediaKey: String): SongSuggestion?

    /** Konfirmasi tautan (menggantikan tautan lama) dan otomatis memilih lirik sebagai subtitle. */
    suspend fun linkSong(mediaKey: String, songKey: String)
    suspend fun rejectSong(mediaKey: String, songKey: String)
    suspend fun unlinkSong(mediaKey: String)

    /** Mencari lagu menurut judul atau artis untuk dipasangkan manual (maks. 30 hasil). */
    suspend fun searchSongs(query: String): List<SongSuggestion>

    /** Baris subtitle dari lirik lagu tertaut. */
    suspend fun lyricsCues(songKey: String): List<SubtitleCue>

    /** Pilihan subtitle kedua (teks, lihat SecondarySubtitle); null = mati. */
    fun observeSecondary(mediaKey: String): Flow<String?>
    suspend fun setSecondary(mediaKey: String, value: String?)
}
