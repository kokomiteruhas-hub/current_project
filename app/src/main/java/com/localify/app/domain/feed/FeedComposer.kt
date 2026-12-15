package com.localify.app.domain.feed

import kotlin.random.Random

/** Kandidat video untuk feed (indeks ringan: tanpa judul/ukuran). Orientasi memakai lebar/tinggi yang sudah dikoreksi rotasi. */
data class FeedVideoCandidate(
    val id: String, val width: Int, val height: Int, val durationMs: Long, val dateAdded: Long,
    val volumeName: String?, val relativePath: String?
) {
    val isPortrait: Boolean get() = VideoOrientation.isPortrait(width, height)
}

/** Kandidat lagu untuk feed. [hasAlbum] = lagu punya informasi album (syarat masuk rekomendasi Shorts musik). */
data class FeedSongCandidate(val id: String, val hasAlbum: Boolean, val dateAdded: Long, val folderId: Long?)

enum class FeedOrder { RANDOM, NEWEST, MIXED }

/** Satu entri feed. [key] unik selama sesi (memuat nomor urut) sehingga aman sebagai kunci LazyColumn walau id berulang setelah kolam habis. */
sealed interface FeedEntry {
    val key: String

    data class Landscape(val id: String, override val key: String) : FeedEntry
    data class ShortsShelf(val ids: List<String>, override val key: String) : FeedEntry
    data class Music(val id: String, override val key: String) : FeedEntry
    data class MusicShelf(val ids: List<String>, override val key: String) : FeedEntry
    /** Community Post: [FeedSource.PHOTO_MIN]..[FeedSource.PHOTO_MAX] foto acak dari folder yang diizinkan (id MediaStore sebagai teks). */
    data class Community(val ids: List<String>, override val key: String) : FeedEntry
}

/** Entri tab Shorts Home: video portrait atau foto (id MediaStore sebagai teks). [key] unik selama sesi. */
sealed interface ShortsTabEntry {
    val key: String
    data class Video(val id: String, override val key: String) : ShortsTabEntry
    data class Photo(val id: String, override val key: String) : ShortsTabEntry
}

data class FeedConfig(
    val order: FeedOrder = FeedOrder.RANDOM,
    val shorts: Boolean = true,
    val music: Boolean = true,
    val shortsMusic: Boolean = true,
    val avoidDuplicates: Boolean = true,
    /** Community Post (foto) tampil; dapat dimatikan. */
    val community: Boolean = true,
    /** Foto dipilih acak; false = berurutan menurut tanggal terbaru. */
    val randomPhotos: Boolean = true
)

/**
 * Pembentuk feed tanpa akhir (murni). Kolam dibentuk SEKALI dari indeks id; entri dihasilkan per batch lewat [nextBatch] sehingga tidak ada
 * pemrosesan seluruh media sekaligus. Pengacakan MALAS: tiap pengambilan menukar satu elemen acak dari sisa kolam (O(1)), jadi membangun
 * kolam dan memulai siklus baru tidak mengacak seluruh koleksi (penting pada puluhan sampai ratusan ribu item). Video landscape dan
 * portrait tidak pernah tercampur; Shorts musik hanya dari lagu beralbum; rak Shorts carousel 3-10 video atau grid Home 4-8 video, rak musik 3-8 lagu. Dengan
 * [FeedConfig.avoidDuplicates] tiap id muncul sekali sampai kolamnya habis, lalu siklus dimulai lagi ([resets] naik) agar feed tidak berujung.
 * Item baru (hasil sinkronisasi inkremental) ditambahkan lewat [addVideos] tanpa membangun ulang kolam. Pola per batch tetap:
 * V V V S V V M V V T V V V C (bagian yang dimatikan/kosong dilewati).
 */
