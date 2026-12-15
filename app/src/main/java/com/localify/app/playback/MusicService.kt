package com.localify.app.playback

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import com.localify.app.MainActivity
import com.localify.app.R
import com.localify.app.data.local.SettingKeys
import com.localify.app.data.local.dao.PlayHistoryDao
import com.localify.app.data.local.dao.SettingsDao
import com.localify.app.domain.playback.PlayPauseFade
import com.localify.app.widget.WidgetPublisher
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * Satu-satunya pemilik ExoPlayer. Notifikasi media, kontrol lock screen, Bluetooth, dan headset
 * disediakan oleh MediaSession (Media3). UI hanya terhubung lewat MediaController (PlayerManager).
 */
@AndroidEntryPoint
class MusicService : MediaSessionService() {
    @Inject lateinit var queueManager: QueueManager
    @Inject lateinit var playHistoryDao: PlayHistoryDao
    @Inject lateinit var settingsDao: SettingsDao
    @Inject lateinit var equalizerManager: EqualizerManager
    @Inject lateinit var digitalBass: DigitalBassProcessor
    @Inject lateinit var virtualSurround: VirtualSurroundProcessor
    @Inject lateinit var spectrumTap: SpectrumTapProcessor
    @Inject lateinit var videoAudioFx: VideoAudioFxProcessor

    /** Paksa dekoder audio software untuk video (pengaturan "Gunakan dekoder audio SW"); dibaca saat dekoder dibuat. */
    @Inject lateinit var videoDao: com.localify.app.data.local.dao.VideoDao
    @Inject lateinit var videoRepository: com.localify.app.domain.repository.VideoRepository
    @Inject lateinit var videoHeatStore: com.localify.app.data.repository.VideoHeatStore
    @Inject lateinit var videoPlayHistoryDao: com.localify.app.data.local.dao.VideoPlayHistoryDao
    @Inject lateinit var watchHistoryDao: com.localify.app.data.local.dao.WatchHistoryDao
    @Inject lateinit var videoPlaylistRepository: com.localify.app.data.repository.VideoPlaylistRepository
    @Inject lateinit var enhanceController: com.localify.app.playback.enhance.VideoEnhanceController

    private var session: MediaSession? = null

    /** Pengaturan "Seek presisi" dari pengguna (masukan [com.localify.app.domain.video.SeekPolicy]); dibaca dari thread pemutar, ditulis dari koroutin. */
    @Volatile private var userSeekExact = false
    private var persister: QueuePersister? = null
    private var videoTracker: VideoProgressTracker? = null
    private var widgetPublisher: WidgetPublisher? = null
    private var bitmapLoader: ArtworkBitmapLoader? = null
    private var restoreJob: Job? = null
    private var enhanceRouter: com.localify.app.playback.enhance.EnhanceSurfaceRouter? = null

