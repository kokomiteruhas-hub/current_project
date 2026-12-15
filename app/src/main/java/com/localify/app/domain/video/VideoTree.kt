package com.localify.app.domain.video

import com.localify.app.domain.scanner.CanonicalKey

/** Video tersedia dengan lokasinya (volume dan path relatif; null = lokasi tidak diketahui). */
data class TreeVideo(val id: String, val volume: String?, val path: String?)

/** Subfolder (atau volume, di tingkat akar) beserta jumlah video di seluruh cabangnya. */
data class TreeFolder(val volume: String, val path: String, val name: String, val count: Int, val firstId: String)

data class TreeLevel(val folders: List<TreeFolder>, val videoIds: List<String>)

data class Crumb(val label: String, val volume: String?, val path: String)

/**
 * Pohon folder video dari akar penyimpanan: tingkat akar berisi volume (Penyimpanan internal, Kartu SD, dan
 * "Lainnya" untuk lokasi tidak diketahui), lalu masuk bertahap lewat subfolder. Murni dan dapat diuji di JVM.
 */
object VideoTree {
    const val OTHER = "other"
    const val OTHER_LABEL = "Lainnya"

    fun volumeLabel(volume: String): String =
        if (volume == OTHER) OTHER_LABEL else com.localify.app.domain.video.VideoFolderGrouper.volumeLabel(volume)

    /** Lokasi (volume yang dibakukan, path yang dibakukan) sebuah video seperti dipakai pohon; (OTHER, "") bila tidak diketahui. */
    fun locationOf(volume: String?, path: String?): Pair<String, String> {
        val v = TreeVideo("", volume, path)
        return volumeKey(v) to pathOf(v)
    }

    private fun volumeKey(v: TreeVideo): String =
        if (v.volume != null && v.path != null) CanonicalKey.normalizeVolume(v.volume) ?: OTHER else OTHER

    private fun pathOf(v: TreeVideo): String = if (volumeKey(v) == OTHER) "" else CanonicalKey.normalizePath(v.path) ?: ""

    private fun pretty(seg: String) = seg.replaceFirstChar { it.uppercase() }

    /** [volume] null = tingkat akar. [path] dibakukan, diakhiri "/" atau kosong. */
    fun level(videos: List<TreeVideo>, volume: String?, path: String = ""): TreeLevel {
        if (volume == null) {
            val byVolume = LinkedHashMap<String, MutableList<TreeVideo>>()
            for (v in videos) byVolume.getOrPut(volumeKey(v)) { ArrayList() } += v
            val folders = byVolume.map { (vol, list) -> TreeFolder(vol, "", volumeLabel(vol), list.size, list.first().id) }
                .sortedWith(compareBy<TreeFolder> { it.volume == OTHER }.thenBy { it.name.lowercase() })
            return TreeLevel(folders, emptyList())
        }
        val inVolume = videos.filter { volumeKey(it) == volume }
        if (volume == OTHER) return TreeLevel(emptyList(), inVolume.map { it.id })
        val here = CanonicalKey.normalizePath(path) ?: ""
        val direct = ArrayList<String>()
        val subs = LinkedHashMap<String, MutableList<TreeVideo>>()
        for (v in inVolume) {
            val p = pathOf(v)
            if (!p.startsWith(here)) continue
            val rest = p.removePrefix(here)
            if (rest.isEmpty()) direct += v.id
            else subs.getOrPut(rest.substringBefore('/')) { ArrayList() } += v
        }
        val folders = subs.map { (seg, list) -> TreeFolder(volume, here + seg + "/", pretty(seg), list.size, list.first().id) }
            .sortedBy { it.name.lowercase() }
        return TreeLevel(folders, direct)
    }

    /** Jejak dari akar: "Video" > volume > tiap segmen. Tingkat akar hanya berisi satu butir. */
    fun breadcrumb(volume: String?, path: String = ""): List<Crumb> {
        val out = arrayListOf(Crumb("Video", null, ""))
        if (volume == null) return out
        out += Crumb(volumeLabel(volume), volume, "")
        var acc = ""
        for (seg in (CanonicalKey.normalizePath(path) ?: "").split('/').filter { it.isNotEmpty() }) {
            acc += "$seg/"
            out += Crumb(pretty(seg), volume, acc)
        }
        return out
    }

    /** Naik satu tingkat dari ([volume], [path]); null bila sudah di akar. */
    fun parent(volume: String?, path: String): Pair<String?, String>? {
        if (volume == null) return null
        val segs = (CanonicalKey.normalizePath(path) ?: "").split('/').filter { it.isNotEmpty() }
        return if (segs.isEmpty()) (null to "") else (volume to segs.dropLast(1).joinToString("/") { "$it" }.let { if (it.isEmpty()) "" else "$it/" })
    }
}
