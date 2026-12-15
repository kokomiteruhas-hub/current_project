package com.localify.app.domain.video

/** Pengenal item video di antrean pemutar. Item musik memakai id lagu apa adanya, jadi awalan ini membedakannya. */
object VideoMediaIds {
    const val PREFIX = "video:"

    fun isVideo(mediaId: String?): Boolean = mediaId != null && mediaId.startsWith(PREFIX)
    fun mediaIdOf(videoId: String): String = PREFIX + videoId
    fun videoIdOf(mediaId: String): String = mediaId.removePrefix(PREFIX)

    /**
     * Antrean yang berisi video TIDAK disimpan sebagai antrean musik (D-R3 A+, D-R22): antrean musik terakhir di
     * database tetap utuh dan antrean video tidak dipulihkan setelah aplikasi ditutup.
     */
    fun isPersistableMusicQueue(mediaIds: List<String>): Boolean = mediaIds.none { isVideo(it) }

    /**
     * Antrean campur: yang disimpan hanya lagunya (video tidak dipulihkan). Indeks dipetakan ke lagu pada atau tepat sebelum posisi
     * sekarang. null bila tidak ada lagu sama sekali (antrean video murni tidak menimpa antrean musik tersimpan).
     */
    fun persistableMusicPart(mediaIds: List<String>, currentIndex: Int): Pair<List<String>, Int>? {
        val songs = mediaIds.filterNot { isVideo(it) }
        if (songs.isEmpty()) return null
        val before = mediaIds.take((currentIndex + 1).coerceIn(0, mediaIds.size)).count { !isVideo(it) }
        val idx = if (currentIndex in mediaIds.indices && !isVideo(mediaIds[currentIndex])) before - 1 else before.coerceAtLeast(1) - 1
        return songs to idx.coerceIn(0, songs.lastIndex)
    }
}

object VideoResume {
    const val MIN_RESUME_MS = 5_000L
    const val END_MARGIN_MS = 10_000L

    /** Posisi awal saat video diputar lagi: lanjut dari posisi terakhir kecuali di awal sekali atau hampir selesai. */
    fun startPosition(lastPositionMs: Long, durationMs: Long): Long {
        if (lastPositionMs < MIN_RESUME_MS) return 0L
        if (durationMs > 0 && durationMs - lastPositionMs < END_MARGIN_MS) return 0L
        return lastPositionMs
    }

    /** Posisi yang disimpan: dekat awal atau akhir disimpan 0 (dianggap belum/sudah selesai ditonton). */
    fun positionToSave(positionMs: Long, durationMs: Long): Long = startPosition(positionMs.coerceAtLeast(0L), durationMs)
}

/**
 * Media terakhir yang dibuka (dipisah dari antrean musik tersimpan): jenis (audio/video), dan untuk video antrean videonya.
 * Dipakai memulihkan Mini Player ke jenis yang benar setelah aplikasi ditutup. Murni, dites JVM.
 */
object LastMedia {
    const val KIND_AUDIO = "audio"
    const val KIND_VIDEO = "video"
    const val MAX_VIDEO_QUEUE = 500

    data class Snapshot(val kind: String, val videoIds: List<String>, val videoIndex: Int)

    /** null bila antrean kosong atau indeks tidak valid (jangan menimpa catatan terakhir dengan keadaan kosong). */
    fun of(mediaIds: List<String>, currentIndex: Int): Snapshot? {
        val current = mediaIds.getOrNull(currentIndex) ?: return null
        if (!VideoMediaIds.isVideo(current)) return Snapshot(KIND_AUDIO, emptyList(), 0)
        val videos = mediaIds.filter { VideoMediaIds.isVideo(it) }
        val idx = videos.indexOf(current).coerceAtLeast(0)
        // Batasi antrean tersimpan di sekitar item aktif agar nilai pengaturan tidak membesar.
        val from = (idx - MAX_VIDEO_QUEUE / 2).coerceAtLeast(0)
        val window = videos.drop(from).take(MAX_VIDEO_QUEUE)
        return Snapshot(KIND_VIDEO, window.map { VideoMediaIds.videoIdOf(it) }, idx - from)
    }
}
