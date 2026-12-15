package com.localify.app.feature.player

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localify.app.data.repository.LyricsViewSettings
import com.localify.app.domain.lyrics.LyricsAlign
import com.localify.app.domain.lyrics.LyricsMode
import com.localify.app.domain.model.LyricsDocument
import com.localify.app.domain.repository.ImportResult
import com.localify.app.domain.repository.LyricsRepository
import com.localify.app.domain.repository.PlaybackController
import dagger.hilt.android.lifecycle.HiltViewModel
import com.localify.app.data.ai.LyricsJobScheduler
import com.localify.app.data.ai.ModelManager
import com.localify.app.data.kanji.KanjiDictionaryManager
import com.localify.app.domain.lyrics.KanjiReader
import com.localify.app.domain.lyrics.KanjiReadings
import com.localify.app.domain.lyrics.MorphKanjiReader
import com.localify.app.domain.lyrics.MorphTokenizer
import com.localify.app.domain.ai.AiLyricsButton
import com.localify.app.domain.ai.AiLyricsButtonState
import com.localify.app.domain.ai.AiSettings
import com.localify.app.domain.ai.AiSettingsRepository
import com.localify.app.domain.ai.LyricsJob
import com.localify.app.domain.ai.LyricsJobRepository
import com.localify.app.domain.ai.ModelCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class LyricsViewModel @Inject constructor(
    private val controller: PlaybackController,
    private val repository: LyricsRepository,
    private val aiSettings: AiSettingsRepository,
    private val aiJobs: LyricsJobRepository,
    private val models: ModelManager,
    private val scheduler: LyricsJobScheduler,
    private val viewSettings: LyricsViewSettings,
    private val kanjiDictionary: KanjiDictionaryManager
) : ViewModel() {
    /** Lirik lagu yang sedang diputar; mengikuti pergantian lagu. null = tidak ada. */
    val lyrics: StateFlow<LyricsDocument?> = controller.state
        .map { it.current?.id }
        .distinctUntilChanged()
        .flatMapLatest { id -> if (id == null) flowOf<LyricsDocument?>(null) else repository.observe(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Asal lirik lagu yang sedang diputar; null = belum ada lirik. */
    val origin: StateFlow<String?> = controller.state
        .map { it.current?.id }
        .distinctUntilChanged()
        .flatMapLatest { id -> if (id == null) flowOf<String?>(null) else repository.observeOrigin(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    /** true bila lirik lagu ini punya backup yang bisa dikembalikan ("Urungkan"). */
    val hasBackup: StateFlow<Boolean> = controller.state
        .map { it.current?.id }
        .distinctUntilChanged()
        .flatMapLatest { id -> if (id == null) flowOf(false) else repository.observeHasBackup(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    private val refreshTick = MutableStateFlow(0)

    /** Keadaan tombol "Buat lirik (AI)" untuk lagu yang sedang diputar. */
    val aiButton: StateFlow<AiLyricsButtonState> = combine(
        origin,
        aiSettings.observe(),
        controller.state
            .map { it.current?.id }
            .distinctUntilChanged()
            .flatMapLatest { id -> if (id == null) flowOf<LyricsJob?>(null) else aiJobs.observeLatest(id) },
        refreshTick
    ) { o, s, j, _ -> AiInputs(o, s, j) }
        .map { input ->
            val installed = withContext(Dispatchers.IO) { isModelInstalled(input.settings) }
            AiLyricsButton.from(input.origin, input.settings.enabled, installed, input.job)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AiLyricsButtonState.Hidden)

    private class AiInputs(val origin: String?, val settings: AiSettings, val job: LyricsJob?)

    private suspend fun isModelInstalled(settings: AiSettings): Boolean {
        val spec = ModelCatalog.byId(settings.activeModelId) ?: return false
        return models.installedFile(spec) != null
    }

    /** Rata teks lirik (global; bawaan tengah). */
    val align: StateFlow<LyricsAlign> = viewSettings.observeAlign()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LyricsAlign.CENTER)

    /** Geser waktu lirik lagu yang sedang diputar (ms; positif = lirik muncul lebih lambat). */
    val offsetMs: StateFlow<Long> = controller.state
        .map { it.current?.id }
        .distinctUntilChanged()
        .flatMapLatest { id -> if (id == null) flowOf(0L) else viewSettings.observeOffsetMs(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)

    /** Tampilkan lirik dalam huruf latin (global; bawaan mati). Hanya tampilan, teks tersimpan tidak berubah. */
    val romanize: StateFlow<Boolean> = viewSettings.observeRomanize()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    /** Mode tampilan lirik (Biasa atau Karaoke). Hanya tampilan; lirik dan timestamp tidak berubah. */
    val mode: StateFlow<LyricsMode> = viewSettings.observeMode()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LyricsMode.NORMAL)

    fun setMode(value: LyricsMode) {
        viewModelScope.launch { viewSettings.setMode(value) }
    }

    /** Renderer Karaoke bersama (Lompat/Halus), pengaturan global yang sama dengan Video Subtitle. */
    val karaokeRenderer: StateFlow<com.localify.app.domain.lyrics.KaraokeRenderer> = viewSettings.observeKaraokeRenderer()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), com.localify.app.domain.lyrics.KaraokeRenderer.JUMP)

    fun setKaraokeRenderer(value: com.localify.app.domain.lyrics.KaraokeRenderer) {
        viewModelScope.launch { viewSettings.setKaraokeRenderer(value) }
    }

    /** Posisi aktual pemutar (bukan nilai 500 ms di state) untuk Karaoke per kata; dibaca per frame hanya saat Karaoke aktif. */
    fun livePositionMs(): Long = controller.currentPositionMs()

    private val _kanjiReader = MutableStateFlow<KanjiReader>(KanjiReadings)

    /** Pembaca kanji untuk Romaji: kamus lengkap bila terpasang dan sudah dimuat, selain itu kamus kecil bawaan. */
    val kanjiReader: StateFlow<KanjiReader> = _kanjiReader
    private var loadedTokenizer: MorphTokenizer? = null

    /**
     * Memuat kamus lengkap (bila terpasang) di latar dan menggantikan pembaca kanji saat siap. Pemuatan pertama berat;
     * sebelum selesai tampilan memakai kamus kecil. Aman dipanggil berulang (instance hanya diganti bila berubah).
     */
    fun refreshKanjiReader() {
        viewModelScope.launch {
            val tokenizer = kanjiDictionary.tokenizer()
            if (tokenizer !== loadedTokenizer) {
                loadedTokenizer = tokenizer
                _kanjiReader.value = if (tokenizer != null) MorphKanjiReader(tokenizer) else KanjiReadings
            }
        }
    }

    fun setRomanize(enabled: Boolean) {
        viewModelScope.launch { viewSettings.setRomanize(enabled) }
    }

    fun setAlign(value: LyricsAlign) {
        viewModelScope.launch { viewSettings.setAlign(value) }
    }

    fun adjustOffset(songId: String, deltaMs: Long) {
        viewModelScope.launch { viewSettings.adjustOffsetMs(songId, deltaMs) }
    }

    fun setOffset(songId: String, ms: Long) {
        viewModelScope.launch { viewSettings.setOffsetMs(songId, ms) }
    }

    fun resetOffset(songId: String) {
        viewModelScope.launch { viewSettings.setOffsetMs(songId, 0L) }
    }

    private val _importFailed = MutableStateFlow(false)
    val importFailed: StateFlow<Boolean> = _importFailed

    private val _pendingImport = MutableStateFlow<Uri?>(null)
    val pendingImport: StateFlow<Uri?> = _pendingImport

    fun import(songId: String, uri: Uri) {
        viewModelScope.launch {
            when (repository.importWithRules(songId, uri.toString(), confirmedOverwrite = false)) {
                ImportResult.IMPORTED -> _importFailed.value = false
                ImportResult.INVALID -> _importFailed.value = true
                ImportResult.NEEDS_CONFIRMATION -> {
                    _importFailed.value = false
                    _pendingImport.value = uri
                }
            }
        }
    }

    fun confirmPendingImport(songId: String) {
        val uri = _pendingImport.value ?: return
        _pendingImport.value = null
        viewModelScope.launch {
            val hasil = repository.importWithRules(songId, uri.toString(), confirmedOverwrite = true)
            _importFailed.value = hasil != ImportResult.IMPORTED
        }
    }

    fun cancelPendingImport() {
        _pendingImport.value = null
    }

    private val _editText = MutableStateFlow<String?>(null)
    val editText: StateFlow<String?> = _editText

    private val _saveFailed = MutableStateFlow(false)
    val saveFailed: StateFlow<Boolean> = _saveFailed

    fun loadForEdit(songId: String) {
        viewModelScope.launch {
            _saveFailed.value = false
            _editText.value = repository.getLrcText(songId) ?: ""
        }
    }

    fun saveEdit(songId: String, text: String) {
        viewModelScope.launch {
            val ok = repository.saveEdited(songId, text)
            _saveFailed.value = !ok
            if (ok) _editText.value = null
        }
    }

    fun closeEdit() {
        _editText.value = null
        _saveFailed.value = false
    }

    private val _exportResult = MutableStateFlow<Boolean?>(null)
    val exportResult: StateFlow<Boolean?> = _exportResult

    fun export(songId: String, uri: Uri) {
        viewModelScope.launch {
            _exportResult.value = null
            _exportResult.value = repository.exportLrc(songId, uri.toString())
        }
    }

    /** Segarkan status model (mis. setelah memasang model di Pengaturan). */
    fun refreshAi() {
        refreshTick.value = refreshTick.value + 1
    }

    /** Antre pembuatan lirik AI untuk lagu ini; hasil dan alasan penolakan terlihat lewat [aiButton]. */
    fun generateAi(songId: String, confirmedReplace: Boolean = false) {
        viewModelScope.launch { scheduler.enqueue(songId, confirmedReplace) }
    }

    /** Mengembalikan lirik sebelum diganti (tukar dengan backup). Dipanggil lagi = mengulang. */
    fun undoReplace(songId: String) {
        viewModelScope.launch { repository.undoReplace(songId) }
    }

    /** Membatalkan seluruh antrean lirik AI. */
    fun cancelAi() {
        viewModelScope.launch { scheduler.cancelAll() }
    }

    fun clearExportResult() {
        _exportResult.value = null
    }
}
