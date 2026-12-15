package com.localify.app.domain.library

/**
 * Logika murni Your Library (tanpa Android, dites JVM): daftar tab dan urutannya, spesifikasi urutan per tab, dan filter bergrup gaya MX Player.
 * Tampilan hanya memanggil fungsi di sini, jadi aturan urutan/filter tidak tersebar di UI.
 */
enum class LibraryTabId(val id: String, val label: String) {
    PLAYLISTS("playlists", "Playlists"), ALBUMS("albums", "Albums"), ARTISTS("artists", "Artists"), SONGS("songs", "Songs"),
    MEDIA("media", "Media"), FOLDERS("folders", "Folders"), VIDEOS("videos", "Video"), FAVORITES("favorites", "Favorites");

    companion object {
        /** Urutan bawaan tab. Tab Media berada tepat sesudah Songs. */
        val DEFAULT: List<LibraryTabId> = entries.toList()

        fun fromId(id: String?): LibraryTabId? = entries.firstOrNull { it.id == id }

        /**
         * Urutan tersimpan "id,id,..." dipulihkan dengan aman: id tak dikenal dan duplikat dibuang; tab yang belum tercatat (mis. tab baru dari pembaruan
         * aplikasi) disisipkan pada posisi bawaannya relatif terhadap tetangga yang sudah ada, bukan ditumpuk di akhir.
         */
        fun parseOrder(stored: String?): List<LibraryTabId> {
            val saved = stored?.split(',')?.mapNotNull { fromId(it.trim()) }?.distinct().orEmpty()
            if (saved.isEmpty()) return DEFAULT
            val result = saved.toMutableList()
            for (tab in DEFAULT) if (tab !in result) {
                val prev = DEFAULT.take(DEFAULT.indexOf(tab)).lastOrNull { it in result }
                result.add(if (prev == null) 0 else result.indexOf(prev) + 1, tab)
            }
            return result
        }

        fun encodeOrder(order: List<LibraryTabId>): String = order.joinToString(",") { it.id }

        /** Memindahkan tab pada indeks [from] ke indeks [to]; indeks di luar batas dijepit. */
        fun move(order: List<LibraryTabId>, from: Int, to: Int): List<LibraryTabId> {
            if (order.isEmpty() || from !in order.indices) return order
            val target = to.coerceIn(0, order.lastIndex)
            if (target == from) return order
            return order.toMutableList().also { it.add(target, it.removeAt(from)) }
        }
    }
}

/** Kunci urutan. Hanya yang relevan untuk sebuah tab yang ditawarkan ([TabSorts.fieldsFor]). */
enum class SortField(val id: String, val label: String, val ascLabel: String, val descLabel: String) {
    NAME("name", "Nama", "A–Z", "Z–A"),
    ARTIST("artist", "Artis", "A–Z", "Z–A"),
    ALBUM("album", "Album", "A–Z", "Z–A"),
    YEAR("year", "Tahun", "Terlama", "Terbaru"),
    DATE_ADDED("added", "Tanggal ditambahkan", "Terlama", "Terbaru"),
    DATE_MODIFIED("modified", "Tanggal dimodifikasi", "Terlama", "Terbaru"),
    DURATION("duration", "Durasi", "Terpendek", "Terpanjang"),
    SIZE("size", "Ukuran berkas", "Terkecil", "Terbesar"),
    LAST_PLAYED("last_played", "Terakhir diputar", "Terlama", "Terbaru"),
    MOST_PLAYED("most_played", "Paling sering diputar", "Tersedikit", "Terbanyak"),
    COUNT("count", "Jumlah lagu", "Tersedikit", "Terbanyak"),
    ALBUM_COUNT("album_count", "Jumlah album", "Tersedikit", "Terbanyak");

    companion object { fun fromId(id: String?): SortField? = entries.firstOrNull { it.id == id } }
}

/** Kunci dan arah urutan; tersimpan sebagai "id:asc" atau "id:desc". */
data class SortSpec(val field: SortField, val ascending: Boolean) {
    val stored: String get() = "${this.field.id}:${if (ascending) "asc" else "desc"}"
    val directionLabel: String get() = if (ascending) this.field.ascLabel else this.field.descLabel

