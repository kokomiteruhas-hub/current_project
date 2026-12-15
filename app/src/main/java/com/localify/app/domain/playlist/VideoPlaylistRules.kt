package com.localify.app.domain.playlist

import com.localify.app.domain.repository.VideoItem

/**
 * Aturan murni Playlist Video (tanpa Android; dites JVM). Satu video boleh ada di banyak playlist: playlist hanya menyimpan id video
 * permanen ([VideoItem.id]); metadata, thumbnail, dan hitungan putar tetap milik video (satu penghitung global).
 */
enum class PlaylistKind(val key: String?, val title: String) {
    MOST_PLAYED("MOST_PLAYED", "Paling Sering Diputar"),
    FAVORITES("FAVORITES", "Favorit"),
    /** Favorit khusus Shorts: diisi tombol Favorit di HUD Shorts; anggota disimpan di tabel item (bukan dari tabel video_favorites). */
    SHORTS_FAVORITES("SHORTS_FAVORITES", "Favorit Shorts"),
    CONTINUE("CONTINUE", "Lanjutkan Menonton"),
    RECENT("RECENT", "Baru Ditambahkan"),
    WATCH_LATER("WATCH_LATER", "Tonton Nanti"),
    USER(null, "");

    val isSystem: Boolean get() = this != USER

    /** Anggota dan urutan ditentukan aturan sumber; tanpa sortir dan tanpa reorder. */
    val isFixedOrder: Boolean get() = this == MOST_PLAYED || this == CONTINUE || this == RECENT

    /** Anggota disimpan di tabel item dan urutan manual berlaku. */
    val isManual: Boolean get() = this == WATCH_LATER || this == USER || this == SHORTS_FAVORITES

    /** Muncul di sheet "Simpan ke playlist" (Favorit Shorts hanya diisi dari HUD Shorts). */
    val isSaveTarget: Boolean get() = isManual && this != SHORTS_FAVORITES

    val canRename: Boolean get() = this == USER
    val canDelete: Boolean get() = this == USER

    companion object {
        fun fromKey(key: String?): PlaylistKind = entries.firstOrNull { it.key != null && it.key == key } ?: USER
    }
}

enum class PlaylistSort(val stored: String, val label: String) {
    NEWEST_ADDED("newest", "Terbaru ditambahkan"),
    OLDEST_ADDED("oldest", "Terlama ditambahkan"),
    MOST_PLAYED("most", "Paling sering diputar"),
    LEAST_PLAYED("least", "Paling jarang diputar"),
    NAME_AZ("az", "Nama A-Z"),
    NAME_ZA("za", "Nama Z-A"),
    MANUAL("manual", "Urutan manual");

    companion object {
        fun fromStored(v: String?): PlaylistSort = entries.firstOrNull { it.stored == v } ?: MANUAL

        /** Pilihan sortir yang tersedia untuk jenis playlist (kosong = urutan tetap dari aturan sumber). */
        fun optionsFor(kind: PlaylistKind): List<PlaylistSort> = when {
            kind.isFixedOrder -> emptyList()
            kind == PlaylistKind.FAVORITES -> entries.filter { it != MANUAL }
            else -> entries.toList()
        }

        /** Sortir awal bila belum pernah dipilih. */
        fun defaultFor(kind: PlaylistKind): PlaylistSort = when (kind) {
            PlaylistKind.FAVORITES, PlaylistKind.SHORTS_FAVORITES -> NEWEST_ADDED
            else -> MANUAL
        }
    }
}

/** Satu baris anggota playlist. [position] = urutan manual tersimpan (kecil = awal); [addedAt] = waktu masuk playlist. */
data class PlaylistEntry(val videoId: String, val position: Int, val addedAt: Long)

/** Baris siap tampil: entri + data video (null bila baris video tidak ada di library). */
data class PlaylistRow(val entry: PlaylistEntry, val video: VideoItem?) {
    val available: Boolean get() = video != null && !video.isMissing
}

object PlaylistRules {
    const val AUTO_LIMIT = 100

    /** Anggota playlist otomatis dari data video (dihitung di memori dari daftar video yang sudah dimuat Home; tanpa query baru). */
    fun autoEntries(kind: PlaylistKind, videos: List<VideoItem>, favorites: Map<String, Long>): List<PlaylistEntry> = when (kind) {
        PlaylistKind.MOST_PLAYED -> videos.filter { !it.isMissing && it.playCount > 0 }
            .sortedWith(compareByDescending<VideoItem> { it.playCount }.thenByDescending { it.lastPlayedAt }.thenBy { it.title.lowercase() })
            .take(AUTO_LIMIT).mapIndexed { i, v -> PlaylistEntry(v.id, i, v.lastPlayedAt) }
        PlaylistKind.CONTINUE -> videos.filter { !it.isMissing && it.lastPositionMs > 0 && (it.durationMs <= 0 || it.lastPositionMs < it.durationMs) }
            .sortedByDescending { it.lastPlayedAt }
            .take(AUTO_LIMIT).mapIndexed { i, v -> PlaylistEntry(v.id, i, v.lastPlayedAt) }
        PlaylistKind.RECENT -> videos.filter { !it.isMissing }
            .sortedByDescending { it.dateAdded }
            .take(AUTO_LIMIT).mapIndexed { i, v -> PlaylistEntry(v.id, i, v.dateAdded) }
        PlaylistKind.FAVORITES -> favorites.entries.sortedByDescending { it.value }
            .mapIndexed { i, e -> PlaylistEntry(e.key, i, e.value) }
        PlaylistKind.WATCH_LATER, PlaylistKind.USER, PlaylistKind.SHORTS_FAVORITES -> emptyList()
    }

