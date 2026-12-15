package com.localify.app.feature.video

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localify.app.domain.model.PlaybackState
import com.localify.app.domain.repository.PlaybackController
import com.localify.app.domain.repository.SettingsRepository
import com.localify.app.domain.repository.VideoRepository
import com.localify.app.domain.video.VideoAspectPreset
import com.localify.app.domain.video.VideoScaleMode
import com.localify.app.playback.PlayerManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Status UI pemutar video yang dibagi layar mana pun. */
object VideoUi {
    /** true = layar penuh ala MX Player terbuka. */
    val fullscreen = MutableStateFlow(false)

    /** Batas kotak sampul di layar Sedang Diputar (koordinat akar) tempat video tampil; null = tidak sedang tampil. */
    val inlineBounds = MutableStateFlow<androidx.compose.ui.geometry.Rect?>(null)

    /** Permintaan membuka layar Sedang Diputar (mis. setelah mengetuk video); dikonsumsi LocalifyApp. */
    val openNowPlaying = MutableStateFlow(false)

    /** Ulang bagian A-B di layar penuh; direset saat video berganti. */
    val abRepeat = MutableStateFlow(com.localify.app.domain.video.AbRepeat())

    /** true selama video utama MEMUTAR; pratinjau header ditunda agar tidak ada dua dekoder video sekaligus. */
    val videoPlaying = MutableStateFlow(false)

    /** true selama bilah kontrol layar penuh tampil; subtitle dinaikkan agar tidak tertutup. */
    val hudVisible = MutableStateFlow(false)

    /** true = lanskap dari layar penuh video diwariskan ke Music dan pemutar video; dilepas oleh Kembali, tutup Now Playing, atau perpindahan lain. */
    val inheritLandscape = MutableStateFlow(false)

    /** Pilihan orientasi layar penuh saat ini (0 otomatis, 1 lanskap, 2 potret). Milik objek ini agar bertahan saat PiP dan saat Activity dibuat ulang; direset ke Potret (atau lanskap warisan) tiap masuk layar penuh. */
    val orientationMode = MutableStateFlow(2)

    /** "Putar di latar": video tetap diputar (audio) saat aplikasi diminimalkan dan tanpa PiP otomatis. Berlaku selama sesi aplikasi. */
    val backgroundPlay = MutableStateFlow(false)

    /** true selama layar Sedang Diputar terbuka dan bukan PiP; host memakainya untuk menentukan apakah transisi perlu ditahan. */
    val nowPlayingOpen = MutableStateFlow(false)

    /** Batas teks subtitle yang sedang tampil (koordinat lapisan video) untuk gestur subtitle; null bila tidak ada. */
    val subtitleBounds = MutableStateFlow<androidx.compose.ui.geometry.Rect?>(null)

    /** Gaya subtitle sementara selama gestur geser/cubit; disimpan lewat SubtitleViewModel saat gestur selesai. */
    val subtitleStyleOverride = MutableStateFlow<com.localify.app.domain.video.SubtitleStyle?>(null)

    /** Progres transformasi Media Feed (0 = pemutar normal, 1 = feed terbuka). State Compose agar dibaca hanya di fase layout/gambar (tanpa recomposition luas). */
    val feedProgress = androidx.compose.runtime.mutableFloatStateOf(0f)

    /** Batas slot video mini di atas Media Feed saat terbuka penuh (koordinat akar); null = tidak ada. Diisi lapisan Media Feed. */
    val feedMiniBounds = MutableStateFlow<androidx.compose.ui.geometry.Rect?>(null)

    /** Tata letak mini player video di Media Feed (pengaturan Tahap F; bawaan Kiri + teks). */
    val feedLayout = MutableStateFlow(com.localify.app.domain.feed.MiniPlayerLayout.LEFT_TEXT)

    /** Jembatan seret panel Media Feed untuk gestur di area video mini (di luar panel yang bisa diseret). Diisi lapisan Media Feed; null bila tidak ada. */
    interface FeedDrag { fun start(); fun by(deltaPx: Float); fun release(velocityPxPerSec: Float) }
    @Volatile var feedDrag: FeedDrag? = null

    /** Naik tiap tombol tutup mini player ditekan; diamati lapisan Media Feed. */
    val feedCloseRequest = MutableStateFlow(0)

    /** true selama layar penuh dibuka dari rak Shorts: geser tegak = Shorts berikutnya/sebelumnya. Direset saat layar penuh ditutup. */
    val shortsMode = MutableStateFlow(false)