    companion object {
        /** Nilai tersimpan yang tidak dikenal atau tidak relevan untuk [tab] diganti bawaan tab. */
        fun parse(stored: String?, tab: LibraryTabId): SortSpec {
            val parts = stored?.split(':').orEmpty()
            val field = SortField.fromId(parts.getOrNull(0))?.takeIf { it in TabSorts.fieldsFor(tab) } ?: return TabSorts.defaultFor(tab)
            return SortSpec(field, parts.getOrNull(1) != "desc")
        }

        /** Arah awal yang wajar saat pengguna memilih kunci baru: tanggal/jumlah/durasi/ukuran/diputar mulai dari yang terbesar-terbaru, teks mulai A–Z. */
        fun firstDirection(field: SortField): Boolean = when (field) {
            SortField.NAME, SortField.ARTIST, SortField.ALBUM -> true
            else -> false
        }
    }
}

object TabSorts {
    private val SONG_FIELDS = listOf(
        SortField.NAME, SortField.ARTIST, SortField.ALBUM, SortField.YEAR, SortField.DATE_ADDED, SortField.DATE_MODIFIED,
        SortField.DURATION, SortField.SIZE, SortField.LAST_PLAYED, SortField.MOST_PLAYED
    )

    /** Hanya kunci yang punya data untuk tab itu; Video memakai menu urutnya sendiri sehingga tidak ada di sini. */
    fun fieldsFor(tab: LibraryTabId): List<SortField> = when (tab) {
        LibraryTabId.PLAYLISTS -> listOf(SortField.NAME, SortField.DATE_ADDED, SortField.COUNT)
        LibraryTabId.ALBUMS -> listOf(SortField.NAME, SortField.ARTIST, SortField.YEAR, SortField.COUNT)
        LibraryTabId.ARTISTS -> listOf(SortField.NAME, SortField.COUNT, SortField.ALBUM_COUNT)
        LibraryTabId.FOLDERS -> listOf(SortField.NAME, SortField.COUNT)
        LibraryTabId.SONGS, LibraryTabId.FAVORITES -> SONG_FIELDS
        LibraryTabId.MEDIA -> listOf(
            SortField.NAME, SortField.DATE_ADDED, SortField.DATE_MODIFIED, SortField.DURATION, SortField.SIZE, SortField.LAST_PLAYED, SortField.MOST_PLAYED
        )
        LibraryTabId.VIDEOS -> emptyList()
    }

    /** Bawaan semua tab: Nama A–Z (sama seperti sebelum urutan bisa dipilih). */
    fun defaultFor(tab: LibraryTabId): SortSpec = SortSpec(SortField.NAME, true)
}

enum class MediaKind { AUDIO, VIDEO }

/** Satu baris media (lagu atau video) dalam bentuk netral untuk urut/filter; [key] unik per jenis ("s:id" / "v:id"). */
data class MediaEntry(
    val key: String,
    val kind: MediaKind,
    val title: String,
    val artist: String? = null,
    val album: String? = null,
    val year: Int? = null,
    val dateAdded: Long = 0L,
    val lastModified: Long = 0L,
    val durationMs: Long = 0L,
    val sizeBytes: Long = 0L,
    val plays: Int = 0,
    val lastPlayedAt: Long = 0L,
    val mimeType: String? = null,
    val height: Int = 0,
    val favorite: Boolean = false
)

private val ci = String.CASE_INSENSITIVE_ORDER