    companion object {
        private const val TAG = "LocalifyWidget"
        const val ACTION_WIDGET_PREVIOUS = "com.localify.app.action.WIDGET_PREVIOUS"
        const val ACTION_WIDGET_NEXT = "com.localify.app.action.WIDGET_NEXT"
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** Durasi fade putar/jeda (ms) dari Pengaturan; 0 = mati. Dibaca FadingPlayer di main thread. */
    private var playPauseFadeMs = 0L

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        // Bass digital dipasang di sink audio: berlaku untuk semua keluaran (speaker, kabel, Bluetooth).
        val renderersFactory = object : DefaultRenderersFactory(this) {
            // "Gunakan dekoder audio SW": dekoder software (OMX.google.*, c2.android.*) didahulukan untuk audio; selain itu urutan bawaan. Dibaca tiap dekoder dibuat.
            override fun buildAudioRenderers(
                context: Context,
                extensionRendererMode: Int,
                mediaCodecSelector: androidx.media3.exoplayer.mediacodec.MediaCodecSelector,
                enableDecoderFallback: Boolean,
                audioSink: AudioSink,
                eventHandler: android.os.Handler,
                eventListener: androidx.media3.exoplayer.audio.AudioRendererEventListener,
                out: java.util.ArrayList<androidx.media3.exoplayer.Renderer>
            ) {
                val selector = androidx.media3.exoplayer.mediacodec.MediaCodecSelector { mimeType, secure, tunneling ->
                    val infos = mediaCodecSelector.getDecoderInfos(mimeType, secure, tunneling)
                    if (AudioDecoderPrefs.software && mimeType.startsWith("audio/")) infos.sortedByDescending { it.softwareOnly } else infos
                }
                super.buildAudioRenderers(context, extensionRendererMode, selector, enableDecoderFallback, audioSink, eventHandler, eventListener, out)
            }

            // "Dekoder video: Software": hanya untuk mime video dan hanya bila dipilih; Otomatis meneruskan daftar bawaan tanpa perubahan. Audio tidak tersentuh.
            override fun buildVideoRenderers(
                context: Context,
                extensionRendererMode: Int,
                mediaCodecSelector: androidx.media3.exoplayer.mediacodec.MediaCodecSelector,
                enableDecoderFallback: Boolean,
                eventHandler: android.os.Handler,
                eventListener: androidx.media3.exoplayer.video.VideoRendererEventListener,
                allowedVideoJoiningTimeMs: Long,
                out: java.util.ArrayList<androidx.media3.exoplayer.Renderer>
            ) {
                val selector = androidx.media3.exoplayer.mediacodec.MediaCodecSelector { mimeType, secure, tunneling ->
                    com.localify.app.domain.video.VideoDecoderChoice.pick(mimeType, VideoDecoderPrefs.software, mediaCodecSelector.getDecoderInfos(mimeType, secure, tunneling)) { it.softwareOnly }
                }
                super.buildVideoRenderers(context, extensionRendererMode, selector, enableDecoderFallback, eventHandler, eventListener, allowedVideoJoiningTimeMs, out)
            }

            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink = DefaultAudioSink.Builder(context)
                .setEnableFloatOutput(enableFloatOutput)
                .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                // Buffer AudioTrack dihitung untuk kecepatan 1x. Bawaan Media3 memakai kecepatan maksimum 8x bila PlaybackParams aktif: buffer jauh lebih besar dan suara muncul
                // ~200 ms terlambat setelah lompat waktu.
                .setAudioTrackBufferSizeProvider(object : DefaultAudioSink.AudioTrackBufferSizeProvider {
                    private val base = androidx.media3.exoplayer.audio.DefaultAudioTrackBufferSizeProvider.Builder().build()
                    override fun getBufferSizeInBytes(minBufferSizeInBytes: Int, encoding: Int, outputMode: Int, pcmFrameSize: Int, sampleRate: Int, bitrate: Int, maxAudioTrackPlaybackSpeed: Double): Int =
                        base.getBufferSizeInBytes(minBufferSizeInBytes, encoding, outputMode, pcmFrameSize, sampleRate, bitrate, 1.0)
                })
                .setAudioProcessors(arrayOf<AudioProcessor>(videoAudioFx, digitalBass, virtualSurround, spectrumTap))
                .build()
        }
        // Kecepatan putar diterapkan oleh AudioTrack (PlaybackParams, API 23+), bukan SonicAudioProcessor: perubahan tidak menunggu audio lama di buffer habis
        // diputar (250-750 ms). Pemrosesan Localify di rantai audio tidak berubah. Untuk membatalkan: hapus pemanggilan setEnableAudioTrackPlaybackParams ini.
        val player = ExoPlayer.Builder(this, renderersFactory.setEnableAudioTrackPlaybackParams(true))
            // Item dengan audio eksternal digabung di sini; item lain tetap lewat pabrik bawaan (ExternalAudioMediaSourceFactory).
            .setMediaSourceFactory(ExternalAudioMediaSourceFactory(this))
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .setUsage(C.USAGE_MEDIA)
                    .build(),
                /* handleAudioFocus = */ true
            )
            .setHandleAudioBecomingNoisy(true) // jeda saat headset dicabut
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
        // Ketuk notifikasi / kartu lock screen membuka aplikasi.
        val sessionActivity = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val loader = ArtworkBitmapLoader().also { bitmapLoader = it }
        // Putar/jeda lewat sesi (aplikasi, notifikasi, layar kunci, headset, widget) memakai fade bila diatur di Pengaturan.
        val mixer = VolumeMixer(player)
        // Video: tanpa fade putar/jeda.
        // Ketepatan seek dipilih per kasus (SeekPolicy), bukan satu nilai global; pengaturan "Seek presisi" menjadi masukan kebijakan.
        val fadingPlayer = FadingPlayer(player, mixer, beforeSeek = { target ->
            val reason = SeekHints.take()
            val isVideo = com.localify.app.domain.video.VideoMediaIds.isVideo(player.currentMediaItem?.mediaId)
            val precision = com.localify.app.domain.video.SeekPolicy.choose(userSeekExact, reason, isVideo, target - player.currentPosition, playing = player.playWhenReady)
            player.setSeekParameters(if (precision == com.localify.app.domain.video.SeekPrecision.EXACT) androidx.media3.exoplayer.SeekParameters.EXACT else androidx.media3.exoplayer.SeekParameters.CLOSEST_SYNC)
        }, initialFadeMs = {
            // Fade-in lagu pertama sesi baru: hanya audio (video tanpa fade); bawaan 1,2 dtk, atau durasi fade putar/jeda bila diaktifkan.
            if (com.localify.app.domain.video.VideoMediaIds.isVideo(player.currentMediaItem?.mediaId)) 0L else PlayPauseFade.initialFadeMs(playPauseFadeMs.toInt())
        }) {
            if (com.localify.app.domain.video.VideoMediaIds.isVideo(player.currentMediaItem?.mediaId)) 0L else playPauseFadeMs
        }
        // Video Enhancement: router permukaan video (jalur langsung atau tahap GL; satu pemutar). Konfigurasi datang dari VideoEnhanceController.
        enhanceRouter = com.localify.app.playback.enhance.EnhanceSurfaceRouter(player, android.os.Handler(android.os.Looper.getMainLooper())).also { fadingPlayer.surfaceRouter = it }
        // Video Enhancement: konfigurasi (dari UI/penyimpanan) diteruskan ke router; perubahan berlaku langsung tanpa memulai ulang video.
        scope.launch { enhanceController.config.collect { enhanceRouter?.setConfig(it) } }
        // Seek presisi (video): ke bingkai tepat. Mati = keyframe terdekat (bawaan ExoPlayer, lebih cepat).
        scope.launch {
            settingsDao.observe(SettingKeys.VIDEO_SEEK_EXACT).collect { value ->
                // Seek presisi hidup = bingkai tepat; mati = keyframe terdekat (lebih cepat). Catatan: SeekParameters.DEFAULT di Media3 SAMA dengan EXACT,
                // jadi sebelumnya "mati" pun tetap presisi (dekode dari keyframe sebelumnya sampai tepat) dan loncat jauh terasa loading.
                userSeekExact = value == "1"
                SeekHints.userExact = userSeekExact
                player.setSeekParameters(if (value == "1") androidx.media3.exoplayer.SeekParameters.EXACT else androidx.media3.exoplayer.SeekParameters.CLOSEST_SYNC)
            }
        }
        scope.launch {
            settingsDao.observe(SettingKeys.PLAY_PAUSE_FADE_MS).collect { value ->
                playPauseFadeMs = PlayPauseFade.clampMs(value?.toIntOrNull() ?: 0).toLong()
            }
        }
        session = MediaSession.Builder(this, fadingPlayer)
            .setCallback(SessionCallback())
            .setSessionActivity(sessionActivity)
            .setBitmapLoader(loader)
            .build()
        // Notifikasi media (compact/expanded: prev - play/pause - next) dengan ikon & nama kanal sendiri.
        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this)
                .setChannelName(R.string.notification_channel_name)
                .build()
                .also { it.setSmallIcon(R.drawable.ic_stat_localify) }
        )
        // Lewati lagu yang gagal diputar bila ada berikutnya. Hanya di sini (bukan di UI) agar kontrol dari
        // widget/headset/notifikasi berperilaku sama dan tidak terjadi lompat ganda.
        player.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                if (player.hasNextMediaItem()) {
                    player.seekToNextMediaItem()
                    player.prepare()
                    player.play()
                }
            }
        })
        player.addListener(object : Player.Listener { override fun onRenderedFirstFrame() { com.localify.app.domain.playback.VideoFirstFrame.notifyRendered() } }) // dipakai geser Shorts
        persister = QueuePersister(player, queueManager, playHistoryDao, scope).also { player.addListener(it) }
        videoTracker = VideoProgressTracker(player, videoDao, scope, videoHeatStore, videoPlayHistoryDao).also { player.addListener(it) }
        WatchHistoryRecorder(player, watchHistoryDao, scope).also { player.addListener(it) }
        PlaylistSessionTracker(player, videoPlaylistRepository, scope).also { player.addListener(it); it.start() }
        // Equalizer menempel pada sesi audio ExoPlayer (bisa berubah selama pemutaran).
        equalizerManager.attach(player.audioSessionId)
        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) = equalizerManager.attach(audioSessionId)
        })
        VideoAudioFxController(player, videoAudioFx, settingsDao, scope).start()
        scope.launch { settingsDao.observe(SettingKeys.VIDEO_AUDIO_SW).collect { AudioDecoderPrefs.software = it == "1" } }
        scope.launch { settingsDao.observe(SettingKeys.VIDEO_DECODER_SW).collect { VideoDecoderPrefs.software = it == "1" } }
        FadeController(player, mixer, settingsDao, scope).start()
        ReplayGainController(player, mixer, settingsDao, scope).start()
        scope.launch {
            settingsDao.observe(SettingKeys.FX_SURROUND_LEVEL).collect { virtualSurround.setLevel(com.localify.app.domain.playback.SurroundLevel.fromStored(it)) }
        }
        // Widget layar utama mengikuti status pemutaran sebenarnya.
        // Widget mengikuti keadaan putar yang dilaporkan pembungkus (ikon berganti seketika saat jeda dengan fade).
        widgetPublisher = WidgetPublisher(applicationContext, fadingPlayer, scope).also { fadingPlayer.addListener(it) }
        restoreJob = scope.launch {
            restoreQueue(player)
            widgetPublisher?.publish()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        if (action == ACTION_WIDGET_PREVIOUS || action == ACTION_WIDGET_NEXT) {
            handleWidgetSkip(forward = action == ACTION_WIDGET_NEXT)
            return START_NOT_STICKY
        }
        return super.onStartCommand(intent, flags, startId)
    }

    /**
     * Previous/Next dari widget langsung ke ExoPlayer (tidak bergantung pemetaan tombol media / ketersediaan
     * aksi legacy) dan MENUNGGU pemulihan antrean selesai, sehingga tetap bekerja saat service baru dibuat
     * setelah proses dimatikan. Perilaku: Previous = lagu sebelumnya (atau ulang dari awal bila >3 dtk, sama
     * seperti notifikasi); keduanya lalu memutar. Log: `adb logcat -s LocalifyWidget`.
     */
    private fun handleWidgetSkip(forward: Boolean) {
        scope.launch {
            restoreJob?.join()
            val player = session?.player ?: return@launch
            Log.d(
                TAG,
                "widget ${if (forward) "NEXT" else "PREVIOUS"}: items=${player.mediaItemCount} " +
                    "index=${player.currentMediaItemIndex} hasNext=${player.hasNextMediaItem()} " +
                    "posMs=${player.currentPosition} state=${player.playbackState}"
            )
            if (player.mediaItemCount == 0) return@launch
            if (forward) player.seekToNextMediaItem() else player.seekToPrevious()
            if (player.playbackState == Player.STATE_IDLE) player.prepare()
            player.play()
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        persister?.saveNow()
        videoTracker?.saveCurrent()
        val player = session?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0 ||
            player.playbackState == Player.STATE_ENDED
        ) stopSelf()
    }

    override fun onDestroy() {
        enhanceRouter?.shutdown()
        videoTracker?.saveCurrent()
        widgetPublisher?.onServiceStopped()
        bitmapLoader?.release()
        session?.run {
            player.release()
            release()
        }
        session = null
        equalizerManager.release()
        scope.cancel()
        super.onDestroy()
    }

    private suspend fun restoreQueue(player: Player) {
        // Mode ulang berlaku global (juga untuk video): dipulihkan walau tidak ada antrean musik tersimpan.
        withContext(Dispatchers.IO) { runCatching { queueManager.loadRepeat() }.getOrNull() }?.let { player.repeatMode = it }
        // Media terakhir yang dibuka adalah VIDEO: pulihkan video itu (Mini Player menampilkan video, bukan lagu). Antrean musik di database tidak disentuh.
        val lastVideo = withContext(Dispatchers.IO) { loadLastVideo() }
        if (lastVideo != null) {
            if (player.mediaItemCount > 0) return
            player.shuffleModeEnabled = false
            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon().setTrackTypeDisabled(androidx.media3.common.C.TRACK_TYPE_TEXT, true).build()
            val (items, index) = lastVideo
            player.setMediaItems(items.map { it.toMediaItem() }, index, items[index].startPositionMs.takeIf { it > 0 } ?: androidx.media3.common.C.TIME_UNSET)
            player.prepare() // siap, tetapi TIDAK otomatis diputar
            return
        }
        val saved = withContext(Dispatchers.IO) { runCatching { queueManager.load() }.getOrNull() } ?: return
        // Jika UI sudah mengisi antrean lebih dulu, jangan ditimpa.
        if (player.mediaItemCount > 0) return
        player.shuffleModeEnabled = saved.shuffle
        player.repeatMode = saved.repeatMode
        player.setMediaItems(saved.tracks.map { it.toMediaItem() }, saved.index, saved.positionMs)
        player.prepare() // siap, tetapi TIDAK otomatis diputar
    }

    /** Video terakhir + antreannya bila media terakhir adalah video dan masih tersedia; null = pakai antrean musik (file hilang: data tidak dihapus, hanya dilewati). */
    private suspend fun loadLastVideo(): Pair<List<com.localify.app.domain.model.VideoPlayItem>, Int>? = runCatching {
        val last = queueManager.loadLastMedia()?.takeIf { it.kind == com.localify.app.domain.video.LastMedia.KIND_VIDEO } ?: return@runCatching null
        val currentId = last.videoIds.getOrNull(last.videoIndex) ?: return@runCatching null
        videoRepository.playItems(last.videoIds, currentId)
    }.getOrNull()

    private inner class SessionCallback : MediaSession.Callback {
        /**
         * Dipanggil saat tombol Play (Bluetooth/headset/widget) ditekan ketika antrean kosong, mis. setelah
         * service dimatikan sistem atau perangkat restart: antrean terakhir dipulihkan dari database.
         */
        @OptIn(UnstableApi::class)
        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            val future = SettableFuture.create<MediaSession.MediaItemsWithStartPosition>()
            scope.launch {
                val lastVideo = withContext(Dispatchers.IO) { loadLastVideo() }
                if (lastVideo != null) {
                    future.set(MediaSession.MediaItemsWithStartPosition(lastVideo.first.map { it.toMediaItem() }, lastVideo.second, lastVideo.first[lastVideo.second].startPositionMs.takeIf { it > 0 } ?: androidx.media3.common.C.TIME_UNSET))
                    return@launch
                }
                val saved = withContext(Dispatchers.IO) { runCatching { queueManager.load() }.getOrNull() }
                if (saved == null) {
                    future.setException(UnsupportedOperationException("Tidak ada antrean tersimpan"))
                } else {
                    future.set(
                        MediaSession.MediaItemsWithStartPosition(
                            saved.tracks.map { it.toMediaItem() },
                            saved.index,
                            saved.positionMs
                        )
                    )
                }
            }
            return future
        }

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>
        ): ListenableFuture<MutableList<MediaItem>> {
            val resolved = mediaItems.map { item ->
                item.buildUpon()
                    .setUri(item.requestMetadata.mediaUri ?: item.localConfiguration?.uri)
                    .build()
            }.toMutableList()
            return Futures.immediateFuture(resolved)
        }
    }
}