    /** true bila Shorts dibuka dari Media Feed HOME: layar penuh mulai TANPA HUD (ketuk menampilkannya sementara, lalu tersembunyi otomatis). Diset tiap pembukaan Shorts. */
    @Volatile var shortsQuietHud: Boolean = false

    /** Geseran tegak (px) kotak video selama transisi Shorts; dibaca hanya di fase gambar (graphicsLayer). 0 = diam. */
    /** Geseran tegak (px, negatif = naik) layar Sedang Diputar akibat progres Media Feed; dipakai mengoreksi batas kotak video yang dilaporkan. Bukan state (tanpa recomposition). */
    @Volatile var npShiftY: Float = 0f

    /** Batas sampul musik di layar Sedang Diputar (koordinat akar, tanpa geseran feed); dipakai sampul melayang saat feed bertransformasi. */
    val musicCoverBounds = MutableStateFlow<androidx.compose.ui.geometry.Rect?>(null)

    /** Area layar yang tidak boleh ditutup jendela mini (koordinat akar), dilaporkan halaman yang tampil (mis. section Playlist Video di Home). */
    val keepClear = MutableStateFlow<Map<String, androidx.compose.ui.geometry.Rect>>(emptyMap())

    val shortsSlide = androidx.compose.runtime.mutableFloatStateOf(0f)
    /** Id media ("video:...") yang masih ditutupi gambar frame pertamanya sampai frame sungguhan tergambar (setelah geser Shorts); null = tidak ada. */
    val shortsCoverId = androidx.compose.runtime.mutableStateOf<String?>(null)

    /** Opasitas latar hitam kotak video penuh (1 = normal). Transisi kartu Shorts menaikkannya 0 → 1 agar feed tidak hilang mendadak. */
    val feedFlyBg = androidx.compose.runtime.mutableFloatStateOf(1f)

    /** Tinggi handle Media Feed yang menutupi dasar layar Sedang Diputar (dp; 0 = feed tidak tersedia, mis. lanskap/dimatikan). Dipakai tombol Kembali immersive agar tidak tertutup handle. */
    val feedHandleDp = androidx.compose.runtime.mutableFloatStateOf(0f)

    /** Progres minimize Sedang Diputar (0 = penuh, 1 = mini/PiP): digerakkan gestur header atau animasi minimize/buka; mengendalikan transformasi lapisan NP dan rect video Host. */
    val minimizeProgress = androidx.compose.runtime.mutableFloatStateOf(0f)

    /** Kecepatan lepas jari (progres/dtk, + = menuju minimize) yang dibawa ke animasi minimize berikutnya agar geseran singkat tetap mulus; dibaca dan direset oleh `minimizeNow`. */
    @Volatile var minimizeReleaseVelocity: Float = 0f

    /** Batas jendela video mini bebas (koordinat akar; bukan di dalam Sedang Diputar/feed/layar penuh); null = tidak tampil. Tombol Kembali immersive menghindarinya. */
    val miniWindowBounds = MutableStateFlow<androidx.compose.ui.geometry.Rect?>(null)

    /** Tinggi bilah bawah (piksel) saat Theme Studio tampil: di sana menu navigasi disembunyikan sehingga hanya mini player yang tersisa; 0 = belum terukur. Dipakai agar jendela mini video turun tepat di atas mini player. */
    val studioBottomBarPx = androidx.compose.runtime.mutableIntStateOf(0)

    /** Tinggi (px) bar Sedang Diputar (MiniPlayer); dipakai jendela mini video di Media Feed Home agar tepat di atas bar itu. 0 = belum terukur/tidak tampil. */
    val miniPlayerHeightPx = androidx.compose.runtime.mutableIntStateOf(0)

    /** Batas strip Visualizer musik (di bawah sampul) di layar Sedang Diputar, koordinat akar; null = tidak ada strip di sana. Dipakai Visualizer tunggal yang berpindah ke header feed. */
    val vizRestBounds = MutableStateFlow<androidx.compose.ui.geometry.Rect?>(null)

    /** true selama pemutar berganti antara playback utama dan sesi Shorts: permukaan video disembunyikan agar frame sesi lain tidak bocor. */
    val surfaceHold = androidx.compose.runtime.mutableStateOf(false)

