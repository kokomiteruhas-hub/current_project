package com.localify.app.feature.feed

import com.localify.app.data.theme.userMessage
import androidx.compose.foundation.lazy.LazyListState
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localify.app.domain.feed.FeedConfig
import com.localify.app.domain.feed.FeedEntry
import com.localify.app.domain.feed.FeedSource
import com.localify.app.domain.home.FeaturedFolderRules
import com.localify.app.domain.model.Track
import com.localify.app.domain.repository.LibraryRepository
import com.localify.app.domain.repository.PlaybackController
import com.localify.app.domain.repository.SettingsRepository
import com.localify.app.domain.repository.VideoItem
import com.localify.app.domain.repository.VideoRepository
import com.localify.app.domain.video.VideoMediaIds
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** Jenis tab media Home Media Feed selain Beranda: [SHORTS] hanya video portrait, [GALLERY] hanya foto. */
enum class TabKind { SHORTS, GALLERY }

/** Entri feed yang sudah berisi data tampil (diambil per batch lewat id, bukan seluruh library). */
sealed interface FeedUi {
    val key: String
    data class Landscape(val video: VideoItem, override val key: String) : FeedUi
    data class Shorts(val items: List<VideoItem>, override val key: String) : FeedUi
    data class Music(val track: Track, override val key: String) : FeedUi
    data class MusicShelf(val tracks: List<Track>, override val key: String) : FeedUi
    data class Community(val uris: List<android.net.Uri>, override val key: String) : FeedUi
    /** Tab Shorts Home: video portrait (kartu grid 2 kolom). */
    data class TabVideo(val video: VideoItem, override val key: String) : FeedUi
    /** Tab Shorts Home: foto (portrait atau landscape); [aspect] = lebar/tinggi asli (sudah dikoreksi orientasi EXIF) agar kartu tidak memotong komposisi. */
    data class TabPhoto(val uri: android.net.Uri, val aspect: Float, override val key: String) : FeedUi
}

/**
 * Pemilik state Media Feed selama proses hidup (ViewModel tingkat Activity): daftar entri yang sudah dimuat, posisi scroll feed dan carousel
 * tetap ada saat Now Playing ditutup-dibuka atau saat masuk/keluar layar penuh Shorts. Feed disusun HANYA setelah pertama kali dibuka
 * ([onOpened]); indeks ringan dibaca sekali, entri dibentuk per batch ([loadMore]) oleh [FeedSource].
 */
