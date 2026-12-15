package com.localify.app.domain.repository

import com.localify.app.domain.model.AudioEffectsState
import com.localify.app.domain.model.EqualizerState
import com.localify.app.domain.model.ListeningStats
import com.localify.app.domain.model.LyricsDocument
import com.localify.app.domain.model.SmartPlaylist
import com.localify.app.domain.model.Track
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

interface LyricsRepository {
    /** null = tidak ada lirik tersimpan untuk lagu ini. */
    fun observe(songId: String): Flow<LyricsDocument?>

    /** Membaca file LRC pilihan pengguna dan menyimpannya. false bila file tidak valid/terlalu besar. */
    suspend fun importFromUri(songId: String, uri: String): Boolean

    /** Impor file LRC dengan aturan penulisan 6.3. Lirik USER_EDITED hanya diganti bila confirmedOverwrite = true. */
    suspend fun importWithRules(songId: String, uri: String, confirmedOverwrite: Boolean): ImportResult

    /** Teks LRC mentah untuk diedit. null = belum ada lirik. */
    suspend fun getLrcText(songId: String): String?

    /** Asal lirik (FILE / MANUAL_IMPORT / USER_EDITED ...). null = belum ada lirik. */
    fun observeOrigin(songId: String): Flow<String?>

    /** true bila ada backupLrcText yang bisa dipulihkan lewat [undoReplace]. */
    fun observeHasBackup(songId: String): Flow<Boolean>

    /** Tulis lirik ke lokasi pilihan pengguna (SAF). false bila tidak ada lirik atau gagal menulis. */
    suspend fun exportLrc(songId: String, uri: String): Boolean

    /** Simpan hasil edit pengguna (origin USER_EDITED). false bila teks tidak valid. */
    suspend fun saveEdited(songId: String, lrcText: String): Boolean

    /**
     * Simpan lirik hasil AI (origin AI_GENERATED) sesuai aturan 6.3. Baris FILE / MANUAL_IMPORT / USER_EDITED
     * hanya diganti bila [confirmedReplace] = true (teks lama masuk backupLrcText). Baris AI boleh diganti.
     */
    suspend fun saveAiGenerated(
        songId: String,
        document: LyricsDocument,
        meta: AiLyricsMeta,
        confirmedReplace: Boolean = false
    ): WriteResult

    /**
     * Urungkan penggantian lirik: menukar teks aktif dengan backupLrcText dan asalnya dengan baseOrigin.
     * Dipanggil lagi = mengulang. false bila tidak ada backup. Catatan: bila baris tadinya FILE,
     * tautan sourceUri tidak dipulihkan.
     */
    suspend fun undoReplace(songId: String): Boolean
}

interface DiscoveryRepository {
    fun observeSmartPlaylist(type: SmartPlaylist): Flow<List<Track>>
    suspend fun recommendations(limit: Int): List<Track>

    /** Antrean "radio lokal": lagu seed + lagu mirip dari perpustakaan (artis/album/genre/dekade). */
    suspend fun buildRadio(seedSongId: String, size: Int): List<Track>

    suspend fun smartShuffle(tracks: List<Track>): List<Track>
}

interface StatsRepository {
    /** [sinceMs] = batas waktu bawah (epoch ms); 0 = semua. */
    fun observeStats(sinceMs: Long): Flow<ListeningStats>
}

interface SettingsRepository {
    fun observeCrossfadeSeconds(): Flow<Int>
    suspend fun setCrossfadeSeconds(seconds: Int)

    /** Durasi fade saat putar/jeda (ms); 0 = mati. */
    fun observePlayPauseFadeMs(): Flow<Int>
    suspend fun setPlayPauseFadeMs(ms: Int)

    /** Putar otomatis saat speaker/headset Bluetooth tersambung. Default false. */
    fun observeBluetoothAutoPlay(): Flow<Boolean>
    suspend fun setBluetoothAutoPlay(enabled: Boolean)

    /** "Temukan media otomatis" (MediaStore). Default false; izin media diminta saat dinyalakan. */
    fun observeMediaStoreEnabled(): Flow<Boolean>
    suspend fun setMediaStoreEnabled(enabled: Boolean)

    /** "Temukan video otomatis" (MediaStore, Phase 9.1). Default false; izin video diminta saat dinyalakan. */
    fun observeMediaStoreVideoEnabled(): Flow<Boolean>
    suspend fun setMediaStoreVideoEnabled(enabled: Boolean)

    /** Saklar global "Sertakan Folder Tersembunyi dan .nomedia" untuk pemindaian SAF. Default false (perilaku D4 lama). */
    fun observeScanIncludeHidden(): Flow<Boolean>
    suspend fun setScanIncludeHidden(enabled: Boolean)

    /** Tampilan dan urutan tab Video (satu pengaturan untuk seluruh tab; disimpan, tanpa migrasi). */
    fun observeVideoViewMode(): Flow<String?>
    suspend fun setVideoViewMode(stored: String)
    fun observeVideoSortKey(): Flow<String?>
    fun observeVideoSortDescending(): Flow<Boolean>
    suspend fun setVideoSort(stored: String, descending: Boolean)

    /** Skala pemutar video, satu pengaturan global yang diingat. */
    fun observeVideoScaleMode(): Flow<String?>
    fun observeVideoAspect(): Flow<String?>
    suspend fun setVideoScale(mode: String, aspect: String)

