package com.localify.app.domain.video

import com.localify.app.domain.repository.VideoItem

/** Mode tampilan tab Video, mengikuti pilihan File Explorer: ikon besar/sedang/kecil, daftar, dan rincian. */
enum class VideoViewMode(val stored: String, val label: String, val columns: Int) {
    LARGE("large", "Ikon besar", 2),
    MEDIUM("medium", "Ikon sedang", 3),
    SMALL("small", "Ikon kecil", 4),
    LIST("list", "Daftar", 1),
    DETAILS("details", "Rincian", 1);

    val isGrid: Boolean get() = this == LARGE || this == MEDIUM || this == SMALL

    companion object {
        /** Nilai tersimpan kosong atau tidak dikenal -> Ikon besar (bawaan). */
        fun fromStored(value: String?): VideoViewMode = entries.firstOrNull { it.stored == value } ?: LARGE
    }
}

enum class VideoSortKey(val stored: String, val label: String) {
    NAME("name", "Nama"),
    ADDED("added", "Tanggal ditambahkan"),
    MODIFIED("modified", "Tanggal diubah"),
    DURATION("duration", "Durasi"),
    SIZE("size", "Ukuran"),
    RESOLUTION("resolution", "Resolusi"),
    FORMAT("format", "Jenis berkas");

    companion object {
        fun fromStored(value: String?): VideoSortKey = entries.firstOrNull { it.stored == value } ?: NAME
    }
}

/** Label jenis berkas dari MIME (video/mp4 -> MP4). Kosong bila tidak diketahui. */
object VideoFormat {
    fun label(mimeType: String?): String {
        val m = mimeType?.trim()?.lowercase().orEmpty()
        if (m.isEmpty()) return ""
        return when (m) {
            "video/mp4" -> "MP4"
            "video/x-matroska" -> "MKV"
            "video/webm" -> "WEBM"
            "video/3gpp", "video/3gpp2" -> "3GP"
            "video/quicktime" -> "MOV"
            "video/x-msvideo", "video/avi" -> "AVI"
            "video/x-flv" -> "FLV"
            "video/mp2t" -> "TS"
            else -> m.substringAfter('/').removePrefix("x-").uppercase()
        }
    }
}

/** Pengurutan video. Seri diurutkan menurut nama supaya hasilnya stabil. [descending] membalik kunci utama saja. */
object VideoSorter {
    private val byName = compareBy<VideoItem, String>(String.CASE_INSENSITIVE_ORDER) { it.title }

    fun sort(videos: List<VideoItem>, key: VideoSortKey, descending: Boolean): List<VideoItem> {
        val primary: Comparator<VideoItem> = when (key) {
            VideoSortKey.NAME -> byName
            VideoSortKey.ADDED -> compareBy { it.dateAdded }
            VideoSortKey.MODIFIED -> compareBy { it.lastModified }
            VideoSortKey.DURATION -> compareBy { it.durationMs }
            VideoSortKey.SIZE -> compareBy { it.sizeBytes }
            VideoSortKey.RESOLUTION -> compareBy<VideoItem> { it.height }.thenBy { it.width }
            VideoSortKey.FORMAT -> compareBy(String.CASE_INSENSITIVE_ORDER) { VideoFormat.label(it.mimeType) }
        }
        val directed = if (descending) primary.reversed() else primary
        return videos.sortedWith(if (key == VideoSortKey.NAME) directed else directed.thenComparing(byName))
    }
}