@HiltViewModel
class MediaFeedViewModel @Inject constructor(
    private val videos: VideoRepository,
    private val library: LibraryRepository,
    private val settings: SettingsRepository,
    private val playback: PlaybackController,
    private val photos: com.localify.app.data.feed.FeedPhotoSource,
    private val folderRules: com.localify.app.domain.repository.FolderRuleRepository,
    private val wallpaperStore: com.localify.app.data.theme.WallpaperStore
) : ViewModel() {
    /** Gallery -> Theme Studio: foto lewat jalur impor wallpaper yang sama (salinan WebP + thumbnail di penyimpanan app; foto asli tidak diubah). */
    fun useAsThemeWallpaper(uri: android.net.Uri, onResult: (message: String, success: Boolean) -> Unit) {
        viewModelScope.launch { val r = wallpaperStore.import(uri); onResult(r.userMessage(), r is com.localify.app.data.theme.WallpaperImportResult.Success) }
    }

    /** true bila Community Post aktif tetapi izin baca foto belum ada; UI menampilkan kartu izin. */
    private val _needsPhotoPermission = MutableStateFlow(false)
    val needsPhotoPermission: StateFlow<Boolean> = _needsPhotoPermission.asStateFlow()

    /** Izin foto baru diberikan (atau dicabut): susun ulang feed agar foto ikut/tidak ikut. */
    fun onPhotoPermissionChanged() { if (started) rebuild() }

    private val _entries = MutableStateFlow<List<FeedUi>>(emptyList())
    val entries: StateFlow<List<FeedUi>> = _entries.asStateFlow()
    /** true selama refresh (landscape dipilih) berlangsung; dipakai indikator pemuatan tipis. Berhenti begitu daftar baru dipasang. */
    /** Naik tiap daftar diganti oleh refresh; UI memakainya untuk transisi konten baru (fade + geser) dalam frame yang sama dengan penggantian. */
    private val _refreshEpoch = MutableStateFlow(0)
    val refreshEpoch: StateFlow<Int> = _refreshEpoch.asStateFlow()
    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()
    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    val listState = LazyListState()
    /** Posisi scroll tab Shorts Home (grid); dimiliki instance ViewModel tab Shorts, jadi tidak bercampur dengan [listState] Beranda. */
    val gridState = androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState()
    private val shelfStates = HashMap<String, LazyListState>()
    fun shelfState(key: String): LazyListState = shelfStates.getOrPut(key) { LazyListState() }

    /**
     * Entry point instance ini. Media Feed Home memakai INSTANCE TERPISAH dari kelas ini (kunci [HOME_KEY] pada ViewModelStore Activity), jadi daftar entri,
     * refresh, muat lanjut, posisi scroll, dan rak tidak bercampur dengan Media Feed Media Player; mesin ([FeedSource]), sumber media, dan playback tetap sama.
     * Home: rak Shorts grid 2 kolom (4/6/8 video). Dipanggil sebelum [onOpened].
     */
    var homeMode = false
        private set
    fun useHomeMode() { homeMode = true }

    /**
     * Instance tab Shorts Home (kunci [SHORTS_TAB_KEY]): hanya video portrait dan foto, grid 2 kolom, dimuat bertahap sampai habis (tanpa batas 4/6/8, tanpa
     * putaran ulang). Memakai mesin [FeedSource] yang sama (instance tersendiri) dan sumber media/playback yang sama; daftar, refresh, dan posisi terpisah dari Beranda.
     */
    var tabKind: TabKind? = null
        private set
    /** true untuk instance tab Shorts dan Gallery (bukan Beranda/Media Player). */
    val shortsTab: Boolean get() = tabKind != null
    fun useShortsTabMode() { tabKind = TabKind.SHORTS; homeMode = true }
    fun useGalleryTabMode() { tabKind = TabKind.GALLERY; homeMode = true }
    private val _tabExhausted = MutableStateFlow(false)
    /** true bila seluruh video portrait dan foto sudah dimuat; scroll berakhir normal. */
    val tabExhausted: StateFlow<Boolean> = _tabExhausted.asStateFlow()
    private var tabPortrait: List<com.localify.app.domain.feed.FeedVideoCandidate> = emptyList()
    /** Id SEMUA video portrait (Shorts) yang memenuhi syarat feed Beranda; sumber antrean acak saat Shorts dibuka dari rak Beranda. */
    private var portraitIds: List<String> = emptyList()
    private var tabPhotoIds: List<String> = emptyList()
    private val tabPhotoAspect = HashMap<Long, Float>()


    private var source: FeedSource? = null
    companion object { const val HOME_KEY = "home-media-feed"; const val SHORTS_TAB_KEY = "home-media-feed-shorts-tab"; const val GALLERY_TAB_KEY = "home-media-feed-gallery-tab"; private const val TAB_BATCH = 24; private const val WARM_THUMBNAILS = 4; private const val WARM_TIMEOUT_MS = 500L; private const val QUEUE_BEFORE = 20; private const val QUEUE_AFTER = 100; private const val RANDOM_SHORTS_MAX = 20 }
    private val DEFAULT_PHOTO_ASPECT = 3f / 4f
    private val MIN_PHOTO_ASPECT = 0.5f
    private val MAX_PHOTO_ASPECT = 2f
    private var lastCount = -1
    private var lastMaxAdded = 0L
    private var started = false
    private var blocked: Set<String> = emptySet()
    /** Aturan izin folder FOTO (cakupan IMAGE, terpisah dari izin audio/video); perubahan menyusun ulang feed tanpa pemindaian ulang apa pun. */
    private var photoRules: List<com.localify.app.domain.scanner.FolderRule> = emptyList()

    /** Video landscape yang sudah dimuat, unik menurut id dan berurutan seperti tampil; menjadi antrean saat salah satunya dipilih. */
    private val landscapeQueue = ArrayList<String>()
    private val landscapeSet = HashSet<String>()
    private var feedQueueMediaIds: Set<String> = emptySet()

    /** Pengaturan Media Feed terkini. Perubahan yang memengaruhi ISI feed (konfigurasi komposer) menyusun ulang feed; sisanya hanya tampilan. */
    private val _feedSettings = MutableStateFlow(com.localify.app.domain.feed.MediaFeedSettings())
    val feedSettings: StateFlow<com.localify.app.domain.feed.MediaFeedSettings> = _feedSettings.asStateFlow()

    init {
        viewModelScope.launch {
            settings.observeMediaFeed().collect { s ->
                val contentChanged = s.config != _feedSettings.value.config
                _feedSettings.value = s
                if (started && contentChanged) rebuild()
            }
        }
        viewModelScope.launch {
            folderRules.observeRules().map { l -> l.map { it.rule }.filter { it.scope == com.localify.app.domain.scanner.RuleScope.IMAGE } }.distinctUntilChanged().collect { r ->
                val changed = r != photoRules
                photoRules = r
                if (started && changed) rebuild()
            }
        }
        viewModelScope.launch {
            settings.observeFeaturedBlockedFolders().collect { b ->
                val changed = b != blocked
                blocked = b
                if (started && changed) rebuild()
            }
        }
    }

    /** Dipanggil saat feed pertama kali terbuka; menyusun feed sekali. */
    fun onOpened() {
        if (!started) { started = true; rebuild() } else refreshIncremental()
    }

    /** Memeriksa penanda indeks (query agregat); bila ada video baru, hanya yang baru ditambahkan ke kolam. Hapus/tidak tersedia disaring saat data dimuat. */
    private fun refreshIncremental() {
        viewModelScope.launch(Dispatchers.IO) {
            val src = source ?: return@launch
            val st = videos.feedStamp()
            if (st.first == lastCount && st.second == lastMaxAdded) return@launch
            val added = com.localify.app.domain.feed.FeedFolderFilter.videos(videos.feedIndexSince(lastMaxAdded), blocked)
            if (tabKind == TabKind.GALLERY) return@launch // Gallery hanya foto: video baru tidak relevan
            if (shortsTab) tabPortrait = tabPortrait + added.filter { it.isPortrait } else portraitIds = portraitIds + added.filter { it.isPortrait }.map { it.id }
            synchronized(src) { src.addVideos(if (shortsTab) emptyList() else added.filter { !it.isPortrait }, added.filter { it.isPortrait }) }
            if (shortsTab) _tabExhausted.value = false
            lastCount = st.first; lastMaxAdded = st.second
        }
    }

    /** Susun ulang terakhir; yang baru membatalkan yang lama sehingga pembacaan indeks tidak berjalan bersamaan (puncak heap ganda). */
    private var rebuildJob: Job? = null

    private fun rebuild() {
        rebuildJob?.cancel()
        val job = viewModelScope.launch(Dispatchers.IO) {
            val self = kotlin.coroutines.coroutineContext[Job]
            try { rebuildBody() } finally { if (rebuildJob === self) _loading.value = false }
        }
        rebuildJob = job
    }

    private suspend fun rebuildBody() {
        run {
            _loading.value = true
            _feedSettings.value = settings.observeMediaFeed().first() // konfigurasi terbaru dipakai sejak pembentukan pertama (tanpa susun ulang ganda)
            val allowedBlocked = blocked
            val stamp = videos.feedStamp()
            val vIdx = if (tabKind == TabKind.GALLERY) emptyList() else if (allowedBlocked.isEmpty()) videos.feedIndexLite() else com.localify.app.domain.feed.FeedFolderFilter.videos(videos.feedIndex(), allowedBlocked)
            lastCount = stamp.first; lastMaxAdded = stamp.second
            val sIdx = if (shortsTab) emptyList() else library.feedMusicIndex().filter { FeaturedFolderRules.isSongAllowed(allowedBlocked, it.folderId) }
            val granted = photos.hasPermission()
            _needsPhotoPermission.value = !granted
            val pRules = photoRules
            val pIdx = if (granted && tabKind != TabKind.SHORTS) photos.index().filter { FeaturedFolderRules.isVideoAllowed(allowedBlocked, it.volume, it.relativePath) && !com.localify.app.domain.scanner.FolderRuleMatcher.isExcludedForScope(pRules, it.volume, it.relativePath, com.localify.app.domain.scanner.RuleScope.IMAGE) } else emptyList()
            kotlinx.coroutines.currentCoroutineContext().ensureActive() // dibatalkan oleh susun ulang yang lebih baru: jangan memasang hasil lama
            if (shortsTab) {
                tabPortrait = if (tabKind == TabKind.SHORTS) vIdx.filter { it.isPortrait } else emptyList()
                tabPhotoIds = if (tabKind == TabKind.GALLERY) pIdx.map { it.id.toString() } else emptyList()
                tabPhotoAspect.clear()
                pIdx.forEach { if (it.width > 0 && it.height > 0) tabPhotoAspect[it.id] = it.width.toFloat() / it.height }
                source = tabSource(System.nanoTime())
                _tabExhausted.value = false
            } else {
                portraitIds = vIdx.filter { it.isPortrait }.map { it.id }
                source = FeedSource(vIdx.filter { !it.isPortrait }, vIdx.filter { it.isPortrait }, sIdx, _feedSettings.value.config, seed = System.nanoTime(), photos = pIdx.map { it.id.toString() }, gridShorts = homeMode)
            }
            lastLoadedAt = 0L
            _entries.value = emptyList(); landscapeQueue.clear(); landscapeSet.clear(); shelfStates.clear()
            _loading.value = false
            loadMore()
        }
    }

    /** Satu penulis daftar entri pada satu waktu: loadMore dan refresh tidak saling menimpa. */
    private val listMutex = kotlinx.coroutines.sync.Mutex()
    private var refreshJob: Job? = null

    /** Mengubah satu batch id menjadi data tampil (query per id lewat indeks PK, bukan seluruh library). */
    private suspend fun resolve(batch: List<FeedEntry>): List<FeedUi> {
        val videoIds = batch.flatMap { e -> when (e) { is FeedEntry.Landscape -> listOf(e.id); is FeedEntry.ShortsShelf -> e.ids; else -> emptyList() } }
        val songIds = batch.flatMap { e -> when (e) { is FeedEntry.Music -> listOf(e.id); is FeedEntry.MusicShelf -> e.ids; else -> emptyList() } }
        val vById = videos.videoItems(videoIds).filter { !it.isMissing && it.playable }.associateBy { it.id }
        val tById = library.tracksByIds(songIds).associateBy { it.id }
        return batch.mapNotNull { e ->
            when (e) {
                is FeedEntry.Landscape -> vById[e.id]?.let { FeedUi.Landscape(it, e.key) }
                is FeedEntry.ShortsShelf -> e.ids.mapNotNull { vById[it] }.let { l -> if (homeMode) l.take(l.size - l.size % FeedSource.SHORTS_COLUMNS) else l }.takeIf { it.size >= (if (homeMode) FeedSource.SHORTS_MIN else FeedSource.SHELF_MIN) }?.let { FeedUi.Shorts(it, e.key) } // grid Home: video hilang tetap kelipatan kolom
                is FeedEntry.Music -> tById[e.id]?.let { FeedUi.Music(it, e.key) }
                is FeedEntry.MusicShelf -> e.ids.mapNotNull { tById[it] }.takeIf { it.size >= FeedSource.MUSIC_SHELF_MIN }?.let { FeedUi.MusicShelf(it, e.key) }
                is FeedEntry.Community -> FeedUi.Community(e.ids.mapNotNull { it.toLongOrNull() }.map { photos.uriOf(it) }, e.key)
            }
        }
    }

    /** Sumber tab: Shorts = hanya kolam portrait; Gallery = hanya foto, SELALU acak (pengaturan "foto acak" milik Beranda tidak berlaku). */
    private fun tabSource(seed: Long): FeedSource =
        FeedSource(emptyList(), tabPortrait, emptyList(), _feedSettings.value.config.copy(randomPhotos = true), seed = seed, photos = tabPhotoIds)

    private fun nextTabBatch(src: FeedSource): List<com.localify.app.domain.feed.ShortsTabEntry> =
        synchronized(src) { if (tabKind == TabKind.GALLERY) src.nextGalleryBatch(TAB_BATCH) else src.nextShortsTabBatch(TAB_BATCH) }

    private fun tabDone(src: FeedSource): Boolean = synchronized(src) { if (tabKind == TabKind.GALLERY) src.galleryExhausted else src.shortsTabExhausted }

    /** Entri tab Shorts menjadi data tampil: video yang hilang/tak dapat diputar dilewati, foto memakai rasio aslinya. */
    private suspend fun resolveTab(batch: List<com.localify.app.domain.feed.ShortsTabEntry>): List<FeedUi> {
        val vById = videos.videoItems(batch.mapNotNull { (it as? com.localify.app.domain.feed.ShortsTabEntry.Video)?.id }).filter { !it.isMissing && it.playable }.associateBy { it.id }
        return batch.mapNotNull { e ->
            when (e) {
                is com.localify.app.domain.feed.ShortsTabEntry.Video -> vById[e.id]?.let { FeedUi.TabVideo(it, e.key) }
                is com.localify.app.domain.feed.ShortsTabEntry.Photo -> e.id.toLongOrNull()?.let { id ->
                    FeedUi.TabPhoto(photos.uriOf(id), (tabPhotoAspect[id] ?: DEFAULT_PHOTO_ASPECT).coerceIn(MIN_PHOTO_ASPECT, MAX_PHOTO_ASPECT), e.key)
                }
            }
        }
    }

    /** Batch berikutnya tab Shorts; berlanjut sampai ada yang tampil atau kolam habis (batch yang seluruhnya terfilter tidak memutus pemuatan). */
    private fun loadMoreTab() {
        val src = source ?: return
        if (_loading.value || _tabExhausted.value) return
        _loading.value = true
        viewModelScope.launch(Dispatchers.IO) {
            try {
                listMutex.withLock {
                    var added = 0
                    while (added == 0) {
                        val batch = nextTabBatch(src)
                        if (batch.isEmpty()) { _tabExhausted.value = true; break }
                        val ui = resolveTab(batch)
                        if (source !== src) return@withLock // disusun ulang selama memuat: hasil lama dibuang
                        _entries.value = _entries.value + ui
                        if (ui.isNotEmpty() && lastLoadedAt == 0L) lastLoadedAt = android.os.SystemClock.elapsedRealtime()
                        added = ui.size
                        if (tabDone(src)) _tabExhausted.value = true
                    }
                }
            } finally { _loading.value = false }
        }
    }

    /** Refresh tab Shorts: urutan acak baru dari kolam yang sama (tanpa pemindaian), tanpa menyentuh Beranda; daftar dan lompat ke atas dipasang dalam satu pembaruan. */
    private fun refreshTab(): Job? {
        if (source == null) return null
        refreshJob?.takeIf { it.isActive }?.let { return it }
        _refreshing.value = true
        val job = viewModelScope.launch(Dispatchers.IO) {
            try {
                listMutex.withLock {
                    val fresh = tabSource(System.nanoTime())
                    var ui: List<FeedUi> = emptyList()
                    while (ui.isEmpty()) {
                        val batch = nextTabBatch(fresh)
                        if (batch.isEmpty()) break
                        ui = resolveTab(batch)
                    }
                    kotlinx.coroutines.withContext(Dispatchers.Main) {
                        source = fresh
                        _tabExhausted.value = tabDone(fresh)
                        gridState.requestScrollToItem(0)
                        _refreshEpoch.value += 1
                        _entries.value = ui
                        if (ui.isNotEmpty()) lastLoadedAt = android.os.SystemClock.elapsedRealtime()
                    }
                }
            } finally { _refreshing.value = false }
        }
        refreshJob = job
        return job
    }

    /** Antrean Shorts layar penuh untuk video [startId] dari tab Shorts: jendela di sekitarnya dari video yang sudah dimuat (urutan tampil), bukan seluruhnya. */
    fun tabShortsQueue(startId: String): List<String> {
        val ids = _entries.value.mapNotNull { (it as? FeedUi.TabVideo)?.video?.id }
        val i = ids.indexOf(startId)
        if (i < 0) return listOf(startId)
        return ids.subList((i - QUEUE_BEFORE).coerceAtLeast(0), (i + QUEUE_AFTER + 1).coerceAtMost(ids.size))
    }

    /**
     * Antrean Shorts layar penuh dari rak Shorts Beranda: video yang diketuk lebih dulu, sesudahnya Shorts ACAK dari seluruh video portrait (bukan isi rak yang sedang tampil);
     * diacak ulang tiap dibuka. Dibatasi [RANDOM_SHORTS_MAX] agar antrean pemutar tidak tumbuh tanpa batas.
     */
    fun randomShortsQueue(startId: String): List<String> =
        listOf(startId) + portraitIds.filter { it != startId }.shuffled().take(RANDOM_SHORTS_MAX)

    /** Foto yang sudah dimuat di tab Shorts, berurutan seperti tampil (untuk penampil foto). */
    fun tabPhotoUris(): List<android.net.Uri> = _entries.value.mapNotNull { (it as? FeedUi.TabPhoto)?.uri }

    fun loadMore() {
        if (shortsTab) { loadMoreTab(); return }
        val src = source ?: return
        if (_loading.value) return
        _loading.value = true
        viewModelScope.launch(Dispatchers.IO) {
            try {
                listMutex.withLock {
                    val ui = resolve(synchronized(src) { src.nextBatch() })
                    val newVideos = ui.filterIsInstance<FeedUi.Landscape>().map { it.video.id }.filter { landscapeSet.add(it) }
                    landscapeQueue += newVideos
                    _entries.value = _entries.value + ui
                    if (ui.isNotEmpty() && lastLoadedAt == 0L) lastLoadedAt = android.os.SystemClock.elapsedRealtime() // muat pertama/susun ulang berhasil
                    // Video baru dimuat saat antrean berjalan berasal dari feed: tambahkan ke AKHIR antrean (urutan dan posisi aktif tetap; tanpa duplikat id).
                    if (newVideos.isNotEmpty() && feedQueueActive()) appendToPlayerQueue(newVideos)
                }
            } finally { _loading.value = false }
        }
    }

    /** MediaController hanya boleh dipakai di thread utama (batch dimuat di IO). */
    private suspend fun appendToPlayerQueue(newVideos: List<String>) {
        val items = videos.videoPlayItems(newVideos)
        kotlinx.coroutines.withContext(Dispatchers.Main) { playback.appendVideos(newVideos.mapNotNull { items[it] }) }
        feedQueueMediaIds = feedQueueMediaIds + newVideos.map { VideoMediaIds.mediaIdOf(it) }
    }

    /**
     * Refresh feed setelah pengguna memilih video LANDSCAPE: konten diganti dengan batch berikutnya dari kolam yang sudah ada (tanpa pemindaian,
     * tanpa membangun ulang kolam/indeks), disiapkan sepenuhnya di IO, thumbnail layar pertama dipanaskan ke cache memori (maks. 4), lalu
     * pergantian daftar dan lompat ke atas terjadi dalam SATU pembaruan state (`requestScrollToItem(0)` + daftar baru di frame yang sama) sehingga
     * animasi item (fade) dan perpindahan ke atas terlihat sebagai satu transisi. Permintaan saat refresh masih berjalan diabaikan (tidak bertumpuk).
     * Antrean pemutar dan item yang sedang diputar TIDAK disentuh; video baru hanya ditambahkan di akhir antrean setelah antrean feed aktif.
     */
    fun refreshAfterLandscapeSelect() { refresh(appendToQueue = true) }

    /**
     * Mesin refresh tunggal: dipakai refresh otomatis (video landscape dipilih) dan tarik-untuk-segarkan. Mengembalikan job yang berjalan
     * (atau yang sudah berjalan bila ada), null bila tidak ada yang bisa dilakukan; [appendToQueue] = tambahkan video landscape baru ke akhir
     * antrean feed yang sedang aktif. `refreshing` dinyalakan seketika di thread pemanggil agar indikator tidak kehilangan permintaan cepat.
     */
    fun refresh(appendToQueue: Boolean = false): Job? {
        if (shortsTab) return refreshTab()
        val src = source ?: return null
        refreshJob?.takeIf { it.isActive }?.let { return it }
        _refreshing.value = true
        val job = viewModelScope.launch(Dispatchers.IO) {
            try {
                var added: List<String> = emptyList()
                listMutex.withLock {
                    val ui = resolve(synchronized(src) { src.nextBatch() })
                    if (ui.isEmpty() || source !== src) return@withLock // feed sudah disusun ulang: hasil lama tidak mengubah antrean/daftar
                    warmThumbnails(ui.filterIsInstance<FeedUi.Landscape>().take(WARM_THUMBNAILS).map { it.video })
                    added = ui.filterIsInstance<FeedUi.Landscape>().map { it.video.id }.filter { landscapeSet.add(it) }
                    landscapeQueue += added
                    kotlinx.coroutines.withContext(Dispatchers.Main) {
                        if (source !== src) return@withContext // feed disusun ulang (pengaturan berubah) selama refresh: hasil lama dibuang
                        shelfStates.clear()
                        listState.requestScrollToItem(0)
                        _refreshEpoch.value += 1
                        _entries.value = ui
                        lastLoadedAt = android.os.SystemClock.elapsedRealtime() // hanya saat sukses dan tidak kosong
                    }
                }
                _refreshing.value = false // indikator berhenti begitu daftar baru terpasang; penambahan antrean di bawah tidak menahan UI
                if (added.isNotEmpty() && appendToQueue) {
                    // Antrean feed baru aktif sesaat setelah play(); tunggu singkat lalu tambahkan di akhir (tanpa mengubah item aktif).
                    var waited = 0
                    while (!feedQueueActive() && waited < 2000) { kotlinx.coroutines.delay(100); waited += 100 }
                    if (feedQueueActive()) listMutex.withLock { appendToPlayerQueue(added) }
                }
            } finally { _refreshing.value = false }
        }
        refreshJob = job
        return job
    }

    /** Memuat thumbnail beberapa kartu pertama ke cache memori (maks. 500 ms) agar tidak ada kartu kosong saat daftar baru muncul. */
    private suspend fun warmThumbnails(items: List<VideoItem>) {
        kotlinx.coroutines.withTimeoutOrNull(WARM_TIMEOUT_MS) {
            for (v in items) {
                val key = "${v.id}:${v.lastModified}"
                if (com.localify.app.core.design.ThumbnailMemoryCache.get(key) != null) continue
                videos.thumbnailPath(v.id)?.let { p -> android.graphics.BitmapFactory.decodeFile(p)?.let { com.localify.app.core.design.ThumbnailMemoryCache.put(key, it.asImageBitmap()) } }
            }
        }
    }

    /** Waktu (SystemClock.elapsedRealtime) feed Beranda terakhir berhasil dimuat/di-refresh dengan data tidak kosong; 0 = belum pernah. Hanya naik pada keberhasilan. */
    @Volatile private var lastLoadedAt = 0L
    /** Diisi UI (FeedList) selama terkomposisi: true bila gulir aktif, pratinjau berjalan, atau dialog terbuka. Null = tidak ada interaksi yang diketahui. */
    @Volatile var uiBusy: (() -> Boolean)? = null

    /**
     * Dipanggil saat Home kembali terlihat (pindah tab, kembali dari layar lain/pemutar, atau app kembali dari background). Hanya instance Beranda.
     * Refresh otomatis lewat [refresh] yang sama dengan tarik-untuk-segarkan (gulir ke atas + indikator yang ada) bila umur feed >= [FeedAutoRefresh.MIN_AGE_MS]
     * dan tidak ada pengecualian (video dari antrean feed sedang/baru diputar, interaksi aktif, refresh sedang berjalan).
     */
    fun onHomeVisible(): Job? {
        if (!homeMode) return null
        val go = com.localify.app.domain.feed.FeedAutoRefresh.shouldRefresh(
            enabled = _feedSettings.value.autoRefresh, nowMs = android.os.SystemClock.elapsedRealtime(), lastLoadedAtMs = lastLoadedAt, started = started,
            feedQueuePlaying = feedQueueActive(), interacting = uiBusy?.invoke() == true, refreshInProgress = _refreshing.value || _loading.value
        )
        return if (go) refresh() else null
    }

    private fun feedQueueActive(): Boolean {
        val s = playback.state.value
        return s.isVideo && s.current?.id in feedQueueMediaIds
    }

    /**
     * Antrean untuk video landscape [startId] yang dipilih: jendela di sekitarnya dari video landscape yang sudah dimuat (urutan tampil), bukan seluruhnya.
     * Antrean penuh membuat resolusi item dan MediaItem di pemutar tumbuh tanpa batas seiring panjang scroll; video berikutnya tetap ditambahkan
     * di akhir saat batch baru dimuat.
     */
    fun queueForLandscape(startId: String): List<String> {
        val i = landscapeQueue.indexOf(startId)
        val window = if (i < 0) landscapeQueue.toList() else landscapeQueue.subList((i - QUEUE_BEFORE).coerceAtLeast(0), (i + QUEUE_AFTER + 1).coerceAtMost(landscapeQueue.size)).toList()
        feedQueueMediaIds = window.mapTo(HashSet()) { VideoMediaIds.mediaIdOf(it) }
        return window
    }


    /** Lagu yang sudah tampil sebagai kartu musik, berurutan (antrean musik saat salah satunya dipilih). */
    fun musicQueue(): List<Track> = _entries.value.flatMap { e -> when (e) { is FeedUi.Music -> listOf(e.track); else -> emptyList() } }

    // ---------- Navigasi Next/Previous Media Feed (terpisah dari antrean musik/video biasa) ----------

    private val history = com.localify.app.domain.feed.FeedHistory()
    private val historyTick = MutableStateFlow(0)

    /** Previous di Media Feed aktif hanya bila ada media sebelumnya di riwayat navigasi Feed dan media saat ini berasal dari navigasi Feed. */
    val canPrevious: StateFlow<Boolean> = kotlinx.coroutines.flow.combine(
        playback.state.map { it.current?.id }.distinctUntilChanged(), historyTick
    ) { cur, _ -> history.syncWith(cur); history.canPrevious(cur) }
        .stateIn(viewModelScope, kotlinx.coroutines.flow.SharingStarted.Eagerly, false)

    /** Dipanggil saat pengguna memutar media dari kartu Feed (landscape/musik); media itu menjadi titik riwayat. Shorts bukan bagian riwayat ini. */
    fun noteFeedPlay(mediaId: String) {
        playback.state.value.current?.id?.let { cur -> history.savePosition(cur, playback.currentPositionMs()) }
        history.push(mediaId); historyTick.value++
    }

    private var navJob: Job? = null

    /**
     * Next: memutar entri rekomendasi teratas (landscape atau musik; bukan antrean biasa), lalu me-refresh rekomendasi. Tidak menghentikan pemutar
     * dan tidak membuat pemutar baru: jenis media berganti lewat jalur putar yang sama dengan memilih kartu.
     */
    fun feedNext() {
        if (navJob?.isActive == true) return
        navJob = viewModelScope.launch {
            val cur = playback.state.value.current?.id
            val byMediaId = _entries.value.mapNotNull { e ->
                when (e) {
                    is FeedUi.Landscape -> VideoMediaIds.mediaIdOf(e.video.id) to e
                    is FeedUi.Music -> e.track.id to e
                    else -> null
                }
            }
            val pick = com.localify.app.domain.feed.FeedHistory.pickNext(byMediaId.map { it.first }, cur, history.snapshot().map { it.mediaId })
            if (pick == null) { refresh(); return@launch } // tidak ada kandidat: muat rekomendasi baru, pemutaran tidak diubah
            when (val e = byMediaId.first { it.first == pick }.second) {
                is FeedUi.Landscape -> { noteFeedPlay(pick); playVideoFromFeed(e.video.id); refreshAfterLandscapeSelect() }
                is FeedUi.Music -> {
                    noteFeedPlay(pick)
                    val q = musicQueue(); playback.playTracks(q, q.indexOfFirst { it.id == e.track.id }.coerceAtLeast(0))
                    refresh()
                }
                else -> Unit
            }
        }
    }

    /** Previous: kembali ke media sebelumnya di RIWAYAT Feed (bukan item acak): posisi dipulihkan bila ada; media tak tersedia dilewati tanpa menghapus data. */
    fun feedPrevious() {
        if (navJob?.isActive == true) return
        navJob = viewModelScope.launch {
            val cur = playback.state.value.current?.id ?: return@launch
            if (!history.canPrevious(cur)) return@launch
            history.savePosition(cur, playback.currentPositionMs())
            while (true) {
                val cand = history.previousCandidate() ?: break
                val isVideo = VideoMediaIds.isVideo(cand.mediaId)
                if (isVideo) {
                    val id = VideoMediaIds.videoIdOf(cand.mediaId)
                    val item = videos.videoItems(listOf(id)).firstOrNull()?.takeIf { !it.isMissing && it.playable }
                    if (item == null) { history.dropPrevious(); continue }
                    history.commitBack(); historyTick.value++
                    playVideoFromFeed(id)
                } else {
                    val t = library.tracksByIds(listOf(cand.mediaId)).firstOrNull()?.takeIf { !it.isMissing }
                    if (t == null) { history.dropPrevious(); continue }
                    history.commitBack(); historyTick.value++
                    val q = musicQueue().takeIf { list -> list.any { it.id == t.id } } ?: listOf(t)
                    playback.playTracks(q, q.indexOfFirst { it.id == t.id }.coerceAtLeast(0))
                    if (cand.positionMs > 5_000L) playback.seekTo(cand.positionMs)
                }
                refresh() // refresh rekomendasi; riwayat tidak disentuh
                return@launch
            }
            // Tidak ada media sebelumnya yang tersedia: pemutaran tidak berubah.
        }
    }

    private suspend fun playVideoFromFeed(id: String) {
        val ids = queueForLandscape(id).let { if (id in it) it else listOf(id) }
        val (items, index) = videos.playItems(ids, id) ?: return
        com.localify.app.feature.video.VideoUi.playSource.value = com.localify.app.domain.video.VideoPlaySource.None
        playback.playVideos(items, index)
    }
}
