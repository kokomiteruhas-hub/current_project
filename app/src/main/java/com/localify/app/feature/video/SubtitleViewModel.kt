package com.localify.app.feature.video

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localify.app.data.kanji.KanjiDictionaryManager
import com.localify.app.data.local.SettingKeys
import com.localify.app.data.local.dao.SettingsDao
import com.localify.app.data.local.entity.AppSetting
import com.localify.app.domain.lyrics.KanjiReader
import com.localify.app.domain.lyrics.KanjiReadings
import com.localify.app.domain.lyrics.MorphKanjiReader
import com.localify.app.domain.model.PlaybackState
import com.localify.app.domain.repository.ImportedSubtitle
import com.localify.app.domain.repository.LYRICS_SUBTITLE_KEY
import com.localify.app.domain.repository.LinkedSong
import com.localify.app.domain.repository.SongSuggestion
import com.localify.app.domain.repository.PlaybackController
import com.localify.app.domain.repository.SettingsRepository
import com.localify.app.domain.repository.SubtitleRepository
import com.localify.app.domain.repository.SubtitleSelection
import com.localify.app.domain.video.SecondarySubtitle
import com.localify.app.domain.video.SubtitleCue
import com.localify.app.domain.video.SubtitleStyle
import com.localify.app.domain.video.VideoMediaIds
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import javax.inject.Inject