    /** Progres tampil sesi Shorts (0..1): dianimasikan masuk saat Shorts dibuka dan keluar saat ditutup; memudar/menskalakan layar penuh Host. */
    val shortsReveal = androidx.compose.runtime.mutableFloatStateOf(0f)
    /** Sumber sesi pemutaran video saat ini (dicatat saat pemutaran dimulai; tidak berubah karena memilih dari overlay rekomendasi). Hanya dibaca overlay rekomendasi. */
    val playSource = MutableStateFlow<com.localify.app.domain.video.VideoPlaySource>(com.localify.app.domain.video.VideoPlaySource.None)

    /** true selama animasi keluar Shorts; menahan layar penuh tetap terpasang sampai fade selesai. */
    val shortsClosing = MutableStateFlow(false)

    /** Kartu Shorts asal (batas di koordinat akar + id media + gambar kartu) untuk transisi kartu -> layar penuh dan kembali; null = tanpa kartu (fallback fade). */
    val shortsOrigin = MutableStateFlow<ShortsOrigin?>(null)

}

@HiltViewModel
class VideoPlayerViewModel @Inject constructor(
    private val playback: PlaybackController,
    private val player: PlayerManager,
    private val repository: VideoRepository,
    private val settings: SettingsRepository,
    private val subtitleScheduler: com.localify.app.data.subtitle.SubtitleScheduler,
    private val deviceStatus: com.localify.app.data.ai.DeviceStatusReader
) : ViewModel() {
    val state: StateFlow<PlaybackState> = playback.state

    /** Skala video: satu pengaturan global yang diingat (mode + rasio untuk mode Kostum). */
    val seek: StateFlow<com.localify.app.domain.video.VideoSeekSettings> = settings.observeVideoSeek()
        .stateIn(viewModelScope, SharingStarted.Eagerly, com.localify.app.domain.video.VideoSeekSettings())
    val scaleMode: StateFlow<VideoScaleMode> = settings.observeVideoScaleMode().map { VideoScaleMode.fromStored(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, VideoScaleMode.FIT)
    val aspect: StateFlow<VideoAspectPreset> = settings.observeVideoAspect().map { VideoAspectPreset.fromStored(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, VideoAspectPreset.ORIGINAL)

    init {
        // Penangguhan playback selama AI Subtitle RUNNING (aturan di PlaybackSuspension): ditahan hanya bila pekerjaan dimulai/dilanjutkan pengguna dan tidak charging.
        // Dilepas begitu pekerjaan tidak RUNNING; diputar lagi hanya bila video yang kita jeda tadi sedang diputar pengguna, videonya sama, dan aplikasi di latar depan.
        viewModelScope.launch {
            val subtitleStore = subtitleScheduler.store
            var holding = false
            var heldId: String? = null
            subtitleStore.current.collectLatest { m ->
                if (m?.status != com.localify.app.data.subtitle.SubStatus.RUNNING) {
                    if (holding) {
                        holding = false
                        val foreground = subtitleScheduler.isAppForeground()
                        if (com.localify.app.domain.subtitle.PlaybackSuspension.shouldRestore(true, playback.state.value.current?.id == heldId, foreground)) playback.resume()
                    }
                    return@collectLatest
                }
                while (true) {
                    val charging = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { deviceStatus.readNow().isCharging }
                    val s = playback.state.value
                    if (com.localify.app.domain.subtitle.PlaybackSuspension.blocksPlayback(true, m.userInitiated, charging)) {
                        if (s.isVideo && s.isPlaying) { if (!holding) { holding = true; heldId = s.current?.id }; playback.pause() }
                    }
                    kotlinx.coroutines.delay(1_000)
                }
            }
        }
        playback.connect()
        // Layar penuh Shorts ditutup (Back, gestur, dll.): pulihkan playback utama di satu tempat.
        viewModelScope.launch { var was = false; VideoUi.shortsMode.collect { if (was && !it) { VideoUi.surfaceHold.value = true; playback.endShortsSession() }; was = it } }
        // Cadangan: layar penuh ditutup saat Host belum terpasang (musik utama, Shorts belum termuat) -> tutup sesi setelah jeda animasi.
        viewModelScope.launch { VideoUi.fullscreen.collect { fs -> if (!fs && VideoUi.shortsMode.value) { kotlinx.coroutines.delay(700); if (!VideoUi.fullscreen.value && VideoUi.shortsMode.value && !VideoUi.shortsClosing.value) { VideoUi.shortsOrigin.value = null; VideoUi.shortsReveal.floatValue = 0f; VideoUi.shortsMode.value = false } } } }
    }

    /**
     * Memutar [startId] dengan antrean [ids] (urutan daftar yang sedang dilihat); membuka layar Sedang Diputar. [source] = asal sesi ini
     * (dicatat eksplisit untuk overlay rekomendasi); pemanggil tanpa konteks tidak mengisinya sehingga sesi dianggap tanpa sumber.
     */
    /** [openNowPlaying] = false hanya untuk Media Feed Home: video diputar di jendela mini (PiP internal) tanpa membuka Sedang Diputar. */
    fun play(ids: List<String>, startId: String, source: com.localify.app.domain.video.VideoPlaySource = com.localify.app.domain.video.VideoPlaySource.None, openNowPlaying: Boolean = true) {
        viewModelScope.launch {
            val (items, index) = repository.playItems(ids, startId) ?: return@launch
            VideoUi.playSource.value = source
            playback.playVideos(items, index)
            if (openNowPlaying) VideoUi.openNowPlaying.value = true
        }
    }

    /**
     * Memilih video dari overlay rekomendasi: memakai jalur pemutaran yang sama ([PlaybackController.playVideos]) dengan antrean = daftar tab yang dilihat,
     * dan TIDAK mengubah [VideoUi.playSource] (sesi tetap berasal dari sumber awal). Layar penuh tetap terbuka.
     */
    fun playFromOverlay(ids: List<String>, startId: String) {
        viewModelScope.launch {
            val (items, index) = repository.playItems(ids, startId) ?: return@launch
            playback.playVideos(items, index)
        }
    }

    /**
     * Memutar antrean campur [refs] (lagu dan video dalam urutan daftar yang dilihat) mulai dari [startIndex]; Next dan
     * otomatis lanjut melintasi lagu dan video. Layar Sedang Diputar dibuka bila yang dimulai adalah video.
     */
    fun playMixed(refs: List<MixedRef>, startIndex: Int, source: com.localify.app.domain.video.VideoPlaySource = com.localify.app.domain.video.VideoPlaySource.None) {
        viewModelScope.launch {
            val videoItems = repository.videoPlayItems(refs.filterIsInstance<MixedRef.VideoRef>().map { it.video.id })
            val entries = refs.map { r ->
                when (r) {
                    is MixedRef.Song -> com.localify.app.domain.model.QueueEntry.Song(r.track)
                    is MixedRef.VideoRef -> {
                        val item = videoItems[r.video.id]
                        com.localify.app.domain.model.QueueEntry.Video(
                            item ?: com.localify.app.domain.model.VideoPlayItem(r.video.id, r.video.title, ""),
                            playable = item != null && r.video.playable
                        )
                    }
                }
            }
            VideoUi.playSource.value = source
            playback.playMixed(entries, startIndex)
            if (refs.getOrNull(startIndex) is MixedRef.VideoRef) VideoUi.openNowPlaying.value = true
        }
    }

    suspend fun replayHeat(id: String): IntArray = repository.replayHeat(id)

    /** Jalur thumbnail video (untuk halaman tetangga saat geser Shorts). */
    suspend fun thumbnailPath(id: String): String? = repository.thumbnailPath(id)

    /** URI pemutaran sebuah video (untuk mengambil frame pertama halaman tetangga Shorts). */
    suspend fun playUri(id: String): String? = repository.videoPlayItems(listOf(id))[id]?.uri

    fun togglePlayPause() = playback.togglePlayPause()
    fun next() = playback.next()
    /** Lanjut memutar (bukan toggle); dipakai geser Shorts: Shorts berikutnya/sebelumnya langsung diputar walau sebelumnya dijeda. */
    fun resume() = playback.resume()
    fun previous() = playback.previous()
    fun previousItem() = playback.previousItem()

    /** Memutar Shorts sebagai sesi terpisah: playback utama dicatat dan dipulihkan saat Shorts ditutup (lihat PlayerManager.beginShortsSession). */
    /** [openNowPlaying] = false hanya untuk Media Feed Home: Shorts layar penuh tanpa membuka Sedang Diputar, sehingga Back kembali ke Feed Home. */
    fun playShorts(ids: List<String>, startId: String, openNowPlaying: Boolean = true) {
        // Progres tampil digerakkan SATU animator: ShortsRevealDriver (jam frame Compose); di sini hanya direset ke 0 sebelum sesi aktif.
        VideoUi.shortsReveal.floatValue = 0f
        viewModelScope.launch {
            // Kegagalan memuat data/memulai sesi tidak boleh meninggalkan layar penuh kosong: batalkan dan kembali ke feed.
            val resolved = runCatching { repository.playItems(ids, startId) }.getOrNull()
            if (resolved == null) { abortShorts(); return@launch }
            val (items, index) = resolved
            VideoUi.surfaceHold.value = true
            if (runCatching { playback.beginShortsSession(items, index) }.isFailure) { abortShorts(); return@launch }
            if (openNowPlaying) VideoUi.openNowPlaying.value = true
        }
    }

    /** Back dari Shorts: pulihkan playback utama SEKARANG (tumpang tindih dengan animasi keluar). Idempoten: catatan di PlayerManager hanya dipakai sekali. */
    fun restoreMainNow() {
        VideoUi.surfaceHold.value = true
        playback.endShortsSession()
    }

    private fun abortShorts() {
        VideoUi.shortsOrigin.value = null
        VideoUi.shortsReveal.floatValue = 0f
        VideoUi.surfaceHold.value = false
        VideoUi.shortsMode.value = false
        VideoUi.fullscreen.value = false
    }

    fun seekTo(positionMs: Long) = playback.seekTo(positionMs)

    /** Lompat ke titik A saat mengulang A-B: harus tepat (SeekPolicy), terlepas dari pengaturan Seek presisi. */
    fun seekToLoopStart(positionMs: Long) { com.localify.app.playback.SeekHints.set(com.localify.app.domain.video.SeekReason.AB_LOOP); playback.seekTo(positionMs) }
    fun currentPositionMs(): Long = playback.currentPositionMs()

    // Geser bilah waktu: video dijeda selama geser; saat lepas seek TEPAT (satu seekTo) lalu lanjut HANYA bila sebelumnya memutar.
    private var scrubWasPlaying: Boolean? = null
    fun scrubStart() {
        if (scrubWasPlaying != null) return
        val was = playback.isPlayWhenReady()
        scrubWasPlaying = was
        if (was) playback.pause()
    }
    fun scrubEnd(positionMs: Long) {
        val was = scrubWasPlaying ?: playback.isPlayWhenReady()
        scrubWasPlaying = null
        com.localify.app.playback.SeekHints.set(com.localify.app.domain.video.SeekReason.SCRUB)
        playback.seekTo(positionMs)
        if (was) playback.resume()
    }
    /** Geser dibatalkan (layar ditutup di tengah geser): kembalikan niat putar tanpa seek. */
    fun scrubCancel() { val was = scrubWasPlaying ?: return; scrubWasPlaying = null; if (was) playback.resume() }
    fun setSpeed(speed: Float) = playback.setSpeed(speed)
    fun cycleRepeat() = playback.cycleRepeat()
    fun setAudioOnly(enabled: Boolean) = playback.setAudioOnly(enabled)
    fun setAudioDisabled(disabled: Boolean) = playback.setAudioDisabled(disabled)

    /** Gesture video yang dapat dimatikan satu per satu dan sensitivitas seek (global, layar penuh dan kotak). */
    val gestures: StateFlow<com.localify.app.domain.video.VideoGestureSettings> = settings.observeVideoGestures()
        .stateIn(viewModelScope, SharingStarted.Eagerly, com.localify.app.domain.video.VideoGestureSettings())
    fun setGestures(s: com.localify.app.domain.video.VideoGestureSettings) { viewModelScope.launch { settings.setVideoGestures(s) } }

    /** Audio video: mode stereo dan dekoder software (global), sinkronisasi audio untuk video yang tampil (ms). */
    val stereoMode: StateFlow<com.localify.app.domain.audio.StereoMode> = settings.observeVideoStereoMode()
        .map { com.localify.app.domain.audio.StereoMode.fromStored(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, com.localify.app.domain.audio.StereoMode.NORMAL)
    fun setStereoMode(m: com.localify.app.domain.audio.StereoMode) { viewModelScope.launch { settings.setVideoStereoMode(m.stored) } }

    val audioSw: StateFlow<Boolean> = settings.observeVideoAudioSw().stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** Mengganti dekoder audio: nilai berlaku di MusicService saat dekoder dibuat, jadi item dimuat ulang agar berlaku seketika. */
    fun setAudioSw(enabled: Boolean) {
        com.localify.app.playback.AudioDecoderPrefs.software = enabled
        viewModelScope.launch {
            settings.setVideoAudioSw(enabled)
            playback.reloadCurrent()
        }
    }

    val videoDecoderSw: StateFlow<Boolean> = settings.observeVideoDecoderSw().stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /**
     * Mengganti dekoder VIDEO (Otomatis atau Software). Mengembalikan null bila diterapkan, atau pesan bila Software diminta tetapi perangkat tidak punya dekoder
     * software untuk format video yang sedang diputar (mode TIDAK diubah). Penerapan memuat ulang video dengan menghentikan renderer lebih dulu (kodek lama dilepas).
     */
    fun setVideoDecoderSw(enabled: Boolean): String? {
        val mime = state.value.videoMime
        if (enabled && mime != null && !com.localify.app.playback.VideoDecoderPrefs.hasSoftwareDecoder(mime)) {
            return com.localify.app.domain.video.VideoDecoderChoice.unavailableMessage(mime)
        }
        com.localify.app.playback.VideoDecoderPrefs.software = enabled
        viewModelScope.launch {
            settings.setVideoDecoderSw(enabled)
            playback.reloadCurrentWithNewDecoders()
        }
        return null
    }

    @kotlin.OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val audioSync: StateFlow<Int> = state.map { it.current?.id }
        .distinctUntilChanged()
        .flatMapLatest { mediaId ->
            if (mediaId == null || !com.localify.app.domain.video.VideoMediaIds.isVideo(mediaId)) flowOf(0)
            else settings.observeVideoAudioSync(com.localify.app.domain.video.VideoMediaIds.videoIdOf(mediaId))
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    fun setAudioSync(ms: Int) {
        val mediaId = state.value.current?.id ?: return
        if (!com.localify.app.domain.video.VideoMediaIds.isVideo(mediaId)) return
        viewModelScope.launch { settings.setVideoAudioSync(com.localify.app.domain.video.VideoMediaIds.videoIdOf(mediaId), ms) }
    }

    /** Audio eksternal untuk video yang sedang tampil (null = tidak ada). */
    @kotlin.OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val externalAudio: StateFlow<com.localify.app.domain.video.ExternalAudio?> = state.map { it.current?.id }
        .distinctUntilChanged()
        .flatMapLatest { mediaId ->
            if (mediaId == null || !com.localify.app.domain.video.VideoMediaIds.isVideo(mediaId)) flowOf(null)
            else settings.observeVideoExternalAudio(com.localify.app.domain.video.VideoMediaIds.videoIdOf(mediaId))
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Menyimpan audio eksternal pilihan pengguna untuk video ini dan memuat ulang sumbernya (posisi dipertahankan). */
    fun setExternalAudio(audio: com.localify.app.domain.video.ExternalAudio?) {
        val mediaId = state.value.current?.id ?: return
        if (!com.localify.app.domain.video.VideoMediaIds.isVideo(mediaId)) return
        viewModelScope.launch {
            settings.setVideoExternalAudio(com.localify.app.domain.video.VideoMediaIds.videoIdOf(mediaId), audio)
            playback.setExternalAudio(audio)
        }
    }
    fun selectAudioTrack(index: Int) = playback.selectAudioTrack(index)

    fun setScale(mode: VideoScaleMode, aspect: VideoAspectPreset) {
        viewModelScope.launch { settings.setVideoScale(mode.stored, aspect.stored) }
    }

    fun close() {
        VideoUi.fullscreen.value = false
        playback.stopVideo()
    }

    fun attachTexture(view: android.view.TextureView) = player.attachVideoTexture(view)
    fun detachTexture(view: android.view.TextureView) = player.detachVideoTexture(view)
}

/** Rujukan satu entri di daftar campur (lagu atau video) yang akan diubah VM menjadi antrean campur. */
sealed interface MixedRef {
    data class Song(val track: com.localify.app.domain.model.Track) : MixedRef
    data class VideoRef(val video: com.localify.app.domain.repository.VideoItem) : MixedRef
}

/** Titik awal transisi Shorts: [rect] kartu di koordinat akar, [mediaId] item yang diketuk, [image] thumbnail kartu yang sudah ada di cache memori (bukan composable: tanpa Surface/penangkap sentuhan). */
class ShortsOrigin(val rect: androidx.compose.ui.geometry.Rect, val mediaId: String, val image: androidx.compose.ui.graphics.ImageBitmap)
