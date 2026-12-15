package com.localify.app.playback

import android.content.ComponentName
import android.content.Context
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.localify.app.domain.model.PlaybackState
import com.localify.app.domain.model.RepeatMode
import com.localify.app.domain.model.SleepTimer
import com.localify.app.domain.model.Track
import com.localify.app.domain.repository.PlaybackController
import com.localify.app.domain.usecase.MAX_QUEUE_SIZE
import com.localify.app.domain.usecase.buildPlaybackQueue
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Jembatan UI -> MusicService lewat SATU MediaController bersama. Tidak membuat ExoPlayer sendiri,
 * sehingga hanya ada satu sumber playback. Harus dipakai dari main thread.
 */
@Singleton
class PlayerManager @Inject constructor(
    @ApplicationContext private val context: Context
) : PlaybackController {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(PlaybackState())
    override val state: StateFlow<PlaybackState> = _state.asStateFlow()

    private var controller: MediaController? = null
    private var future: ListenableFuture<MediaController>? = null
    private val pending = ArrayList<(MediaController) -> Unit>()
    private var lastError: String? = null
    private var tickerJob: Job? = null
    private var sleepEndsAt: Long? = null
    private var sleepEndOfTrack = false

    private val playerListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            if (player.isPlaying) {
                lastError = null
                startTicker() // ticker mati saat idle; dihidupkan lagi saat memutar
            }
            refresh()
        }

        override fun onCues(cueGroup: androidx.media3.common.text.CueGroup) {
            embeddedCues = cueGroup.cues.mapNotNull { it.text?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }
            _state.update { it.copy(embeddedCues = embeddedCues) }
        }

        override fun onPlayerError(error: PlaybackException) {
            val c = controller ?: return
            val title = c.currentMediaItem?.mediaMetadata?.title ?: "lagu"
            lastError = if (VideoDecoderPrefs.software && error.errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED &&
                com.localify.app.domain.video.VideoMediaIds.isVideo(c.currentMediaItem?.mediaId)
            ) com.localify.app.domain.video.VideoDecoderChoice.SOFTWARE_FAILED_MESSAGE else "Tidak dapat memutar \"$title\""
            // Lompat ke lagu berikutnya dilakukan di MusicService (satu tempat); di sini hanya pesan error.
            refresh()
        }
    }

    private val controllerListener = object : MediaController.Listener {
        override fun onDisconnected(controller: MediaController) {
            this@PlayerManager.controller = null
            future = null
        }
    }

    override fun connect() {
        if (future != null) return
        val token = SessionToken(context, ComponentName(context, MusicService::class.java))
        val f = MediaController.Builder(context, token).setListener(controllerListener).buildAsync()
        future = f
        f.addListener({
            try {
                val c = f.get()
                controller = c
                c.addListener(playerListener)
                refresh()
                val actions = pending.toList()
                pending.clear()
                actions.forEach { it(c) }
                startTicker()
            } catch (e: Exception) {
                future = null
                pending.clear()
                _state.update { it.copy(error = "Gagal terhubung ke layanan pemutar") }
            }
        }, ContextCompat.getMainExecutor(context))
    }

    private fun withController(action: (MediaController) -> Unit) {
        val c = controller
        if (c != null) action(c) else {
            pending += action
            connect()
        }
    }

    override fun playTracks(tracks: List<Track>, startIndex: Int) {
        val queue = buildPlaybackQueue(tracks, startIndex) ?: return
        withController { c ->
            c.setMediaItems(queue.tracks.map { it.toMediaItem() }, queue.startIndex, C.TIME_UNSET)
            c.prepare()
            c.play()
        }
    }

    override fun playShuffled(tracks: List<Track>) {
        val picked = tracks.filterNot { it.isMissing }.shuffled().take(MAX_QUEUE_SIZE)
        val queue = buildPlaybackQueue(picked, 0) ?: return
        withController { c ->
            c.shuffleModeEnabled = true
            c.setMediaItems(queue.tracks.map { it.toMediaItem() }, queue.startIndex, C.TIME_UNSET)
            c.prepare()
            c.play()
        }
    }

    override fun playPrepared(tracks: List<Track>) {
        val queue = buildPlaybackQueue(tracks, 0) ?: return
        withController { c ->
            c.shuffleModeEnabled = false
            c.setMediaItems(queue.tracks.map { it.toMediaItem() }, queue.startIndex, C.TIME_UNSET)
            c.prepare()
            c.play()
        }
    }

    private var audioOnly = false
    private var embeddedCues: List<String> = emptyList()

    override fun setAudioOnly(enabled: Boolean) = withController { c ->
        audioOnly = enabled
        c.trackSelectionParameters = c.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, enabled).build()
        refresh()
    }

    override fun selectAudioTrack(index: Int) = withController { c ->
        val groups = c.currentTracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO && it.isSupported }
        val group = groups.getOrNull(index) ?: return@withController
        c.trackSelectionParameters = c.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false) // memilih trek berarti suara dinyalakan lagi
            .setOverrideForType(androidx.media3.common.TrackSelectionOverride(group.mediaTrackGroup, 0)).build()
        refresh()
    }

    /** Kunci item+URI yang trek audio eksternalnya sudah dipilih otomatis (supaya pilihan pengguna sesudahnya tidak ditimpa). */
    private var extSelectedFor: String? = null

    override fun setExternalAudio(audio: com.localify.app.domain.video.ExternalAudio?) = withController { c ->
        val item = c.currentMediaItem ?: return@withController
        if (!com.localify.app.domain.video.VideoMediaIds.isVideo(item.mediaId)) return@withController
        val index = c.currentMediaItemIndex
        val position = c.currentPosition
        val playWhenReady = c.playWhenReady
        val extras = audio?.let { a ->
            android.os.Bundle().apply {
                putString(com.localify.app.domain.video.ExternalAudio.EXTRA_URI, a.uri)
                putString(com.localify.app.domain.video.ExternalAudio.EXTRA_NAME, a.name)
            }
        }
        val mediaUri = item.requestMetadata.mediaUri ?: item.localConfiguration?.uri
        val replaced = item.buildUpon()
            .setRequestMetadata(androidx.media3.common.MediaItem.RequestMetadata.Builder().setMediaUri(mediaUri).setExtras(extras).build())
            .build()
        extSelectedFor = null
        // Antrean dibangun ulang dengan item yang sama kecuali item ini, memakai jalur yang sama dengan pembuatan antrean awal (setMediaItems dengan posisi mulai);
        // pergantian item yang sedang diputar lewat replaceMediaItem terbukti tidak memuat sumber gabungan dengan andal.
        val items = (0 until c.mediaItemCount).map { i -> if (i == index) replaced else c.getMediaItemAt(i) }
        c.setMediaItems(items, index, position)
        c.prepare()
        c.playWhenReady = playWhenReady
        refresh()
    }

    /** Item membawa audio eksternal: setelah trek tersedia, pilih trek eksternal (grup audio terakhir) satu kali per item. */
    private fun selectExternalAudioIfPending(c: MediaController) {
        val item = c.currentMediaItem ?: return
        val uri = item.requestMetadata.extras?.getString(com.localify.app.domain.video.ExternalAudio.EXTRA_URI) ?: return
        val key = item.mediaId + "|" + uri
        if (extSelectedFor == key) return
        val groups = c.currentTracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO && it.isSupported }
        if (groups.size < 2) return
        extSelectedFor = key
        c.trackSelectionParameters = c.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
            .setOverrideForType(androidx.media3.common.TrackSelectionOverride(groups.last().mediaTrackGroup, 0)).build()
    }

    /** Memuat ulang antrean dengan item yang sama pada posisi dan status putar sekarang (mis. agar pilihan dekoder berlaku). */
    override fun reloadCurrent() = withController { c ->
        if (c.mediaItemCount == 0) return@withController
        val index = c.currentMediaItemIndex
        val position = c.currentPosition
        val playWhenReady = c.playWhenReady
        val items = (0 until c.mediaItemCount).map { i -> c.getMediaItemAt(i) }
        c.setMediaItems(items, index, position)
        c.prepare()
        c.playWhenReady = playWhenReady
        refresh()
    }

    override fun reloadCurrentWithNewDecoders() = withController { c ->
        if (c.mediaItemCount == 0) return@withController
        val index = c.currentMediaItemIndex
        val position = c.currentPosition
        val playWhenReady = c.playWhenReady
        val items = (0 until c.mediaItemCount).map { i -> c.getMediaItemAt(i) }
        // stop() meng-reset renderer (kodek dilepas); perintah berikutnya berurutan lewat sesi yang sama sehingga antrean dan posisi dipulihkan.
        c.stop()
        c.setMediaItems(items, index, position)
        c.prepare()
        c.playWhenReady = playWhenReady
        refresh()
    }

    override fun setAudioDisabled(disabled: Boolean) = withController { c ->
        c.trackSelectionParameters = c.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, disabled).build()
        refresh()
    }

    /** Pemasangan permukaan video lewat TextureView (mendukung skala, zoom, dan klip). */
    fun attachVideoTexture(view: android.view.TextureView) = withController { it.setVideoTextureView(view) }

    fun detachVideoTexture(view: android.view.TextureView) = withController { it.clearVideoTextureView(view) }

    private fun textTrackOptions(c: MediaController): List<com.localify.app.domain.model.TextTrackOption> =
        c.currentTracks.groups.filter { it.type == C.TRACK_TYPE_TEXT && it.isSupported }.mapIndexed { i, g ->
            val f = g.getTrackFormat(0)
            val lang = f.language?.takeIf { it != "und" }?.let { java.util.Locale(it).displayLanguage.takeIf { l -> l.isNotBlank() } }
            val label = listOfNotNull(f.label, lang).distinct().joinToString(" · ").ifEmpty { "Subtitle ${i + 1}" }
            com.localify.app.domain.model.TextTrackOption(i, "${f.language ?: "und"}|${f.label.orEmpty()}", label, g.isSelected)
        }

    override fun selectTextTrack(key: String?) = withController { c ->
        val params = c.trackSelectionParameters.buildUpon()
        val group = key?.let { k ->
            c.currentTracks.groups.firstOrNull { it.type == C.TRACK_TYPE_TEXT && it.isSupported && it.getTrackFormat(0).let { f -> "${f.language ?: "und"}|${f.label.orEmpty()}" } == k }
        }
        if (group == null) {
            params.clearOverridesOfType(C.TRACK_TYPE_TEXT).setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
        } else {
            params.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false).setOverrideForType(androidx.media3.common.TrackSelectionOverride(group.mediaTrackGroup, 0))
        }
        c.trackSelectionParameters = params.build()
        refresh()
    }

    private fun audioTrackOptions(c: MediaController): List<com.localify.app.domain.model.AudioTrackOption> =
        c.currentTracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO && it.isSupported }.let { groups -> groups.mapIndexed { i, g ->
            val f = g.getTrackFormat(0)
            val name = f.label ?: f.language?.let { java.util.Locale(it).displayLanguage.takeIf { l -> l.isNotBlank() } } ?: "Trek ${i + 1}"
            val extName = c.currentMediaItem?.requestMetadata?.extras?.getString(com.localify.app.domain.video.ExternalAudio.EXTRA_NAME)
            val isExternal = extName != null && i == groups.lastIndex // grup audio terakhir = berkas eksternal (video tanpa suara punya satu grup saja)
            val extra = buildList {
                if (f.channelCount > 0) add(if (f.channelCount == 2) "stereo" else "${f.channelCount} kanal")
                f.sampleMimeType?.let { add(com.localify.app.domain.video.VideoPlayability.codecName(it)) }
            }.joinToString(", ")
            val label = if (isExternal) "Audio eksternal: $extName" else if (extra.isEmpty()) name else "$name ($extra)"
            com.localify.app.domain.model.AudioTrackOption(i, label, g.isSelected)
        } }

    private fun videoMimeOf(c: MediaController): String? =
        c.currentTracks.groups.firstOrNull { it.type == C.TRACK_TYPE_VIDEO && it.length > 0 }?.getTrackFormat(0)?.sampleMimeType

    override fun playVideos(items: List<com.localify.app.domain.model.VideoPlayItem>, startIndex: Int) {
        if (items.isEmpty()) return
        val index = startIndex.coerceIn(0, items.lastIndex)
        withController { c ->
            c.shuffleModeEnabled = false
            c.setPlaybackSpeed(1f)
            // Video baru selalu mulai dengan gambar: audio saja dan pilihan trek direset.
            audioOnly = false
            c.trackSelectionParameters = c.trackSelectionParameters.buildUpon().clearOverridesOfType(C.TRACK_TYPE_AUDIO).clearOverridesOfType(C.TRACK_TYPE_TEXT).setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, false).build()
            c.setMediaItems(items.map { it.toMediaItem() }, index, items[index].startPositionMs.takeIf { it > 0 } ?: C.TIME_UNSET)
            c.prepare()
            c.play()
        }
    }

    /** Catatan playback utama selama sesi Shorts (thread utama). null = tidak ada sesi. */
    private class ShortsSnapshot(
        val items: List<MediaItem>, val index: Int, val positionMs: Long, val playWhenReady: Boolean, val shuffle: Boolean, val speed: Float,
        val params: androidx.media3.common.TrackSelectionParameters, val audioOnly: Boolean, var shortsIds: Set<String>
    )
    private var shortsSnapshot: ShortsSnapshot? = null

    override fun beginShortsSession(items: List<com.localify.app.domain.model.VideoPlayItem>, startIndex: Int) {
        if (items.isEmpty()) return
        val index = startIndex.coerceIn(0, items.lastIndex)
        withController { c ->
            val ids = items.map { it.toMediaItem().mediaId }.toSet()
            com.localify.app.domain.playback.PlaybackStatsGate.inShorts = true // Shorts tidak dihitung sebagai putaran/riwayat
            val existing = shortsSnapshot
            if (existing == null) {
                // Catat playback utama (bila ada) sebelum antrean diganti; pembukaan Shorts berikutnya tidak menimpa catatan asli.
                shortsSnapshot = ShortsSnapshot(
                    items = List(c.mediaItemCount) { c.getMediaItemAt(it) }, index = c.currentMediaItemIndex, positionMs = c.currentPosition.coerceAtLeast(0L),
                    playWhenReady = c.playWhenReady, shuffle = c.shuffleModeEnabled, speed = c.playbackParameters.speed,
                    params = c.trackSelectionParameters, audioOnly = audioOnly, shortsIds = ids
                )
            } else existing.shortsIds = existing.shortsIds + ids
            // Kegagalan apa pun setelah catatan dibuat memulihkan playback utama dari catatan awal (lihat catch di bawah).
            try {
            c.shuffleModeEnabled = false
            c.setPlaybackSpeed(1f)
            audioOnly = false
            c.trackSelectionParameters = c.trackSelectionParameters.buildUpon().clearOverridesOfType(C.TRACK_TYPE_AUDIO).clearOverridesOfType(C.TRACK_TYPE_TEXT).setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, false).build()
            c.setMediaItems(items.map { it.toMediaItem() }, index, items[index].startPositionMs.takeIf { it > 0 } ?: C.TIME_UNSET)
            c.prepare()
            c.play()
            } catch (e: Exception) {
                shortsSnapshot?.let { s -> shortsSnapshot = null; com.localify.app.domain.playback.PlaybackStatsGate.inShorts = false; restoreMain(c, s) }
                throw e
            }
        }
    }

    override fun endShortsSession() = withController { c ->
        val s = shortsSnapshot ?: return@withController
        shortsSnapshot = null
        com.localify.app.domain.playback.PlaybackStatsGate.inShorts = false
        // Item utama yang dipulihkan mulai lagi dari titik semula: bukan putaran baru (sekali saja; hanya bila akan diputar langsung).
        com.localify.app.domain.playback.PlaybackStatsGate.skipNext(if (s.playWhenReady) s.items.getOrNull(s.index)?.mediaId else null)
        // Pemutar sudah dipakai hal lain selama sesi (bukan item Shorts lagi): jangan menimpa; catatan dibuang.
        val cur = c.currentMediaItem?.mediaId
        if (cur != null && cur !in s.shortsIds) return@withController
        if (s.items.isEmpty()) { c.pause(); c.clearMediaItems(); c.trackSelectionParameters = s.params; audioOnly = s.audioOnly; c.setPlaybackSpeed(s.speed); c.shuffleModeEnabled = s.shuffle; refresh(); return@withController }
        restoreMain(c, s)
    }

    /**
     * Pemulihan paling ringan pada satu ExoPlayer: MediaItem lama dipakai ulang apa adanya (tidak dibuat ulang), antrean diganti DULU, baru acak/kecepatan/trek
     * (pengaturan sebelum itu memicu pemilihan trek ganda pada item Shorts), lalu SATU prepare; play/jeda sesuai catatan (tanpa autoplay bila sebelumnya jeda).
     * Membuka ulang sumber dan menginisialisasi dekoder item utama tidak dapat dihindari pada satu pemutar: item Shorts menggantikan periode media aktif.
     */
    private fun restoreMain(c: MediaController, s: ShortsSnapshot) {
        c.setMediaItems(s.items, s.index, s.positionMs)
        c.shuffleModeEnabled = s.shuffle
        c.setPlaybackSpeed(s.speed)
        c.trackSelectionParameters = s.params
        audioOnly = s.audioOnly
        c.playWhenReady = s.playWhenReady
        c.prepare()
        refresh()
    }

    override fun appendVideos(items: List<com.localify.app.domain.model.VideoPlayItem>) {
        if (items.isEmpty()) return
        withController { c -> c.addMediaItems(items.map { it.toMediaItem() }) }
    }

    override fun playMixed(entries: List<com.localify.app.domain.model.QueueEntry>, startIndex: Int) {
        val queue = com.localify.app.domain.usecase.buildMixedQueue(entries, startIndex) ?: return
        val items = queue.entries.map { e ->
            when (e) {
                is com.localify.app.domain.model.QueueEntry.Song -> e.track.toMediaItem()
                is com.localify.app.domain.model.QueueEntry.Video -> e.item.toMediaItem()
            }
        }
        val start = queue.entries[queue.startIndex]
        val startPos = (start as? com.localify.app.domain.model.QueueEntry.Video)?.item?.startPositionMs?.takeIf { it > 0 } ?: C.TIME_UNSET
        withController { c ->
            // Awal antrean campur selalu dengan gambar: audio saja dan pilihan trek direset (seperti playVideos).
            audioOnly = false
            c.trackSelectionParameters = c.trackSelectionParameters.buildUpon().clearOverridesOfType(C.TRACK_TYPE_AUDIO).clearOverridesOfType(C.TRACK_TYPE_TEXT).setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, false).build()
            c.setMediaItems(items, queue.startIndex, startPos)
            c.prepare()
            c.play()
        }
    }

    override fun stopVideo() = withController { c ->
        c.pause()
        c.clearMediaItems()
    }

    /** Memasang permukaan video (SurfaceView) ke pemutar di service lewat controller bersama. */
    fun attachVideoSurface(view: android.view.SurfaceView) = withController { it.setVideoSurfaceView(view) }

    fun detachVideoSurface(view: android.view.SurfaceView) = withController { it.clearVideoSurfaceView(view) }

    override fun setSpeed(speed: Float) = withController { it.setPlaybackSpeed(speed) }

    override fun setSleepTimer(minutes: Int) {
        sleepEndOfTrack = false
        sleepEndsAt = SystemClock.elapsedRealtime() + minutes * 60_000L
        publishSleep()
        startTicker()
    }

    override fun sleepAtEndOfTrack() {
        sleepEndsAt = null
        sleepEndOfTrack = true
        publishSleep()
        startTicker()
    }

    override fun cancelSleepTimer() {
        sleepEndsAt = null
        sleepEndOfTrack = false
        publishSleep()
    }

    override fun addToQueue(track: Track) {
        if (track.isMissing) return
        withController { c ->
            val wasEmpty = c.mediaItemCount == 0
            c.addMediaItem(track.toMediaItem())
            if (wasEmpty) c.prepare()
        }
    }

    override fun removeFromQueue(index: Int) = withController { c ->
        if (index in 0 until c.mediaItemCount) c.removeMediaItem(index)
    }

    override fun skipToQueueItem(index: Int) = withController { c ->
        if (index in 0 until c.mediaItemCount) {
            c.seekTo(index, C.TIME_UNSET)
            c.prepare()
            c.play()
        }
    }

    override fun togglePlayPause() = withController { c ->
        if (c.isPlaying) c.pause() else {
            if (c.playbackState == Player.STATE_IDLE) c.prepare()
            c.play()
        }
    }

    override fun pause() = withController { it.pause() }
    override fun resume() = withController { c ->
        if (c.playbackState == Player.STATE_IDLE) c.prepare()
        c.play()
    }
    override fun isPlayWhenReady(): Boolean = controller?.playWhenReady ?: false

    override fun next() = withController { it.seekToNextMediaItem() }
    override fun previous() = withController { it.seekToPrevious() }
    override fun previousItem() = withController { it.seekToPreviousMediaItem() }
    override fun seekTo(positionMs: Long) = withController { it.seekTo(positionMs) }

    override fun currentPositionMs(): Long = controller?.currentPosition?.coerceAtLeast(0L) ?: _state.value.positionMs

    override fun toggleShuffle() = withController { it.shuffleModeEnabled = !it.shuffleModeEnabled }

    override fun cycleRepeat() = withController { c ->
        c.repeatMode = when (c.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    private fun refresh() {
        val c = controller ?: return
        selectExternalAudioIfPending(c)
        val count = c.mediaItemCount
        val current = c.currentMediaItem?.toTrack()
        val duration = durationOf(c, current)
        _state.value = PlaybackState(
            current = current?.copy(durationMs = duration),
            isPlaying = c.isPlaying,
            isBuffering = c.playbackState == Player.STATE_BUFFERING,
            positionMs = c.currentPosition.coerceAtLeast(0L),
            durationMs = duration,
            shuffleEnabled = c.shuffleModeEnabled,
            repeatMode = when (c.repeatMode) {
                Player.REPEAT_MODE_ALL -> RepeatMode.ALL
                Player.REPEAT_MODE_ONE -> RepeatMode.ONE
                else -> RepeatMode.OFF
            },
            queue = (0 until count).map { c.getMediaItemAt(it).toTrack() },
            currentIndex = if (count == 0) -1 else c.currentMediaItemIndex,
            hasNext = c.hasNextMediaItem(),
            hasPrevious = c.hasPreviousMediaItem(),
            speed = c.playbackParameters.speed,
            sleepTimer = sleepState(),
            error = lastError,
            isVideo = com.localify.app.domain.video.VideoMediaIds.isVideo(c.currentMediaItem?.mediaId),
            videoWidth = c.videoSize.width,
            videoHeight = c.videoSize.height,
            videoPixelRatio = c.videoSize.pixelWidthHeightRatio,
            videoRotation = c.videoSize.unappliedRotationDegrees,
            videoMime = videoMimeOf(c),
            audioOnly = audioOnly,
            audioTracks = audioTrackOptions(c),
            textTracks = textTrackOptions(c),
            embeddedCues = embeddedCues,
            canSeek = com.localify.app.domain.video.SeekAvailability.canSeek(
                c.isCommandAvailable(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM), c.playbackState == Player.STATE_READY
            )
        )
    }

    private fun durationOf(c: MediaController, current: Track?): Long =
        c.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: current?.durationMs ?: 0L

    private fun sleepState(): SleepTimer {
        val end = sleepEndsAt
        return when {
            end != null -> SleepTimer.Countdown((end - SystemClock.elapsedRealtime()).coerceAtLeast(0L))
            sleepEndOfTrack -> SleepTimer.EndOfTrack
            else -> SleepTimer.Off
        }
    }

    private fun publishSleep() {
        _state.update { it.copy(sleepTimer = sleepState()) }
    }

    /** Dipanggil tiap tick: menjeda pemutaran saat timer tidur habis / mendekati akhir lagu (akurasi ~1 detik). */
    private fun tickSleepTimer(c: MediaController) {
        val end = sleepEndsAt
        if (end != null) {
            if (SystemClock.elapsedRealtime() >= end) {
                c.pause()
                cancelSleepTimer()
            } else {
                publishSleep()
            }
        } else if (sleepEndOfTrack && c.isPlaying) {
            val duration = c.duration
            if (duration != C.TIME_UNSET && duration - c.currentPosition <= END_OF_TRACK_MARGIN_MS) {
                c.pause()
                cancelSleepTimer()
            }
        }
    }

    private fun startTicker() {
        if (tickerJob?.isActive == true) return
        tickerJob = scope.launch {
            while (isActive) {
                delay(500)
                val c = controller ?: break
                if (c.isPlaying) {
                    _state.update { it.copy(positionMs = c.currentPosition.coerceAtLeast(0L), durationMs = durationOf(c, it.current)) }
                }
                tickSleepTimer(c)
                // Tidak memutar & tanpa timer tidur: berhenti membangunkan proses tiap 500 ms (hemat baterai).
                if (!c.isPlaying && sleepEndsAt == null && !sleepEndOfTrack) break
            }
        }
    }

    private companion object {
        const val END_OF_TRACK_MARGIN_MS = 1_000L
    }
}
