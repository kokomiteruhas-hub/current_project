package com.localify.app.feature.video

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localify.app.data.ai.ModelManager
import com.localify.app.data.subtitle.StartResult
import com.localify.app.data.subtitle.SubStatus
import com.localify.app.data.subtitle.SubtitleManifest
import com.localify.app.data.subtitle.SubtitleScheduler
import com.localify.app.domain.ai.AiSettingsRepository
import com.localify.app.domain.ai.ModelCatalog
import com.localify.app.domain.model.PlaybackState
import com.localify.app.domain.repository.PlaybackController
import com.localify.app.domain.repository.SubtitleRepository
import com.localify.app.domain.subtitle.SubtitleReasons
import com.localify.app.domain.video.SubtitleCue
import com.localify.app.domain.video.SubtitleParser
import com.localify.app.domain.video.SubtitleWriters
import com.localify.app.domain.video.VideoMediaIds
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Lembar AI Subtitle: memulai, memantau, melanjutkan, membatalkan, meninjau/menyunting, dan menyimpan hasil lewat SubtitleRepository yang ada. */
@HiltViewModel
class AiSubtitleViewModel @Inject constructor(
    private val scheduler: SubtitleScheduler,
    private val playback: PlaybackController,
    private val subtitles: SubtitleRepository,
    private val aiSettings: AiSettingsRepository,
    private val models: ModelManager
) : ViewModel() {
    val job: StateFlow<SubtitleManifest?> = scheduler.store.current
    val state: StateFlow<PlaybackState> = playback.state
    val message = MutableStateFlow<String?>(null)
    val defaultLanguage = MutableStateFlow("auto")

    /** Cue pratinjau yang bisa disunting (hanya terisi saat pekerjaan READY). */
    val preview = MutableStateFlow<List<SubtitleCue>>(emptyList())
    private var previewJobId: String? = null

    /** Dipanggil saat lembar dibuka: rekonsiliasi ringan, muat bahasa bawaan, dan pratinjau bila hasil sudah siap. */
    fun onOpen() {
        viewModelScope.launch {
            scheduler.reconcile()
            defaultLanguage.value = aiSettings.observe().first().defaultLanguage
            loadPreviewIfReady()
        }
    }

    private fun loadPreviewIfReady() {
        val m = scheduler.store.refresh() ?: return
        if (m.status == SubStatus.READY && previewJobId != m.jobId) {
            preview.value = scheduler.store.resultText()?.let { SubtitleParser.parse(it) }.orEmpty()
            previewJobId = m.jobId
        }
    }

    fun start(language: String) {
        val s = state.value
        val cur = s.current?.takeIf { s.isVideo && VideoMediaIds.isVideo(it.id) } ?: return
        viewModelScope.launch {
            val videoId = VideoMediaIds.videoIdOf(cur.id)
            val key = subtitles.mediaKeyOf(videoId)
            message.value = when (val r = scheduler.start(videoId, key, cur.title, cur.uri, s.durationMs, language)) {
                StartResult.Started -> null
                StartResult.AiDisabled -> "AI belum diaktifkan. Nyalakan di Pengaturan > Lirik AI."
                StartResult.ModelMissing -> "Model AI belum terpasang (Pengaturan > Lirik AI)."
                StartResult.SlotBusy -> "Masih ada pekerjaan AI Subtitle lain. Selesaikan atau batalkan dulu."
                is StartResult.Blocked -> "Tidak bisa dimulai: " + SubtitleReasons.text(r.reason)
            }
            previewJobId = null
        }
    }

    fun resume() { viewModelScope.launch { if (!scheduler.resume()) message.value = "Belum bisa dilanjutkan: " + SubtitleReasons.text(scheduler.store.refresh()?.reason.orEmpty()) else message.value = null } }
    fun cancel() { viewModelScope.launch { scheduler.cancel() } }
    fun discard() { viewModelScope.launch { scheduler.discard(); preview.value = emptyList(); previewJobId = null } }

    /** Mengubah teks satu baris. Waktu per kata baris itu dibuang (tidak lagi cocok dengan teks); waktu baris tetap. */
    fun editCue(index: Int, text: String) {
        val list = preview.value.toMutableList()
        val c = list.getOrNull(index) ?: return
        val clean = com.localify.app.domain.subtitle.SubtitleSegmenter.sanitize(text)
        list[index] = if (clean == c.text) c else c.copy(text = clean, words = emptyList())
        preview.value = list
    }

    fun deleteCue(index: Int) { preview.value = preview.value.toMutableList().also { if (index in it.indices) it.removeAt(index) } }

    /** Menyimpan hasil sebagai subtitle video (otomatis dipilih) lalu membersihkan pekerjaan. */
    fun save() {
        val m = job.value ?: return
        val cues = preview.value.filter { it.text.isNotBlank() }
        if (cues.isEmpty()) { message.value = "Tidak ada baris untuk disimpan."; return }
        viewModelScope.launch {
            val id = subtitles.import(m.mediaKey, "AI - " + m.title + ".ass", SubtitleWriters.ass(cues))
            if (id == null) { message.value = "Gagal menyimpan subtitle."; return@launch }
            scheduler.discard(); preview.value = emptyList(); previewJobId = null; message.value = null
        }
    }

    val modelName: String get() = ModelCatalog.all.joinToString { it.displayName }
}
