package com.localify.app.domain.home

import kotlin.random.Random

/** Satu slot rekomendasi di header Home. [key] unik lintas lagu dan video. */
sealed interface FeaturedCandidate {
    val key: String

    data class Song(val id: String, val artworkPath: String?, val isMissing: Boolean) : FeaturedCandidate {
        override val key get() = "s:$id"
    }

    data class Video(val id: String, val isMissing: Boolean, val playable: Boolean, val durationMs: Long = 0L) : FeaturedCandidate {
        override val key get() = "v:$id"
        val isLong: Boolean get() = durationMs > FeaturedPicker.LONG_VIDEO_MS
    }
}

/**
 * Memilih rekomendasi header Home (murni, mudah diuji).
 * Aturan: lagu WAJIB punya sampul (foto) dan tidak hilang; video tersedia, dapat diputar, dan thumbnail-nya tidak kosong hitam (disaring sebelum masuk pool); sedikitnya 3 video dan 1 lagu.
 */
object FeaturedPicker {
    const val COUNT = 5
    const val MIN_VIDEOS = 3
    const val MIN_SONGS = 1

    /** Video "panjang" = lebih dari 5 menit; sedikitnya [MIN_LONG_VIDEOS] harus ada di rekomendasi (bila ada yang tersedia). */
    const val LONG_VIDEO_MS = 5L * 60_000L
    const val MIN_LONG_VIDEOS = 1

    fun eligible(c: FeaturedCandidate): Boolean = when (c) {
        is FeaturedCandidate.Song -> !c.isMissing && !c.artworkPath.isNullOrEmpty()
        is FeaturedCandidate.Video -> !c.isMissing && c.playable
    }

    /** [count] item: sedikitnya [minVideos] video dan [minSongs] lagu (bila tersedia cukup); urutan akhir diacak. */
    fun pick(
        pool: List<FeaturedCandidate>, random: Random, count: Int = COUNT,
        minVideos: Int = MIN_VIDEOS, minSongs: Int = MIN_SONGS, shuffleFirst: Boolean = true,
        minLongVideos: Int = MIN_LONG_VIDEOS
    ): List<FeaturedCandidate> {
        val unique = pool.filter(::eligible).distinctBy { it.key }
        val all = if (shuffleFirst) unique.shuffled(random) else unique
        val allVideos = all.filterIsInstance<FeaturedCandidate.Video>()
        val longPick = allVideos.filter { it.isLong }.take(minLongVideos)
        val videos = (longPick + allVideos.filter { it !in longPick }).take(maxOf(minVideos, longPick.size))
        val songs = all.filterIsInstance<FeaturedCandidate.Song>().take(minSongs)
        val chosen = (videos + songs).take(count)
        val rest = all.filter { it !in chosen }.take(count - chosen.size)
        return (chosen + rest).shuffled(random)
    }


    /**
     * Seperti [pick] tetapi menghormati masa istirahat: item yang sedang istirahat ([FeaturedHistory.isResting]) dilewati.
     * Bila sisanya tidak cukup (jumlah, minimal video atau lagu), kekurangan diisi dari item istirahat yang paling cepat selesai.
     */
    fun pickRespectingRest(
        pool: List<FeaturedCandidate>, history: FeaturedHistory, now: Long, random: Random,
        count: Int = COUNT, minVideos: Int = MIN_VIDEOS, minSongs: Int = MIN_SONGS, minLongVideos: Int = MIN_LONG_VIDEOS
    ): List<FeaturedCandidate> {
        val eligible = pool.filter(::eligible).distinctBy { it.key }
        val (resting, ready) = eligible.partition { history.isResting(it.key, now) }
        // Yang belum pernah atau paling jarang tampil didahulukan (acak di antara yang setara) supaya ragamnya meluas.
        val byFreshness = ready.shuffled(random).sortedBy { history.entries[it.key]?.shows ?: 0 }
        val chosen = pick(byFreshness, random, count, minVideos, minSongs, shuffleFirst = false, minLongVideos = minLongVideos).toMutableList()
        if (resting.isEmpty()) return chosen
        val byEnd = resting.sortedBy { history.restUntil(it.key) }
        val wantVideos = minOf(minVideos, eligible.count { it is FeaturedCandidate.Video })
        val wantSongs = minOf(minSongs, eligible.count { it is FeaturedCandidate.Song })
        val wantLongs = minOf(minLongVideos, eligible.count { it is FeaturedCandidate.Video && it.isLong })
        // Syarat minimum (video panjang, video, lagu) menang atas masa istirahat: kekurangan diisi dari item istirahat yang paling cepat
        // selesai; bila antrean sudah penuh, item yang tidak dibutuhkan ditukar.
        repeat(count * 3) {
            val videos = chosen.count { it is FeaturedCandidate.Video }
            val songs = chosen.count { it is FeaturedCandidate.Song }
            val longs = chosen.count { it is FeaturedCandidate.Video && it.isLong }
            val cand = when {
                longs < wantLongs -> byEnd.firstOrNull { it is FeaturedCandidate.Video && it.isLong && it !in chosen }
                videos < wantVideos -> byEnd.firstOrNull { it is FeaturedCandidate.Video && it !in chosen }
                songs < wantSongs -> byEnd.firstOrNull { it is FeaturedCandidate.Song && it !in chosen }
                chosen.size < count -> byEnd.firstOrNull { it !in chosen }
                else -> null
            } ?: return@repeat
            if (chosen.size < count) { chosen += cand; return@repeat }
            val victim = when (cand) {
                is FeaturedCandidate.Video -> chosen.lastOrNull { it is FeaturedCandidate.Song && songs > wantSongs }
                    ?: chosen.lastOrNull { it is FeaturedCandidate.Video && !it.isLong && (cand.isLong || videos > wantVideos) }
                is FeaturedCandidate.Song -> chosen.lastOrNull { it is FeaturedCandidate.Video && !it.isLong && videos > wantVideos }
            } ?: return@repeat
            chosen[chosen.indexOf(victim)] = cand
        }
        return chosen.shuffled(random)
    }
}

