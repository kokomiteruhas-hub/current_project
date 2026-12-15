package com.localify.app.domain.history

import com.localify.app.domain.feed.VideoOrientation
import com.localify.app.domain.video.VideoMediaIds
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

object HistoryType { const val MUSIC = "MUSIC"; const val VIDEO = "VIDEO" }

/** Baris History siap tampil (hasil join watch_history dengan videos/songs). [positionMs] dan [durationMs] hanya bermakna untuk video. */
data class HistoryEntry(
    val id: Long,
    val type: String,
    val mediaId: String,
    /** Cadangan klasifikasi Shorts yang dicatat saat putar (dipakai bila ukuran video tidak diketahui, mis. media hilang). */
    val recordedShorts: Boolean,
    val day: Long,
    val playedAt: Long,
    val title: String,
    val subtitle: String?,
    val artworkPath: String?,
    val durationMs: Long,
    val positionMs: Long,
    val playCount: Int,
    val missing: Boolean,
    /** videos.lastModified (kunci cache thumbnail); 0 untuk musik. */
    val modified: Long,
    /** Ukuran video (sudah dikoreksi rotasi) dari tabel videos; 0 bila tidak diketahui / bukan video. */
    val width: Int,
    val height: Int
) {
    /**
     * Shorts = video yang oleh Media Feed digolongkan portrait ([VideoOrientation.isPortrait]); berlaku di History APA PUN cara video dibuka
     * (Feed, folder, pemutar biasa). Bila ukuran tidak diketahui, memakai klasifikasi yang tercatat saat diputar.
     */
    val isShorts: Boolean get() = type == HistoryType.VIDEO && (if (width > 0 && height > 0) VideoOrientation.isPortrait(width, height) else recordedShorts)
}

/** Total putaran dalam satu hari: [video] (termasuk Shorts) dan [music]. */
data class DayTotal(val day: Long, val video: Int, val music: Int)

data class HistoryIdentity(val type: String, val id: String)

sealed interface HistoryListItem {
    data class Header(val day: Long, val label: String) : HistoryListItem
    /** Shorts berurutan pada hari yang sama = satu baris horizontal kartu portrait. */
    data class ShortsRow(val entries: List<HistoryEntry>) : HistoryListItem
    /** Lagu berurutan pada hari yang sama = satu baris horizontal kartu (gaya yang sama dengan Shorts). */
    data class MusicRow(val entries: List<HistoryEntry>) : HistoryListItem
    data class Entry(val entry: HistoryEntry) : HistoryListItem
}

object HistoryRules {
    private val DAYS = arrayOf("Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu", "Minggu")
    private val MONTHS = arrayOf("Januari", "Februari", "Maret", "April", "Mei", "Juni", "Juli", "Agustus", "September", "Oktober", "November", "Desember")

    /** Ringkasan header hari: "5 x video · 7 x musik diputar" (jenis dengan 0 dihilangkan; kosong bila keduanya 0). */
    fun totalsLabel(video: Int, music: Int): String = listOfNotNull(
        if (video > 0) "$video x video" else null,
        if (music > 0) "$music x musik" else null
    ).joinToString(" · ").let { if (it.isEmpty()) it else "$it diputar" }

    /** Identitas stabil dari mediaId pemutar: lagu = id lagu, video = id video (awalan dilepas). Musik dan video tidak pernah bertabrakan. */
    fun identityOf(mediaId: String): HistoryIdentity =
        if (VideoMediaIds.isVideo(mediaId)) HistoryIdentity(HistoryType.VIDEO, VideoMediaIds.videoIdOf(mediaId)) else HistoryIdentity(HistoryType.MUSIC, mediaId)

    fun dayOf(millis: Long, zone: ZoneId = ZoneId.systemDefault()): Long = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate().toEpochDay()

    /** "Hari ini", "Kemarin", nama hari (2-6 hari lalu), selebihnya tanggal ("5 Desember" / "5 Desember 2025"). */
    fun dayLabel(day: Long, today: Long): String {
        val diff = today - day
        if (diff == 0L) return "Hari ini"
        if (diff == 1L) return "Kemarin"
        val date = LocalDate.ofEpochDay(day)
        if (diff in 2..6) return DAYS[date.dayOfWeek.value - 1]
        val base = "${date.dayOfMonth} ${MONTHS[date.monthValue - 1]}"
        return if (date.year == LocalDate.ofEpochDay(today).year) base else "$base ${date.year}"
    }

    /**
     * Susun daftar tampil dari baris yang sudah terurut (terbaru dulu). Di tiap hari: header, lalu SATU baris horizontal Shorts (terbaru paling kiri),
     * lalu SATU baris horizontal lagu tepat di bawahnya, lalu video biasa/landscape (terbaru di atas), apa pun urutan putarnya di hari itu.
     */
    fun buildItems(entries: List<HistoryEntry>, today: Long): List<HistoryListItem> {
        val out = ArrayList<HistoryListItem>(entries.size + 8)
        var currentDay = Long.MIN_VALUE
        var shorts = ArrayList<HistoryEntry>(); var music = ArrayList<HistoryEntry>(); var videos = ArrayList<HistoryEntry>()
        fun flush() {
            if (shorts.isNotEmpty()) out += HistoryListItem.ShortsRow(shorts)
            if (music.isNotEmpty()) out += HistoryListItem.MusicRow(music)
            videos.forEach { out += HistoryListItem.Entry(it) }
            shorts = ArrayList(); music = ArrayList(); videos = ArrayList()
        }
        for (e in entries) {
            if (e.day != currentDay) { flush(); currentDay = e.day; out += HistoryListItem.Header(e.day, dayLabel(e.day, today)) }
            when {
                e.isShorts -> shorts.add(e)
                e.type == HistoryType.MUSIC -> music.add(e)
                else -> videos.add(e)
            }
        }
        flush()
        return out
    }

    /** Lebar bilah progres 0..1 dari posisi terakhir; 0 bila durasi/posisi tidak ada. */
    fun progress(positionMs: Long, durationMs: Long): Float =
        if (durationMs <= 0 || positionMs <= 0) 0f else (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)

    /** Pola LIKE aman: karakter khusus (% _ \) di-escape; dipakai dengan ESCAPE '\'. */
    fun likePattern(query: String): String = "%" + query.trim().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%"
}

/**
 * Penentu kapan sebuah item dicatat: satu kali per "mulai diputar" item itu. Lanjut setelah jeda (id sama, belum direset) tidak mencatat ulang;
 * ganti item, ulang, atau selesai lalu putar lagi memanggil [reset].
 */
class HistoryRecordGate {
    private var last: String? = null
    fun reset() { last = null }
    fun shouldRecord(mediaId: String): Boolean { if (mediaId == last) return false; last = mediaId; return true }
    /** Tandai tanpa mencatat (mis. pemulihan item utama setelah Shorts). */
    fun markSeen(mediaId: String) { last = mediaId }
}