/** Urutkan media menurut [spec]; stabil, huruf besar/kecil diabaikan, nilai kosong selalu di akhir, dan judul menjadi pemecah seri. */
fun List<MediaEntry>.sortedBy(spec: SortSpec): List<MediaEntry> {
    val text: ((MediaEntry) -> String?)? = when (spec.field) {
        SortField.NAME -> { e -> e.title }
        SortField.ARTIST -> { e -> e.artist?.takeIf { it.isNotBlank() } }
        SortField.ALBUM -> { e -> e.album?.takeIf { it.isNotBlank() } }
        else -> null
    }
    if (text != null) {
        val withValue = filter { text(it) != null }
        val without = filter { text(it) == null }
        val v = Comparator<MediaEntry> { a, b -> text(a)!!.compareTo(text(b)!!, ignoreCase = true) }
        val cmp = (if (spec.ascending) v else v.reversed()).thenComparing { a, b -> a.title.compareTo(b.title, ignoreCase = true) }
        return withValue.sortedWith(cmp) + without.sortedWith(compareBy(ci) { it.title })
    }
    val num: (MediaEntry) -> Long? = when (spec.field) {
        SortField.YEAR -> { e -> e.year?.toLong() }
        SortField.DATE_ADDED -> { e -> e.dateAdded.takeIf { it > 0 } }
        SortField.DATE_MODIFIED -> { e -> e.lastModified.takeIf { it > 0 } }
        SortField.DURATION -> { e -> e.durationMs.takeIf { it > 0 } }
        SortField.SIZE -> { e -> e.sizeBytes.takeIf { it > 0 } }
        SortField.LAST_PLAYED -> { e -> e.lastPlayedAt.takeIf { it > 0 } }
        SortField.MOST_PLAYED -> { e -> e.plays.toLong().takeIf { it > 0 } }
        else -> { _ -> null }
    }
    val withValue = filter { num(it) != null }
    val without = filter { num(it) == null }
    val v = Comparator<MediaEntry> { a, b -> num(a)!!.compareTo(num(b)!!) }
    val byValue = (if (spec.ascending) v else v.reversed()).thenComparing { a, b -> a.title.compareTo(b.title, ignoreCase = true) }
    return withValue.sortedWith(byValue) + without.sortedWith(compareBy(ci) { it.title })
}

// ---- Koleksi (playlist, album, artis, folder): urutan murni di atas nilai sederhana ----

/** Urutkan [items] menurut [spec]. [text]/[number] menyediakan nilai per kunci; kunci tak dikenal dianggap nama. Judul memecah seri. */
fun <T> List<T>.sortedByField(spec: SortSpec, name: (T) -> String, text: (T, SortField) -> String? = { _, _ -> null }, number: (T, SortField) -> Long? = { _, _ -> null }): List<T> {
    val isText = spec.field == SortField.NAME || spec.field == SortField.ARTIST || spec.field == SortField.ALBUM
    return if (isText) {
        val key: (T) -> String? = { if (spec.field == SortField.NAME) name(it) else text(it, spec.field)?.takeIf { s -> s.isNotBlank() } }
        val withValue = filter { key(it) != null }; val without = filter { key(it) == null }
        val v = Comparator<T> { a, b -> key(a)!!.compareTo(key(b)!!, ignoreCase = true) }
        val cmp = (if (spec.ascending) v else v.reversed()).thenComparing { a, b -> name(a).compareTo(name(b), ignoreCase = true) }
        withValue.sortedWith(cmp) + without.sortedWith { a, b -> name(a).compareTo(name(b), ignoreCase = true) }
    } else {
        val withValue = filter { number(it, spec.field) != null }; val without = filter { number(it, spec.field) == null }
        val v = Comparator<T> { a, b -> number(a, spec.field)!!.compareTo(number(b, spec.field)!!) }
        val cmp = (if (spec.ascending) v else v.reversed()).thenComparing { a, b -> name(a).compareTo(name(b), ignoreCase = true) }
        withValue.sortedWith(cmp) + without.sortedWith { a, b -> name(a).compareTo(name(b), ignoreCase = true) }
    }
}

// ---- Filter gaya MX: kategori berisi beberapa pilihan; antar-kategori AND, dalam kategori OR ----

data class FilterOption(val id: String, val label: String)
data class FilterGroup(val id: String, val label: String, val options: List<FilterOption>)

/** Pilihan aktif: id kategori -> id pilihan. Kategori tanpa pilihan = tidak menyaring. */
typealias FilterSelection = Map<String, Set<String>>

object LibraryFilters {
    const val G_TYPE = "type"; const val G_DURATION = "duration"; const val G_FORMAT = "format"; const val G_FAVORITE = "favorite"
    const val G_RESOLUTION = "resolution"; const val G_WATCHED = "watched"; const val G_SIZE = "size"; const val G_DECADE = "decade"