/**
 * Menjaga pilihan tetap sama selama aplikasi terbuka (tidak berubah saat pindah tab atau layar diputar) dan baru diacak
 * pada pembukaan berikutnya atau saat [FeaturedRefresh] memutuskan segar-ulang ([invalidate]). Bila pilihan lama sudah tidak layak,
 * dipilih ulang. Item dicatat ke riwayat HANYA setelah benar-benar terlihat ([markShown]); hasilnya diambil lewat
 * [takePendingHistory] untuk disimpan.
 */
object FeaturedSession {
    private var keys: List<String> = emptyList()
    private val counted = HashSet<String>()
    private var pending: FeaturedHistory? = null

    @Synchronized
    fun reset() { keys = emptyList(); counted.clear(); pending = null }

    /** Memaksa pemilihan baru pada [resolve] berikutnya; tiap pilihan baru boleh dihitung lagi saat terlihat. */
    @Synchronized
    fun invalidate() { keys = emptyList(); counted.clear() }

    @Synchronized
    fun takePendingHistory(): FeaturedHistory? = pending.also { pending = null }

    /**
     * Mencatat satu tampil untuk [key] bila item itu bagian dari pilihan sekarang dan belum dihitung pada pilihan ini.
     * Dipanggil setelah slide benar-benar terlihat (bukan saat terpilih), dan aman dipanggil berulang (recomposition): hanya sekali per item.
     * Mengembalikan true bila ada catatan baru yang menunggu [takePendingHistory].
     */
    @Synchronized
    fun markShown(
        key: String, history: FeaturedHistory, now: Long = System.currentTimeMillis(),
        restMs: Long = FeaturedHistory.REST_MS, showMin: Int = 3, showMax: Int = 5
    ): Boolean {
        if (key !in keys || !counted.add(key)) return false
        pending = (pending ?: history).recordShown(listOf(key), now, restMs, showMin, showMax)
        return true
    }

    @Synchronized
    fun resolve(
        pool: List<FeaturedCandidate>, random: Random = Random.Default,
        history: FeaturedHistory = FeaturedHistory(), now: Long = System.currentTimeMillis(),
        count: Int = FeaturedPicker.COUNT, minVideos: Int = FeaturedPicker.MIN_VIDEOS, minSongs: Int = FeaturedPicker.MIN_SONGS
    ): List<FeaturedCandidate> {
        val byKey = pool.filter(FeaturedPicker::eligible).associateBy { it.key }
        val kept = keys.mapNotNull { byKey[it] }
        val videosAvailable = byKey.values.count { it is FeaturedCandidate.Video }
        val enoughVideos = kept.count { it is FeaturedCandidate.Video } >= minOf(minVideos, videosAvailable)
        val songsAvailable = byKey.values.count { it is FeaturedCandidate.Song }
        val enoughSongs = kept.count { it is FeaturedCandidate.Song } >= minOf(minSongs, songsAvailable)
        val longAvailable = byKey.values.count { it is FeaturedCandidate.Video && it.isLong }
        val enoughLong = kept.count { it is FeaturedCandidate.Video && it.isLong } >= minOf(FeaturedPicker.MIN_LONG_VIDEOS, longAvailable)
        // Jumlah harus pas dengan jumlah slot sekarang: slot ditambah -> pilih ulang; slot dikurangi -> pilih ulang (tidak menyisakan slide berlebih).
        val fullEnough = kept.size == minOf(count, byKey.size)
        if (keys.isNotEmpty() && kept.size == keys.size && enoughVideos && enoughSongs && enoughLong && fullEnough) return kept
        val fresh = FeaturedPicker.pickRespectingRest(pool, history, now, random, count, minVideos, minSongs)
        keys = fresh.map { it.key }
        return fresh
    }
}

/**
 * Segar-ulang rekomendasi saat aplikasi kembali dari latar. Hanya bila sudah berada di latar sedikitnya [refreshAfterMs]
 * (minimize sebentar tidak mengacak ulang); 0 = tidak pernah (hanya saat aplikasi dibuka ulang dari nol). Diamati HomeScreen lewat [epoch].
 */
object FeaturedRefresh {
    private val _epoch = kotlinx.coroutines.flow.MutableStateFlow(0)
    val epoch: kotlinx.coroutines.flow.StateFlow<Int> = _epoch

    /** Waktu (jam monotonik, ms) aplikasi masuk latar; < 0 = belum pernah berhenti. */
    @Volatile private var stoppedAt = -1L

    /** Ambang segar-ulang; diisi dari pengaturan (default 30 menit). */
    @Volatile var refreshAfterMs: Long = DEFAULT_REFRESH_AFTER_MS

    /** Aplikasi baru masuk latar pada [nowMs]. */
    fun onAppStopped(nowMs: Long) { stoppedAt = nowMs }

    /** Aplikasi tampil lagi pada [nowMs]: pilihan diganti hanya bila lama di latar mencapai ambang. */
    fun onAppStarted(nowMs: Long) {
        val at = stoppedAt
        if (at < 0) return
        stoppedAt = -1L
        if (refreshAfterMs <= 0L || nowMs - at < refreshAfterMs) return
        FeaturedSession.invalidate()
        _epoch.value = _epoch.value + 1
    }

    const val DEFAULT_REFRESH_AFTER_MS = 30L * 60_000L
}
