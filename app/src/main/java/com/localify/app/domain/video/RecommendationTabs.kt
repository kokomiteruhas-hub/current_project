package com.localify.app.domain.video

import com.localify.app.domain.reco.RecommendationPicker

/** Video minimal yang dibutuhkan penyusun tab (lokasi mentah dari database; dibakukan di sini). */
data class RecoVideo(val id: String, val volume: String?, val path: String?, val isMissing: Boolean = false, val playable: Boolean = true)

enum class RecoTabKind { ALL, FOLDER, PLAYLIST, RELATED, FOR_YOU }

data class RecoTab(val kind: RecoTabKind, val label: String, val ids: List<String>)

/** Data playlist sumber untuk tab; null bila playlist tidak ada lagi (dihapus). */
data class RecoPlaylist(val name: String, val videoIds: List<String>)

/**
 * Penyusun tab overlay rekomendasi (murni, JVM): Semua, Dari [Folder], Dari [Playlist], Terkait, Untuk Anda.
 * Aturan: media hilang atau tidak playable tidak pernah ditampilkan; video yang sedang diputar tidak diulang di daftar; tab kosong disembunyikan;
 * Terkait (folder fisik video aktif) disembunyikan bila isinya sama dengan Dari [Folder]; tab Playlist hilang bila playlist sumber sudah tidak ada.
 */
object RecommendationTabs {
    const val FOR_YOU_COUNT = 24

    fun usable(videos: List<RecoVideo>): List<RecoVideo> = videos.filter { !it.isMissing && it.playable }

    private fun loc(v: RecoVideo) = VideoTree.locationOf(v.volume, v.path)

    /** Video dalam cakupan folder sumber: folder itu saja, atau seluruh cabangnya bila [VideoPlaySource.Folder.recursive]. */
    fun folderIds(src: VideoPlaySource.Folder, usable: List<RecoVideo>, currentId: String?): List<String> =
        usable.filter { v ->
            if (v.id == currentId) return@filter false
            val (vol, p) = loc(v)
            vol == src.volume && if (src.recursive) p.startsWith(src.path) else p == src.path
        }.map { it.id }

    /** Video lain di folder fisik yang sama dengan video aktif (volume + path relatif yang dibakukan, bukan folderId). Kosong bila video aktif tidak dikenal. */
    fun relatedIds(currentId: String?, usable: List<RecoVideo>, all: List<RecoVideo> = usable): List<String> {
        val cur = all.firstOrNull { it.id == currentId } ?: return emptyList()
        val here = loc(cur)
        if (here.first == VideoTree.OTHER) return emptyList() // lokasi tidak diketahui: bukan "folder yang sama"
        return usable.filter { it.id != cur.id && loc(it) == here }.map { it.id }
    }

    /** Playlist sumber: urutan playlist, hanya video yang tersedia dan playable, tanpa video aktif. */
    fun playlistIds(pl: RecoPlaylist, usable: List<RecoVideo>, currentId: String?): List<String> {
        val ok = usable.mapTo(HashSet()) { it.id }
        return pl.videoIds.filter { it in ok && it != currentId }.distinct()
    }

    /**
     * [all] = seluruh video di database (untuk mencari video aktif walau sedang tidak playable); [forYou] = id hasil [RecommendationPicker] (sudah bebas ulang).
     * [playlist] hanya dipakai bila [source] adalah playlist.
     */
    fun build(all: List<RecoVideo>, currentId: String?, source: VideoPlaySource, playlist: RecoPlaylist?, forYou: List<String>): List<RecoTab> {
        val ok = usable(all)
        val tabs = ArrayList<RecoTab>()
        tabs += RecoTab(RecoTabKind.ALL, "Semua", ok.filter { it.id != currentId }.map { it.id })
        var folderTab: RecoTab? = null
        if (source is VideoPlaySource.Folder) {
            val ids = folderIds(source, ok, currentId)
            if (ids.isNotEmpty()) { folderTab = RecoTab(RecoTabKind.FOLDER, "Dari ${source.name}", ids); tabs += folderTab }
        }
        if (source is VideoPlaySource.Playlist && playlist != null) {
            val ids = playlistIds(playlist, ok, currentId)
            if (ids.isNotEmpty()) tabs += RecoTab(RecoTabKind.PLAYLIST, "Dari ${playlist.name}", ids)
        }
        val related = relatedIds(currentId, ok, all)
        if (related.isNotEmpty() && (folderTab == null || related.toSet() != folderTab.ids.toSet())) tabs += RecoTab(RecoTabKind.RELATED, "Terkait", related)
        if (forYou.isNotEmpty()) tabs += RecoTab(RecoTabKind.FOR_YOU, "Untuk Anda", forYou)
        return tabs.filter { it.ids.isNotEmpty() || it.kind == RecoTabKind.ALL }
    }

    /** Koleksi acak lokal ("Untuk Anda"): bukan rekomendasi AI. Picker milik pemanggil (satu instance untuk pool video overlay). */
    fun pickForYou(picker: RecommendationPicker, all: List<RecoVideo>, currentId: String?): List<String> =
        picker.pickMany(usable(all).map { it.id }, FOR_YOU_COUNT, exclude = setOfNotNull(currentId))
}
