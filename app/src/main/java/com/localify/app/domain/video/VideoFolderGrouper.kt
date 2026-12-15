package com.localify.app.domain.video

/** Satu grup folder. [videoIds] urut sesuai urutan masukan; [firstId] dipakai untuk thumbnail grup. */
data class VideoFolderGroup(
    val key: String,
    val label: String,
    val subtitle: String,
    val videoIds: List<String>
) {
    val count: Int get() = videoIds.size
    val firstId: String? get() = videoIds.firstOrNull()
}

/** Masukan minimal untuk pengelompokan (dipisah dari model UI supaya murni dan mudah diuji). */
data class GroupableVideo(val id: String, val title: String, val volume: String?, val path: String?, val isMissing: Boolean)

/**
 * Mengelompokkan video menurut folder tempatnya berada (satu tingkat: satu direktori = satu grup). Video yang hilang
 * tidak dihitung. Video tanpa lokasi (penyedia cloud, path tidak dikenal) masuk grup "Lainnya".
 */
object VideoFolderGrouper {
    const val OTHER_KEY = "other"

    fun volumeLabel(volume: String?): String = when {
        volume == null -> ""
        volume == "primary" || volume == "external_primary" -> "Penyimpanan internal"
        else -> "Kartu SD ($volume)"
    }

    /** "movies/trip/" -> "Movies/Trip" (path di database huruf kecil). */
    fun prettyPath(path: String): String =
        path.trim('/').split('/').filter { it.isNotEmpty() }.joinToString("/") { seg -> seg.replaceFirstChar { it.uppercase() } }

    /**
     * [filter] kosong = semua. Bila terisi: grup yang namanya cocok menampilkan semua videonya; selain itu hanya video
     * yang judulnya cocok, dan grup tanpa video cocok disembunyikan.
     */
    fun group(videos: List<GroupableVideo>, filter: String = ""): List<VideoFolderGroup> {
        val q = filter.trim()
        val byKey = LinkedHashMap<String, MutableList<GroupableVideo>>()
        for (v in videos) {
            if (v.isMissing) continue
            val hasLocation = v.volume != null && !v.path.isNullOrEmpty()
            byKey.getOrPut(if (hasLocation) "${v.volume}|${v.path}" else OTHER_KEY) { ArrayList() } += v
        }
        val out = ArrayList<VideoFolderGroup>()
        for ((key, list) in byKey) {
            val first = list.first()
            val label = if (key == OTHER_KEY) "Lainnya" else prettyPath(first.path!!).substringAfterLast('/')
            val sub = if (key == OTHER_KEY) "Lokasi tidak diketahui"
            else prettyPath(first.path!!) + " · " + volumeLabel(first.volume)
            val shown = when {
                q.isEmpty() -> list
                label.contains(q, ignoreCase = true) || sub.contains(q, ignoreCase = true) -> list
                else -> list.filter { it.title.contains(q, ignoreCase = true) }
            }
            if (shown.isNotEmpty()) out += VideoFolderGroup(key, label, sub, shown.map { it.id })
        }
        return out.sortedWith(compareBy<VideoFolderGroup> { it.key == OTHER_KEY }.thenBy { it.label.lowercase() }.thenBy { it.subtitle.lowercase() })
    }
}