    /** Header rekomendasi Home (tampil, geser otomatis, interval, gerak gambar); disimpan di app_settings. */
    /** Visualizer di layar Sedang Diputar: gaya dan intensitas. */
    fun observeVisualizer(player: com.localify.app.domain.playback.VisualizerPlayer): Flow<com.localify.app.domain.playback.VisualizerSettings>
    suspend fun setVisualizer(player: com.localify.app.domain.playback.VisualizerPlayer, settings: com.localify.app.domain.playback.VisualizerSettings)
    /** Gaya terakhir yang aktif (untuk ketuk ON/OFF ikon Visualizer) dan penulisan GAYA saja (field lain tidak disentuh). */
    fun observeVisualizerLastStyle(player: com.localify.app.domain.playback.VisualizerPlayer): Flow<com.localify.app.domain.playback.VisualizerStyle?>
    suspend fun setVisualizerLastStyle(player: com.localify.app.domain.playback.VisualizerPlayer, style: com.localify.app.domain.playback.VisualizerStyle)
    suspend fun setVisualizerStyle(player: com.localify.app.domain.playback.VisualizerPlayer, style: com.localify.app.domain.playback.VisualizerStyle)

    /** Spasial 3D (surround virtual buatan Localify). */
    fun observeSurroundLevel(): Flow<com.localify.app.domain.playback.SurroundLevel>
    suspend fun setSurroundLevel(level: com.localify.app.domain.playback.SurroundLevel)

    /** Smart Volume (ReplayGain): mode dan ruang naik. */
    fun observeReplayGain(): Flow<com.localify.app.domain.audio.ReplayGainSettings>
    suspend fun setReplayGain(settings: com.localify.app.domain.audio.ReplayGainSettings)

    /** Seek presisi dan lompatan ketuk dua kali pada video. */
    fun observeVideoSeek(): Flow<com.localify.app.domain.video.VideoSeekSettings>
    suspend fun setVideoSeek(settings: com.localify.app.domain.video.VideoSeekSettings)

    fun observeHomeHeader(): Flow<com.localify.app.domain.home.HomeHeaderSettings>

    /** Gesture video yang dapat dimatikan satu per satu dan sensitivitas seek geser (bawaan: semua hidup, Normal). */
    fun observeVideoGestures(): Flow<com.localify.app.domain.video.VideoGestureSettings>
    suspend fun setVideoGestures(settings: com.localify.app.domain.video.VideoGestureSettings)

    /** Audio video: mode stereo dan dekoder software (global), serta sinkronisasi audio per video (ms). */
    fun observeVideoStereoMode(): Flow<Int>
    suspend fun setVideoStereoMode(mode: Int)
    fun observeVideoAudioSw(): Flow<Boolean>
    suspend fun setVideoAudioSw(enabled: Boolean)
    fun observeVideoDecoderSw(): Flow<Boolean>
    suspend fun setVideoDecoderSw(enabled: Boolean)
    fun observeVideoAudioSync(videoId: String): Flow<Int>
    suspend fun setVideoAudioSync(videoId: String, ms: Int)

    /** Audio eksternal per video (null = tidak ada); disimpan per videoId di app_settings. */
    fun observeVideoExternalAudio(videoId: String): Flow<com.localify.app.domain.video.ExternalAudio?>
    suspend fun setVideoExternalAudio(videoId: String, audio: com.localify.app.domain.video.ExternalAudio?)

    /** Saklar immersive per halaman (bawaan mati). */
    fun observeImmersive(): Flow<com.localify.app.domain.ui.ImmersiveSettings>
    suspend fun setImmersive(settings: com.localify.app.domain.ui.ImmersiveSettings)
    suspend fun setHomeHeader(settings: com.localify.app.domain.home.HomeHeaderSettings)

    /** Pengaturan Media Feed. */
    fun observeMediaFeed(): Flow<com.localify.app.domain.feed.MediaFeedSettings>
    suspend fun setMediaFeed(settings: com.localify.app.domain.feed.MediaFeedSettings)

    /** Riwayat tampil rekomendasi header (teks); null bila belum ada. */
    suspend fun getFeaturedHistory(): String?
    suspend fun setFeaturedHistory(value: String)

    /** Folder yang diblokir dari rekomendasi header; mengubah satu folder tidak menyentuh yang lain. */
    fun observeSubtitleStyle(): Flow<com.localify.app.domain.video.SubtitleStyle>
    suspend fun setSubtitleStyle(style: com.localify.app.domain.video.SubtitleStyle)

    fun observeFeaturedBlockedFolders(): Flow<Set<String>>
    suspend fun setFeaturedFolderAllowed(key: String, allowed: Boolean)
}

interface EqualizerController {
    /** Efek tambahan: Bass (digital Localify), Spasial (Virtualizer), Penguat volume. */
    val effects: StateFlow<AudioEffectsState>
    fun setBassEnabled(enabled: Boolean)
    fun setBassStrength(strength: Int)
    fun setSpatialEnabled(enabled: Boolean)
    fun setSpatialStrength(strength: Int)
    fun setSpatialMode(mode: Int)
    fun setLoudnessEnabled(enabled: Boolean)
    fun setLoudnessGainMb(gainMillibel: Int)

    val state: StateFlow<EqualizerState>
    fun setEnabled(enabled: Boolean)
    fun setBandLevel(index: Int, levelMillibel: Int)
    fun usePreset(index: Int)
    /** Semua band ke 0 dB; status ON/OFF EQ dan efek lain tidak berubah. */
    fun resetBands()
    /** Menulis perubahan band yang tertunda ke penyimpanan sekarang (dipanggil saat slider dilepas). */
    fun commitBands()
    /** Saklar induk "Efek suara". */
    fun setMasterEnabled(enabled: Boolean)
    /** "Pertahankan keras suara": preamp EQ lebih ringan. */
    fun setKeepLoudness(enabled: Boolean)
}
