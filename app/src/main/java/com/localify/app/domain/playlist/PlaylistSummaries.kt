package com.localify.app.domain.playlist

import com.localify.app.domain.repository.VideoItem

/** Playlist siap tampil (tanpa anggota). */
data class PlaylistInfo(
    val id: Long, val kind: PlaylistKind, val name: String, val coverMode: CoverStyle?, val coverPath: String?,
    val sort: PlaylistSort, val sessionsStarted: Int, val sessionsCompleted: Int
)

/** Ringkasan kartu playlist (Home). [availableCount] hanya video yang tersedia; [unavailableCount] = anggota yang berkasnya hilang/tidak ada. */
data class PlaylistCardUi(
    val id: Long, val kind: PlaylistKind, val name: String, val availableCount: Int, val unavailableCount: Int,
    val coverStyle: CoverStyle, val coverVideos: List<VideoItem>, val customPath: String?,
    val sessionsStarted: Int, val sessionsCompleted: Int
)

object PlaylistSummaries {
    /** Baris playlist urut tampil (anggota manual atau otomatis, lalu sortir per playlist; playlist urutan-tetap tidak disortir). */
    fun rowsFor(
        info: PlaylistInfo, videos: List<VideoItem>, byId: Map<String, VideoItem>,
        manual: List<PlaylistEntry>, favorites: Map<String, Long>
    ): List<PlaylistRow> {
        val entries = if (info.kind.isManual) manual else PlaylistRules.autoEntries(info.kind, videos, favorites)
        val rows = entries.map { PlaylistRow(it, byId[it.videoId]) }
        return if (info.kind.isFixedOrder) rows else PlaylistRules.sort(rows, info.sort)
    }

    /** Kartu untuk semua playlist: satu lintasan, tanpa query per playlist. */
    fun build(
        infos: List<PlaylistInfo>, items: Map<Long, List<PlaylistEntry>>, videos: List<VideoItem>, favorites: Map<String, Long>,
        globalCover: CoverStyle, customExists: (String) -> Boolean
    ): List<PlaylistCardUi> {
        val byId = videos.associateBy { it.id }
        return infos.map { info ->
            val rows = rowsFor(info, videos, byId, items[info.id].orEmpty(), favorites)
            val avail = rows.filter { it.available }
            val custom = info.coverPath?.takeIf { customExists(it) }
            val style = CoverStyle.effective(info.coverMode, custom != null, globalCover)
            val need = if (style == CoverStyle.COLLAGE) 4 else 1
            PlaylistCardUi(
                info.id, info.kind, info.name, avail.size, rows.size - avail.size, style,
                avail.take(need).mapNotNull { it.video }, if (style == CoverStyle.CUSTOM) custom else null,
                info.sessionsStarted, info.sessionsCompleted
            )
        }
    }
}