class FeedSource(
    landscape: List<FeedVideoCandidate>,
    portrait: List<FeedVideoCandidate>,
    songs: List<FeedSongCandidate>,
    private val config: FeedConfig = FeedConfig(),
    seed: Long = 0L,
    photos: List<String> = emptyList(),
    /** true = rak Shorts grid 2 kolom (Media Feed Home: 4/6/8 video); false = carousel Media Player seperti sebelumnya ([SHELF_MIN]..[SHELF_MAX]). */
    private val gridShorts: Boolean = false
) {
    private val random = Random(seed)

    /** Kolam id: [random] = urutan diacak malas mulai indeks [randomFrom]; selain itu urutan tetap (mis. terbaru dulu). */
    private class Pool(val ids: ArrayList<String>, val random: Boolean, var cursor: Int = 0, var randomFrom: Int = 0)

    private val pools: Map<String, Pool> = mapOf(
        POOL_LANDSCAPE to landscapePool(landscape),
        POOL_PORTRAIT to if (config.order == FeedOrder.NEWEST) Pool(ArrayList(portrait.sortedByDescending { it.dateAdded }.map { it.id }), false) else Pool(ArrayList(portrait.map { it.id }), true),
        POOL_MUSIC to Pool(ArrayList(songs.map { it.id }), true),
        POOL_SHORTS_MUSIC to Pool(ArrayList(songs.filter { it.hasAlbum }.map { it.id }), true),
        POOL_PHOTOS to Pool(ArrayList(photos), config.randomPhotos)
    )
    private var seq = 0

    /** Berapa kali kolam habis dan siklus dimulai lagi (untuk uji dan diagnostik). */
    var resets = 0
        private set

    private fun landscapePool(list: List<FeedVideoCandidate>): Pool = when (config.order) {
        FeedOrder.RANDOM -> Pool(ArrayList(list.map { it.id }), true)
        FeedOrder.NEWEST -> Pool(ArrayList(list.sortedByDescending { it.dateAdded }.map { it.id }), false)
        FeedOrder.MIXED -> {
            val newest = list.sortedByDescending { it.dateAdded }
            val head = newest.take(MIXED_NEWEST).map { it.id }.shuffled(random)
            Pool(ArrayList(head + newest.drop(MIXED_NEWEST).map { it.id }), true, randomFrom = head.size)
        }
    }

    /** Menambahkan video baru ke kolam (sinkronisasi inkremental): ikut dalam siklus berjalan tanpa membangun ulang atau mengacak ulang kolam. */
    fun addVideos(landscape: List<FeedVideoCandidate>, portrait: List<FeedVideoCandidate>) {
        add(POOL_LANDSCAPE, landscape.sortedByDescending { it.dateAdded }.map { it.id })
        add(POOL_PORTRAIT, portrait.sortedByDescending { it.dateAdded }.map { it.id })
    }

    private fun add(name: String, ids: List<String>) {
        val p = pools.getValue(name)
        if (ids.isEmpty()) return
        // Kolam berurutan: yang terbaru langsung berikutnya. Kolam acak: masuk ke sisa (belum terpakai) dan ikut teracak malas.
        if (p.random) p.ids.addAll(ids) else p.ids.addAll(p.cursor.coerceAtMost(p.ids.size), ids)
    }

    private fun pick(name: String): String? {
        val p = pools.getValue(name)
        if (p.ids.isEmpty()) return null
        if (!config.avoidDuplicates) return p.ids[random.nextInt(p.ids.size)]
        if (p.cursor >= p.ids.size) { p.cursor = 0; p.randomFrom = 0; resets++ }
        if (p.random && p.cursor >= p.randomFrom) {
            val j = p.cursor + random.nextInt(p.ids.size - p.cursor)
            val t = p.ids[p.cursor]; p.ids[p.cursor] = p.ids[j]; p.ids[j] = t
        }
        return p.ids[p.cursor++]
    }

    private fun shelf(name: String, size: Int, min: Int): List<String> {
        val pool = pools.getValue(name)
        val n = minOf(size, pool.ids.size)
        if (n < min) return emptyList()
        val out = LinkedHashSet<String>()
        var guard = 0
        while (out.size < n && guard++ < n * 4) pick(name)?.let { out += it }
        return out.toList()
    }

    /**
     * Rak Shorts: grid [SHORTS_COLUMNS] kolom x [SHORTS_MIN_ROWS]..[SHORTS_MAX_ROWS] baris (4-8 video), jumlah baris diundi per rak dengan seed sesi.
     * Jumlah tersimpan di entri, jadi tetap selama sesi (scroll tidak mengubahnya); refresh membentuk batch baru dengan undian baru.
     * Selalu kelipatan jumlah kolom agar grid tidak bolong; kurang dari [SHORTS_MIN] = tanpa rak.
     */
    private fun shortsShelf(): List<String> {
        val rows = SHORTS_MIN_ROWS + random.nextInt(SHORTS_MAX_ROWS - SHORTS_MIN_ROWS + 1)
        var n = minOf(rows * SHORTS_COLUMNS, pools.getValue(POOL_PORTRAIT).ids.size)
        n -= n % SHORTS_COLUMNS
        if (n < SHORTS_MIN) return emptyList()
        val ids = shelf(POOL_PORTRAIT, n, SHORTS_MIN)
        return ids.take(ids.size - ids.size % SHORTS_COLUMNS).takeIf { it.size >= SHORTS_MIN }.orEmpty()
    }

    /** Jumlah foto Community Post: acak [PHOTO_MIN]..[PHOTO_MAX] per post (tanpa duplikat); bila foto tersedia lebih sedikit, semuanya ditampilkan. */
    private fun photoCount(): Int = PHOTO_MIN + random.nextInt(PHOTO_MAX - PHOTO_MIN + 1)

    private fun nextKey(prefix: String, id: String? = null) = "$prefix:${id ?: ""}:${seq++}"

    /** Tab Shorts: seluruh video portrait sudah diambil (tanpa putaran ulang). */
    val shortsTabExhausted: Boolean get() = pools.getValue(POOL_PORTRAIT).let { it.cursor >= it.ids.size }

    /** Tab Gallery: seluruh foto sudah diambil (tanpa putaran ulang). */
    val galleryExhausted: Boolean get() = pools.getValue(POOL_PHOTOS).let { it.cursor >= it.ids.size }

    /** Mengambil satu id dari kolam tanpa putaran ulang (tab Shorts/Gallery tidak boleh berulang atau menggandakan item); null bila habis. */
    private fun takeOnce(name: String): String? {
        val p = pools.getValue(name)
        if (p.cursor >= p.ids.size) return null
        if (p.random && p.cursor >= p.randomFrom) {
            val j = p.cursor + random.nextInt(p.ids.size - p.cursor)
            val t = p.ids[p.cursor]; p.ids[p.cursor] = p.ids[j]; p.ids[j] = t
        }
        return p.ids[p.cursor++]
    }

    /**
     * Batch tab Shorts: HANYA video portrait, maksimal [size] per batch, tanpa batas jumlah total dan tanpa putaran ulang: setiap id muncul tepat sekali
     * sampai kolam habis, lalu batch kosong ([shortsTabExhausted]). Sengaja terpisah dari [nextBatch] (rak Shorts Beranda 4/6/8 video) dan dipakai instance
     * [FeedSource] tersendiri, jadi kursor kolam tidak dibagi dengan Beranda atau Gallery. Video baru dari sinkronisasi inkremental ([addVideos]) ikut sebagai sisa.
     */
    fun nextShortsTabBatch(size: Int): List<ShortsTabEntry> {
        val out = ArrayList<ShortsTabEntry>()
        while (out.size < size) { val id = takeOnce(POOL_PORTRAIT) ?: break; out += ShortsTabEntry.Video(id, nextKey("tv", id)) }
        return out
    }

    /**
     * Batch tab Gallery: HANYA foto, urutan acak yang stabil (diacak malas sekali per foto saat diambil; urutan yang sudah diambil tidak berubah saat scroll atau
     * recomposition) kecuali konfigurasi memilih berurutan; tanpa putaran ulang dan tanpa duplikat ([galleryExhausted] bila habis).
     */
    fun nextGalleryBatch(size: Int): List<ShortsTabEntry> {
        val out = ArrayList<ShortsTabEntry>()
        while (out.size < size) { val id = takeOnce(POOL_PHOTOS) ?: break; out += ShortsTabEntry.Photo(id, nextKey("tp", id)) }
        return out
    }

    fun nextBatch(): List<FeedEntry> {
        val out = ArrayList<FeedEntry>()
        for (slot in PATTERN) {
            when (slot) {
                'V' -> pick(POOL_LANDSCAPE)?.let { out += FeedEntry.Landscape(it, nextKey("v", it)) }
                'S' -> if (config.shorts) (if (gridShorts) shortsShelf() else shelf(POOL_PORTRAIT, SHELF_MAX, SHELF_MIN)).takeIf { it.isNotEmpty() }?.let { out += FeedEntry.ShortsShelf(it, nextKey("shorts")) }
                'M' -> if (config.music) pick(POOL_MUSIC)?.let { out += FeedEntry.Music(it, nextKey("m", it)) }
                'T' -> if (config.music && config.shortsMusic) shelf(POOL_SHORTS_MUSIC, MUSIC_SHELF_MAX, MUSIC_SHELF_MIN).takeIf { it.isNotEmpty() }?.let { out += FeedEntry.MusicShelf(it, nextKey("mshelf")) }
                'C' -> if (config.community) shelf(POOL_PHOTOS, photoCount(), 1).takeIf { it.isNotEmpty() }?.let { out += FeedEntry.Community(it, nextKey("post")) }
            }
        }
        return out
    }

    companion object {
        /** Rak Shorts carousel (Media Feed Media Player): 3-10 video, nilai lama. */
        const val SHELF_MAX = 10
        const val SHELF_MIN = 3
        /** Rak Shorts grid (Media Feed Home): 2 kolom x 2-4 baris = 4-8 video. */
        const val SHORTS_COLUMNS = 2
        const val SHORTS_MIN_ROWS = 2
        const val SHORTS_MAX_ROWS = 4
        const val SHORTS_MIN = SHORTS_COLUMNS * SHORTS_MIN_ROWS
        /** Rak musik: tetap seperti sebelumnya (3-8 lagu), terpisah dari konfigurasi Shorts. */
        const val MUSIC_SHELF_MIN = 3
        const val MUSIC_SHELF_MAX = 8
        const val MIXED_NEWEST = 12
        /** Community Post: 3-20 foto acak per post. */
        const val PHOTO_MIN = 3
        const val PHOTO_MAX = 20
        private const val POOL_LANDSCAPE = "l"
        private const val POOL_PORTRAIT = "p"
        private const val POOL_MUSIC = "m"
        private const val POOL_SHORTS_MUSIC = "s"
        private const val POOL_PHOTOS = "f"
        private const val PATTERN = "VVVSVVMVVTVVVC"
    }
}