    private val typeGroup = FilterGroup(G_TYPE, "Jenis", listOf(FilterOption("audio", "Audio"), FilterOption("video", "Video")))
    private val durationGroup = FilterGroup(G_DURATION, "Durasi", listOf(FilterOption("short", "< 3 mnt"), FilterOption("medium", "3–6 mnt"), FilterOption("long", "> 6 mnt")))
    private val formatGroup = FilterGroup(
        G_FORMAT, "Format audio",
        listOf(FilterOption("mp3", "MP3"), FilterOption("flac", "FLAC"), FilterOption("aac", "AAC/M4A"), FilterOption("ogg", "OGG/Opus"), FilterOption("wav", "WAV"), FilterOption("other", "Lainnya"))
    )
    private val favoriteGroup = FilterGroup(G_FAVORITE, "Favorit", listOf(FilterOption("only", "Hanya favorit")))
    private val resolutionGroup = FilterGroup(G_RESOLUTION, "Resolusi video", listOf(FilterOption("sd", "SD"), FilterOption("hd", "HD 720p"), FilterOption("fhd", "Full HD"), FilterOption("uhd", "4K+")))
    private val watchedGroup = FilterGroup(G_WATCHED, "Tontonan", listOf(FilterOption("new", "Belum ditonton"), FilterOption("seen", "Sudah ditonton")))
    private val countGroup = FilterGroup(G_SIZE, "Jumlah lagu", listOf(FilterOption("empty", "Kosong"), FilterOption("small", "1–10"), FilterOption("large", "> 10")))
    private val decadeGroup = FilterGroup(G_DECADE, "Tahun", listOf(FilterOption("old", "Sebelum 2000"), FilterOption("2000s", "2000–2009"), FilterOption("2010s", "2010–2019"), FilterOption("2020s", "2020+")))

    /** Kategori yang relevan untuk tab; Video memakai menu sendiri sehingga kosong. */
    fun groupsFor(tab: LibraryTabId): List<FilterGroup> = when (tab) {
        LibraryTabId.SONGS -> listOf(durationGroup, formatGroup, favoriteGroup)
        LibraryTabId.FAVORITES -> listOf(durationGroup, formatGroup)
        LibraryTabId.MEDIA -> listOf(typeGroup, durationGroup, formatGroup, resolutionGroup, watchedGroup, favoriteGroup)
        LibraryTabId.PLAYLISTS -> listOf(countGroup)
        LibraryTabId.ALBUMS -> listOf(decadeGroup, countGroup)
        LibraryTabId.ARTISTS -> listOf(countGroup)
        LibraryTabId.FOLDERS -> listOf(countGroup)
        LibraryTabId.VIDEOS -> emptyList()
    }

    fun isActive(sel: FilterSelection): Boolean = sel.values.any { it.isNotEmpty() }
    fun activeCount(sel: FilterSelection): Int = sel.values.sumOf { it.size }

    /** Hapus pilihan yang kategorinya tidak ada di tab ini. */
    fun sanitize(tab: LibraryTabId, sel: FilterSelection): FilterSelection {
        val groups = groupsFor(tab).associateBy { it.id }
        return sel.mapNotNull { (g, ids) ->
            val valid = groups[g]?.options?.map { it.id }?.toSet() ?: return@mapNotNull null
            (ids intersect valid).takeIf { it.isNotEmpty() }?.let { g to it }
        }.toMap()
    }

    fun toggle(sel: FilterSelection, group: String, option: String): FilterSelection {
        val cur = sel[group].orEmpty()
        val next = if (option in cur) cur - option else cur + option
        return if (next.isEmpty()) sel - group else sel + (group to next)
    }

    /** Label ringkas semua pilihan aktif (untuk indikator): pasangan (id kategori, id pilihan) ke label. */
    fun activeLabels(tab: LibraryTabId, sel: FilterSelection): List<Triple<String, String, String>> =
        groupsFor(tab).flatMap { g -> g.options.filter { it.id in sel[g.id].orEmpty() }.map { Triple(g.id, it.id, it.label) } }

    private fun any(sel: FilterSelection, group: String, test: (String) -> Boolean): Boolean {
        val chosen = sel[group].orEmpty()
        return chosen.isEmpty() || chosen.any(test)
    }

    private fun durationBucket(ms: Long) = if (ms < 3 * 60_000L) "short" else if (ms <= 6 * 60_000L) "medium" else "long"