    /** Mengurutkan baris. Sortir tidak pernah mengubah [PlaylistEntry.position] tersimpan; hasil urutan selalu stabil (seri: posisi lalu judul). */
    fun sort(rows: List<PlaylistRow>, sort: PlaylistSort): List<PlaylistRow> {
        fun title(r: PlaylistRow) = r.video?.title?.lowercase().orEmpty()
        fun plays(r: PlaylistRow) = r.video?.playCount ?: 0
        val base = compareBy<PlaylistRow> { it.entry.position }.thenBy { title(it) }
        return when (sort) {
            PlaylistSort.MANUAL -> rows.sortedWith(base)
            PlaylistSort.NEWEST_ADDED -> rows.sortedWith(compareByDescending<PlaylistRow> { it.entry.addedAt }.then(base))
            PlaylistSort.OLDEST_ADDED -> rows.sortedWith(compareBy<PlaylistRow> { it.entry.addedAt }.then(base))
            PlaylistSort.MOST_PLAYED -> rows.sortedWith(compareByDescending<PlaylistRow> { plays(it) }.then(base))
            PlaylistSort.LEAST_PLAYED -> rows.sortedWith(compareBy<PlaylistRow> { plays(it) }.then(base))
            PlaylistSort.NAME_AZ -> rows.sortedWith(compareBy<PlaylistRow> { title(it) }.then(base))
            PlaylistSort.NAME_ZA -> rows.sortedWith(compareByDescending<PlaylistRow> { title(it) }.then(base))
        }
    }

    /** Memindahkan satu elemen (urutan manual); indeks di luar rentang dijepit. */
    fun <T> move(list: List<T>, from: Int, to: Int): List<T> {
        if (from !in list.indices) return list
        val target = to.coerceIn(0, list.lastIndex)
        if (target == from) return list
        val m = list.toMutableList()
        m.add(target, m.removeAt(from))
        return m
    }

    /** Pasangan (id, posisi baru) HANYA untuk yang posisinya berubah: update minimal saat menyimpan urutan. */
    fun positionChanges(oldOrder: List<String>, newOrder: List<String>): List<Pair<String, Int>> {
        val old = oldOrder.withIndex().associate { it.value to it.index }
        return newOrder.withIndex().filter { old[it.value] != it.index }.map { it.value to it.index }
    }
}

/** Gaya cover. CUSTOM hanya per playlist (butuh gambar); bawaan global hanya FIRST/COLLAGE. */
enum class CoverStyle(val stored: String, val label: String) {
    FIRST_THUMBNAIL("first", "Thumbnail video pertama"),
    COLLAGE("collage", "Kolase otomatis"),
    CUSTOM("custom", "Gambar pilihan");

    companion object {
        fun fromStored(v: String?): CoverStyle? = entries.firstOrNull { it.stored == v }
        val globalOptions = listOf(FIRST_THUMBNAIL, COLLAGE)

        /** Gaya efektif: cover khusus playlist menang; gambar hilang/rusak jatuh ke bawaan global (cover khusus tetap tersimpan). */
        fun effective(playlistMode: CoverStyle?, customExists: Boolean, global: CoverStyle): CoverStyle {
            val g = if (global == CUSTOM) FIRST_THUMBNAIL else global
            return when (playlistMode) {
                null -> g
                CUSTOM -> if (customExists) CUSTOM else g
                else -> playlistMode
            }
        }
    }
}

/** Mode ulang playlist (Pengaturan > Playlist). FOLLOW = ikuti tombol ulang pemutar. */
enum class PlaylistRepeat(val stored: String, val label: String) {
    FOLLOW("follow", "Ikuti pemutar"), ALL("all", "Ulangi playlist"), OFF("off", "Jangan ulangi");
    companion object { fun fromStored(v: String?) = entries.firstOrNull { it.stored == v } ?: FOLLOW }
}

/** Pengaturan Playlist (disimpan di app_settings). */
data class PlaylistSettings(
    val coverStyle: CoverStyle = CoverStyle.FIRST_THUMBNAIL,
    val autoplayNext: Boolean = true,
    val repeat: PlaylistRepeat = PlaylistRepeat.FOLLOW
)

/** Urutan kartu playlist di Home yang diatur pengguna (tersimpan sebagai daftar id). */
object CardOrder {
    /** Mengurutkan [defaultIds] menurut [saved]; id yang belum tercatat mengikuti urutan bawaan setelahnya; id tersimpan yang sudah tidak ada diabaikan. */
    fun apply(defaultIds: List<Long>, saved: List<Long>): List<Long> {
        val present = defaultIds.toSet()
        val first = saved.filter { it in present }.distinct()
        return first + defaultIds.filter { it !in first }
    }
    fun encode(ids: List<Long>) = ids.joinToString(",")
    fun decode(s: String?): List<Long> = s?.split(',')?.mapNotNull { it.trim().toLongOrNull() }.orEmpty()
}