/** Subtitle untuk video yang sedang diputar: sumber (impor/tertanam), pilihan tersimpan per video, offset, dan gaya global. */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class SubtitleViewModel @Inject constructor(
    private val playback: PlaybackController,
    private val repository: SubtitleRepository,
    private val settings: SettingsRepository,
    private val settingsDao: SettingsDao,
    private val kanjiDictionary: KanjiDictionaryManager,
    @ApplicationContext private val context: Context
) : ViewModel() {
    val state: StateFlow<PlaybackState> = playback.state

    private val videoId: StateFlow<String?> = playback.state
        .map { s -> s.current?.id?.takeIf { s.isVideo && VideoMediaIds.isVideo(it) }?.let { VideoMediaIds.videoIdOf(it) } }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val mediaKey: StateFlow<String?> = videoId.mapLatest { id -> id?.let { repository.mediaKeyOf(it) } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val imported: StateFlow<List<ImportedSubtitle>> = mediaKey.flatMapLatest { k -> k?.let { repository.observeImported(it) } ?: flowOf(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val selection: StateFlow<SubtitleSelection> = mediaKey.flatMapLatest { k -> k?.let { repository.observeSelection(it) } ?: flowOf(SubtitleSelection()) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, SubtitleSelection())

    val style: StateFlow<SubtitleStyle> = settings.observeSubtitleStyle()
        .stateIn(viewModelScope, SharingStarted.Eagerly, SubtitleStyle())

    /** Lagu tertaut (dikonfirmasi) untuk video ini; lirik tersinkronnya bisa jadi subtitle. */
    val linkedSong: StateFlow<LinkedSong?> = mediaKey.flatMapLatest { k -> k?.let { repository.observeLinkedSong(it) } ?: flowOf(null) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val suggestionTick = MutableStateFlow(0)

    /** Usulan lagu otomatis yang menunggu konfirmasi pengguna. */
    val suggestion: StateFlow<SongSuggestion?> = combine(videoId, mediaKey, linkedSong, suggestionTick) { v, k, l, _ -> Triple(v, k, l) }
        .mapLatest { (v, k, l) -> if (v == null || k == null || l != null) null else runCatching { repository.suggestSong(v, k) }.getOrNull() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Baris subtitle terpilih: subtitle impor, atau lirik lagu tertaut (kosong bila mati atau memakai trek tertanam). */
    val cues: StateFlow<List<SubtitleCue>> = combine(selection, linkedSong) { sel, linked ->
        when {
            !sel.enabled -> Pair(null, null)
            sel.subtitleId != null -> Pair(sel.subtitleId, null)
            sel.embeddedKey == LYRICS_SUBTITLE_KEY && linked?.synced == true -> Pair(null, linked.songKey)
            else -> Pair(null, null)
        }
    }.distinctUntilChanged()
        .mapLatest { (id, songKey) -> if (id != null) repository.loadCues(id) else if (songKey != null) repository.lyricsCues(songKey) else emptyList() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val secondaryRaw: StateFlow<String?> = mediaKey.flatMapLatest { k -> k?.let { repository.observeSecondary(it) } ?: flowOf(null) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Pilihan subtitle kedua tersimpan (untuk menandai baris di dialog), tanpa memperhatikan duplikat dengan yang utama. */
    val secondaryPick: StateFlow<SecondarySubtitle.Choice?> = secondaryRaw.map { SecondarySubtitle.decode(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Baris subtitle kedua yang aktif; kosong bila mati, sama dengan subtitle utama, atau lirik tanpa waktu. */
    val secondaryCues: StateFlow<List<SubtitleCue>> = combine(secondaryPick, selection, linkedSong) { pick, sel, linked ->
        val eff = SecondarySubtitle.effective(pick, sel.subtitleId.takeIf { sel.enabled }, sel.enabled && sel.embeddedKey == LYRICS_SUBTITLE_KEY)
        when {
            eff == null -> Pair(null, null)
            eff.subtitleId != null -> Pair(eff.subtitleId, null)
            eff.lyrics && linked?.synced == true -> Pair(null, linked.songKey)
            else -> Pair(null, null)
        }
    }.distinctUntilChanged()
        .mapLatest { (id, songKey) -> if (id != null) repository.loadCues(id) else if (songKey != null) repository.lyricsCues(songKey) else emptyList() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun selectSecondaryImported(id: Long) = saveSecondary(SecondarySubtitle.encodeImported(id))
    fun selectSecondaryLyrics() = saveSecondary(SecondarySubtitle.LYRICS)
    fun clearSecondary() = saveSecondary(null)

    private fun saveSecondary(value: String?) {
        val k = mediaKey.value ?: return
        viewModelScope.launch { repository.setSecondary(k, value) }
    }

    /** Mode Karaoke (global). Hanya cara menggambar: baris subtitle dan waktunya tidak disentuh. */
    val karaoke: StateFlow<Boolean> = settingsDao.observe(SettingKeys.VIDEO_SUBTITLE_KARAOKE).map { it == "1" }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** Renderer Karaoke bersama (Lompat/Halus): kunci global yang sama dengan Music Lyrics. */
    val karaokeRenderer: StateFlow<com.localify.app.domain.lyrics.KaraokeRenderer> = settingsDao.observe(SettingKeys.KARAOKE_RENDERER).map { com.localify.app.domain.lyrics.KaraokeRenderer.fromStored(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, com.localify.app.domain.lyrics.KaraokeRenderer.JUMP)
    fun setKaraokeRenderer(r: com.localify.app.domain.lyrics.KaraokeRenderer) { viewModelScope.launch { settingsDao.put(AppSetting(SettingKeys.KARAOKE_RENDERER, r.stored)) } }

    /** Romaji Jepang di bawah subtitle (global, bawaan mati). */
    val romajiStyle: StateFlow<com.localify.app.domain.video.RomajiStyle> = settingsDao.observe(SettingKeys.VIDEO_SUBTITLE_ROMANIZE).map { com.localify.app.domain.video.RomajiStyle.fromStored(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, com.localify.app.domain.video.RomajiStyle.OFF)

    /** Subtitle terpilih punya waktu per kata (Karaoke hanya berefek bila true). */
    val hasWordTiming: StateFlow<Boolean> = cues.map { list -> list.any { it.words.isNotEmpty() } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val _kanjiReader = MutableStateFlow<KanjiReader>(KanjiReadings)

    /** Pembaca kanji untuk Romaji: kamus lengkap bila terpasang, selain itu kamus kecil bawaan (sama dengan Romaji lirik). */
    val kanjiReader: StateFlow<KanjiReader> = _kanjiReader
    private var loadedTokenizer: com.localify.app.domain.lyrics.MorphTokenizer? = null

    /** Ekspor subtitle impor ke .srt (UTF-8) lewat Uri dari CreateDocument. Hanya membaca subtitle tersimpan (format ASS internal tidak berubah); gagal menulis -> pesan galat. */
    fun exportSrt(subtitleId: Long, uri: Uri) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val text = com.localify.app.domain.video.SubtitleWriters.srt(repository.loadCues(subtitleId))
                    if (text.isBlank()) false
                    else context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(text.toByteArray(Charsets.UTF_8)); true } ?: false
                }.getOrDefault(false)
            }
            message.value = if (ok) null else "Gagal mengekspor .srt."
            if (ok) android.widget.Toast.makeText(context, "Subtitle diekspor (.srt)", android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    fun setKaraoke(on: Boolean) { viewModelScope.launch { settingsDao.put(AppSetting(SettingKeys.VIDEO_SUBTITLE_KARAOKE, if (on) "1" else "0")) } }
    fun setRomajiStyle(style: com.localify.app.domain.video.RomajiStyle) { viewModelScope.launch { settingsDao.put(AppSetting(SettingKeys.VIDEO_SUBTITLE_ROMANIZE, style.stored)) } }

    /** Posisi aktual pemutar (bukan nilai 500 ms di state) untuk menyorot kata dengan halus; dibaca per frame hanya saat Karaoke aktif. */
    fun livePositionMs(): Long = playback.currentPositionMs()

    val message = MutableStateFlow<String?>(null)

    init {
        // Kamus kanji dimuat hanya saat Romaji dinyalakan.
        viewModelScope.launch {
            romajiStyle.collect { style ->
                if (style == com.localify.app.domain.video.RomajiStyle.OFF) return@collect
                val tokenizer = kanjiDictionary.tokenizer()
                if (tokenizer !== loadedTokenizer) {
                    loadedTokenizer = tokenizer
                    _kanjiReader.value = if (tokenizer != null) MorphKanjiReader(tokenizer) else KanjiReadings
                }
            }
        }
        // Menyelaraskan trek tertanam di pemutar dengan pilihan tersimpan (dan mematikannya bila memakai subtitle impor atau mati).
        viewModelScope.launch {
            combine(selection, videoId, playback.state.map { s -> s.textTracks.map { it.key to it.selected } }.distinctUntilChanged()) { sel, vid, tracks ->
                if (vid == null) return@combine
                val desired = if (sel.enabled && sel.embeddedKey != LYRICS_SUBTITLE_KEY) sel.embeddedKey else null
                val current = tracks.firstOrNull { it.second }?.first
                if (desired != current) playback.selectTextTrack(desired)
            }.collect { }
        }
    }

    fun selectOff() = save(null, null, false)
    fun selectImported(id: Long) = save(id, null, true)
    fun selectEmbedded(key: String) = save(null, key, true)
    fun selectLyrics() = save(null, LYRICS_SUBTITLE_KEY, true)

    fun confirmSuggestion() {
        val k = mediaKey.value ?: return
        val s = suggestion.value ?: return
        viewModelScope.launch { repository.linkSong(k, s.songKey) }
    }

    fun rejectSuggestion() {
        val k = mediaKey.value ?: return
        val s = suggestion.value ?: return
        viewModelScope.launch { repository.rejectSong(k, s.songKey); suggestionTick.value++ }
    }

    val searchResults = MutableStateFlow<List<SongSuggestion>>(emptyList())

    fun searchSongs(query: String) {
        viewModelScope.launch { searchResults.value = runCatching { repository.searchSongs(query) }.getOrDefault(emptyList()) }
    }

    fun linkManually(songKey: String) {
        val k = mediaKey.value ?: return
        viewModelScope.launch { repository.linkSong(k, songKey); searchResults.value = emptyList() }
    }

    fun unlinkSong() {
        val k = mediaKey.value ?: return
        viewModelScope.launch { repository.unlinkSong(k); suggestionTick.value++ }
    }

    private fun save(subtitleId: Long?, embeddedKey: String?, enabled: Boolean) {
        val k = mediaKey.value ?: return
        viewModelScope.launch { repository.select(k, subtitleId, embeddedKey, enabled) }
    }

    fun shiftOffset(deltaMs: Long) {
        val k = mediaKey.value ?: return
        val s = selection.value
        val embedded = s.subtitleId == null && s.embeddedKey != null && s.embeddedKey != LYRICS_SUBTITLE_KEY
        // Trek tertanam: pemutar hanya mengirim "baris sekarang" tanpa waktu, jadi hanya penundaan (0..+5 dtk) yang mungkin.
        val next = if (embedded) (s.offsetMs + deltaMs).coerceIn(0L, EMBEDDED_MAX_DELAY_MS) else s.offsetMs + deltaMs
        viewModelScope.launch { repository.setOffset(k, next) }
    }

    /**
     * Lompat ke awal baris subtitle berikutnya (+1) atau sebelumnya (-1) untuk subtitle impor dan lirik. Mengembalikan false bila tidak ada daftar
     * baris (mis. subtitle tertanam: pemutar hanya memberi teks yang sedang tampil), sehingga tidak ada tujuan lompat.
     */
    fun jumpCue(direction: Int): Boolean {
        val list = cues.value
        if (list.isEmpty()) return false
        val off = selection.value.offsetMs
        val now = playback.state.value.positionMs - off
        val target = if (direction > 0) list.firstOrNull { it.startMs > now + 300 } else (list.lastOrNull { it.startMs < now - 1200 } ?: list.firstOrNull())
        target?.let { playback.seekTo((it.startMs + off).coerceAtLeast(0L)) }
        return true
    }

    /** Menyimpan gaya hasil gestur (posisi/ukuran) lalu melepas gaya sementara setelah tersimpan. */
    fun commitStyle(s: SubtitleStyle) {
        viewModelScope.launch {
            settings.setSubtitleStyle(s)
            kotlinx.coroutines.delay(200)
            VideoUi.subtitleStyleOverride.value = null
        }
    }

    fun resetOffset() {
        val k = mediaKey.value ?: return
        viewModelScope.launch { repository.setOffset(k, 0L) }
    }

    fun delete(id: Long) {
        val k = mediaKey.value ?: return
        viewModelScope.launch { repository.delete(k, id) }
    }

    fun setStyle(style: SubtitleStyle) { viewModelScope.launch { settings.setSubtitleStyle(style) } }

    /** Membaca berkas pilihan pengguna (pemilih berkas, tanpa izin tambahan), menguraikannya, dan menyimpannya. */
    fun import(uri: Uri) {
        val k = mediaKey.value ?: return
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@runCatching "Gagal membaca berkas."
                    if (bytes.size > MAX_BYTES) return@runCatching "Berkas terlalu besar (maks. 5 MB)."
                    val text = decode(bytes)
                    val name = (if (uri.scheme == "file") uri.lastPathSegment else context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                        if (c.moveToFirst()) c.getString(0) else null
                    }) ?: "subtitle"
                    val id = repository.import(k, name, text)
                    if (id == null) "Tidak ada baris subtitle yang valid di berkas ini (butuh .srt, .vtt, .ass/.ssa, atau .smi)." else ""
                }.getOrElse { "Gagal membaca berkas." }
            }
            message.value = result.takeIf { it.isNotEmpty() }
        }
    }

    /** UTF-16 (BOM atau tanpa BOM), UTF-8 bila sah; selain itu Windows-1252/Latin-1 (subtitle lama). */
    private fun decode(bytes: ByteArray): String = com.localify.app.domain.video.SubtitleText.decode(bytes)

    private companion object { const val MAX_BYTES = 5 * 1024 * 1024; const val EMBEDDED_MAX_DELAY_MS = 5_000L }
}