    fun formatOf(mime: String?): String = when (mime?.lowercase()) {
        "audio/mpeg", "audio/mp3" -> "mp3"
        "audio/flac", "audio/x-flac" -> "flac"
        "audio/mp4", "audio/aac", "audio/x-m4a", "audio/m4a", "audio/aacp" -> "aac"
        "audio/ogg", "audio/opus", "application/ogg", "audio/x-vorbis" -> "ogg"
        "audio/wav", "audio/x-wav", "audio/vnd.wave" -> "wav"
        else -> "other"
    }

    private fun resolutionBucket(height: Int) = when { height >= 2000 -> "uhd"; height >= 1000 -> "fhd"; height >= 700 -> "hd"; else -> "sd" }

    /** Apakah [e] lolos filter. Kategori yang hanya berlaku untuk satu jenis tidak menyingkirkan jenis lain (mis. Format tidak menyaring video). */
    fun matches(e: MediaEntry, sel: FilterSelection): Boolean {
        if (!any(sel, G_TYPE) { (it == "audio") == (e.kind == MediaKind.AUDIO) }) return false
        if (!any(sel, G_DURATION) { it == durationBucket(e.durationMs) }) return false
        if (e.kind == MediaKind.AUDIO && !any(sel, G_FORMAT) { it == formatOf(e.mimeType) }) return false
        if (e.kind == MediaKind.VIDEO && !any(sel, G_RESOLUTION) { it == resolutionBucket(e.height) }) return false
        if (e.kind == MediaKind.VIDEO && !any(sel, G_WATCHED) { (it == "seen") == (e.plays > 0) }) return false
        if (e.kind == MediaKind.AUDIO && sel[G_FAVORITE].orEmpty().isNotEmpty() && !e.favorite) return false
        return true
    }

    private fun countBucket(n: Int) = if (n <= 0) "empty" else if (n <= 10) "small" else "large"
    fun matchesCount(trackCount: Int, sel: FilterSelection) = any(sel, G_SIZE) { it == countBucket(trackCount) }

    fun decadeOf(year: Int?): String? = year?.let { if (it < 2000) "old" else if (it < 2010) "2000s" else if (it < 2020) "2010s" else "2020s" }
    fun matchesAlbum(year: Int?, trackCount: Int, sel: FilterSelection): Boolean =
        matchesCount(trackCount, sel) && any(sel, G_DECADE) { it == decadeOf(year) }
}

/**
 * Agregat per folder untuk penelusuran tab Media, dihitung SEKALI per daftar (satu lintasan, O(N x kedalaman)) — bukan memindai seluruh daftar untuk tiap folder
 * (O(F x N)). Kunci "volume|jalur/" (jalur dibakukan, diakhiri "/" atau kosong = akar volume); tiap berkas dihitung di semua leluhurnya, jadi jumlah mencakup
 * seluruh cabang. [musicFolderIds] = folder musik yang memiliki lagu di cabang itu (untuk aturan rekomendasi).
 */
object FolderStats {
    class Item(val volume: String, val path: String, val audio: Boolean, val sizeBytes: Long, val musicFolderId: Long?)
    class Agg { var audio = 0; var video = 0; var sizeBytes = 0L; val musicFolderIds = LinkedHashSet<Long>() }

    fun key(volume: String, path: String) = "$volume|$path"

    fun aggregate(items: List<Item>): Map<String, Agg> {
        val map = HashMap<String, Agg>()
        for (it in items) {
            var prefix = ""
            // akar volume lalu tiap segmen: "vol|" , "vol|a/" , "vol|a/b/" ...
            var cur = map.getOrPut(key(it.volume, prefix)) { Agg() }
            add(cur, it)
            var from = 0
            while (true) {
                val slash = it.path.indexOf('/', from)
                if (slash < 0) break
                prefix = it.path.substring(0, slash + 1)
                from = slash + 1
                cur = map.getOrPut(key(it.volume, prefix)) { Agg() }
                add(cur, it)
            }
        }
        return map
    }

    private fun add(a: Agg, i: Item) {
        if (i.audio) a.audio++ else a.video++
        a.sizeBytes += i.sizeBytes
        i.musicFolderId?.let { a.musicFolderIds += it }
    }
}
