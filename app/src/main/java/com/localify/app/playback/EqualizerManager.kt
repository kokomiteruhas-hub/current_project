package com.localify.app.playback

import android.media.AudioFormat
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import android.os.Build
import com.localify.app.data.local.SettingKeys
import com.localify.app.data.local.dao.SettingsDao
import com.localify.app.data.local.entity.AppSetting
import com.localify.app.domain.model.AudioEffectsState
import com.localify.app.domain.model.EffectState
import com.localify.app.domain.model.EqualizerBand
import com.localify.app.domain.model.EqualizerState
import com.localify.app.domain.model.EqualizerStatus
import com.localify.app.domain.playback.AttachGate
import com.localify.app.domain.playback.AudioEffectLevels
import com.localify.app.domain.playback.EffectGating
import com.localify.app.domain.playback.EqHeadroom
import com.localify.app.domain.playback.EqPrefs
import com.localify.app.domain.playback.SpatialMode
import com.localify.app.domain.repository.EqualizerController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Equalizer sistem (android.media.audiofx.Equalizer) beserta efek tambahan (Spasial/Virtualizer, Penguat volume) yang menempel pada sesi audio
 * ExoPlayer di MusicService, dan pengatur Bass digital + preamp EQ di jalur ExoPlayer ([DigitalBassProcessor]).
 *
 * Bass hanyalah SATU lapisan: filter low-shelf digital Localify. Tidak ada lagi dorongan band EQ otomatis maupun Dynamic Bass Boost sistem, dan Bass tidak
 * pernah menyalakan atau mengubah Equalizer. Equalizer dan Bass punya status, kekuatan, dan penyimpanan masing-masing.
 *
 * Preamp: Equalizer sistem berada setelah AudioTrack dan tidak punya preamp; bila ada band yang dinaikkan, preamp digital negatif dipasang di jalur ExoPlayer dari
 * respons gabungan band ([EqHeadroom]). Saklar induk "Efek suara" menahan SEMUA efek Localify sementara tanpa mengubah pilihan masing-masing.
 * Nilai band yang tampil adalah nilai yang benar-benar diterima driver (dibaca ulang setelah ditulis).
 */
@Singleton
class EqualizerManager @Inject constructor(
    private val settingsDao: SettingsDao,
    private val digitalBass: DigitalBassProcessor,
    private val virtualSurround: VirtualSurroundProcessor
) : EqualizerController {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(EqualizerState())
    override val state: StateFlow<EqualizerState> = _state.asStateFlow()

    private val _effects = MutableStateFlow(AudioEffectsState())
    override val effects: StateFlow<AudioEffectsState> = _effects.asStateFlow()

    private var equalizer: Equalizer? = null
    private var virtualizer: Virtualizer? = null
    private var loudness: LoudnessEnhancer? = null

    // Pilihan pengguna (tersimpan). "Efektif" = pilihan DAN saklar induk hidup ([EffectGating]).
    private var eqPref = false
    private var bassPref = false
    private var bassStrength = AudioEffectLevels.DEFAULT_BASS
    private var spatialPref = false
    private var loudPref = false
    private var keepLoudness = false
    private var masterOn = true

    // Keadaan Equalizer: level aktual driver (hasil baca ulang), titik tengah band, rentang, dan nama preset.
    private var baseLevels = IntArray(0)
    private var centers: List<Int> = emptyList()
    private var minLevel = 0
    private var maxLevel = 0
    private var presetNames: List<String> = emptyList()
    private var currentPreset = -1
    private var preampDb = 0f

    private var persistLevelsJob: Job? = null
    private val persistJobs = HashMap<String, Job>()
    private val gate = AttachGate()

    /** Pengaturan yang dibaca dari penyimpanan sebelum efek dibuat. */
    private class Prefs(
        val eqEnabled: Boolean, val levels: String?, val preset: String?, val keepLoudness: Boolean, val master: Boolean,
        val bassOn: Boolean, val bassStrength: Int,
        val spatialOn: Boolean, val spatialStrength: Int, val spatialMode: Int,
        val loudOn: Boolean, val loudGainMb: Int
    )

    init {
        // Saklar induk dan bass harus berlaku sejak awal (digital bass bekerja walau efek sistem belum terpasang).
        scope.launch {
            val p = withContext(Dispatchers.IO) { loadPrefs() }
            adopt(p)
            _effects.value = _effects.value.copy(master = masterOn)
            applyGating()
        }
    }

    /** Dipanggil MusicService saat session audio ExoPlayer berubah; aman dipanggil berulang untuk session yang sama (tidak membuat efek ganda). */
    fun attach(audioSessionId: Int) {
        val ticket = gate.begin(audioSessionId) ?: return
        releaseEffects()
        scope.launch {
            val prefs = withContext(Dispatchers.IO) { loadPrefs() }
            if (!gate.isCurrent(ticket)) return@launch      // session berganti atau dilepas selagi membaca pengaturan
            adopt(prefs)
            create(audioSessionId, prefs)
            createEffects(audioSessionId, prefs)
            gate.finish(ticket)
        }
    }

    fun release() {
        gate.release()
        flushLevels()
        releaseEffects()
        _state.value = EqualizerState()
    }

    // ---------- Equalizer ----------

    override fun setEnabled(enabled: Boolean) {
        val eq = equalizer ?: return
        eqPref = enabled
        try {
            eq.setEnabled(EffectGating.effective(eqPref, masterOn)) // setter mengembalikan Int, jadi tidak bisa dipakai sebagai properti Kotlin
            updatePreamp()
            publish()
            persist(SettingKeys.EQ_ENABLED, if (enabled) "1" else "0")
        } catch (e: Exception) {
            unsupported()
        }
    }

    override fun setBandLevel(index: Int, levelMillibel: Int) {
        val eq = equalizer ?: return
        if (index !in baseLevels.indices) return
        try {
            eq.setBandLevel(index.toShort(), levelMillibel.coerceIn(minLevel, maxLevel).toShort())
            val actual = eq.getBandLevel(index.toShort()).toInt()   // hanya band ini yang ditulis dan dibaca ulang
            if (actual == baseLevels[index] && currentPreset == -1) return
            baseLevels[index] = actual
            setPreset(-1)
            updatePreamp()
            publish()
            persistLevels()
        } catch (e: Exception) {
            unsupported()
        }
    }

    override fun usePreset(index: Int) {
        val eq = equalizer ?: return
        try {
            eq.usePreset(index.toShort())
            // Level preset dari driver menjadi level aktual (dibaca dari driver, bukan diasumsikan).
            baseLevels = IntArray(eq.numberOfBands.toInt()) { eq.getBandLevel(it.toShort()).toInt() }
            setPreset(index)
            updatePreamp()
            publish()
            persistLevelsNow()
        } catch (e: Exception) {
            unsupported()
        }
    }

    override fun resetBands() {
        val eq = equalizer ?: return
        try {
            writeAll(eq, EqPrefs.flat(baseLevels.size))
            setPreset(-1)
            updatePreamp()
            publish()
            persistLevelsNow()
        } catch (e: Exception) {
            unsupported()
        }
    }

    override fun commitBands() = persistLevelsNow()

    override fun setKeepLoudness(enabled: Boolean) {
        keepLoudness = enabled
        persist(SettingKeys.EQ_KEEP_LOUDNESS, if (enabled) "1" else "0")
        updatePreamp()
        if (equalizer != null) publish()
    }

    override fun setMasterEnabled(enabled: Boolean) {
        masterOn = enabled
        persist(SettingKeys.FX_MASTER_ENABLED, if (enabled) "1" else "0")
        _effects.value = _effects.value.copy(master = enabled)
        applyGating()
        if (equalizer != null) publish()
    }

    // ---------- Efek tambahan ----------

    /** Bass digital: tidak menyentuh Equalizer, Bass Boost sistem, atau band mana pun. */
    override fun setBassEnabled(enabled: Boolean) {
        bassPref = enabled
        digitalBass.setBass(EffectGating.effective(bassPref, masterOn), bassStrength)
        _effects.value = _effects.value.copy(bass = _effects.value.bass.copy(available = true, enabled = enabled))
        persist(SettingKeys.FX_BASS_ENABLED, if (enabled) "1" else "0")
    }

    override fun setBassStrength(strength: Int) {
        bassStrength = AudioEffectLevels.clampStrength(strength)
        digitalBass.setBass(EffectGating.effective(bassPref, masterOn), bassStrength)
        _effects.value = _effects.value.copy(bass = _effects.value.bass.copy(available = true, value = bassStrength))
        persistDebounced(SettingKeys.FX_BASS_STRENGTH, bassStrength.toString())
    }

    override fun setSpatialEnabled(enabled: Boolean) {
        val fx = virtualizer ?: return
        spatialPref = enabled
        try {
            fx.setEnabled(EffectGating.effective(spatialPref, masterOn))
            _effects.value = _effects.value.copy(spatial = _effects.value.spatial.copy(enabled = enabled))
            persist(SettingKeys.FX_SPATIAL_ENABLED, if (enabled) "1" else "0")
        } catch (e: Exception) {
            markUnavailable { it.copy(spatial = EffectState()) }
        }
    }

    override fun setSpatialStrength(strength: Int) {
        val fx = virtualizer ?: return
        val value = AudioEffectLevels.clampStrength(strength)
        try {
            if (_effects.value.spatial.adjustable) fx.setStrength(value.toShort())
            _effects.value = _effects.value.copy(spatial = _effects.value.spatial.copy(value = value))
            persistDebounced(SettingKeys.FX_SPATIAL_STRENGTH, value.toString())
        } catch (e: Exception) {
            markUnavailable { it.copy(spatial = EffectState()) }
        }
    }

    override fun setSpatialMode(mode: Int) {
        val fx = virtualizer ?: return
        val value = SpatialMode.parse(mode.toString())
        if (value !in _effects.value.spatialModes) return
        try {
            applyVirtualizerMode(fx, value)
            _effects.value = _effects.value.copy(spatialMode = value)
            persist(SettingKeys.FX_SPATIAL_MODE, value.toString())
        } catch (e: Exception) {
            // Mode ditolak driver: tetap pada Otomatis.
            _effects.value = _effects.value.copy(spatialMode = SpatialMode.AUTO)
        }
    }

    override fun setLoudnessEnabled(enabled: Boolean) {
        val fx = loudness ?: return
        loudPref = enabled
        try {
            fx.setEnabled(EffectGating.effective(loudPref, masterOn))
            _effects.value = _effects.value.copy(loudness = _effects.value.loudness.copy(enabled = enabled))
            persist(SettingKeys.FX_LOUDNESS_ENABLED, if (enabled) "1" else "0")
        } catch (e: Exception) {
            markUnavailable { it.copy(loudness = EffectState()) }
        }
    }

    override fun setLoudnessGainMb(gainMillibel: Int) {
        val fx = loudness ?: return
        val value = AudioEffectLevels.clampLoudnessMb(gainMillibel)
        try {
            fx.setTargetGain(value)
            _effects.value = _effects.value.copy(loudness = _effects.value.loudness.copy(value = value))
            persistDebounced(SettingKeys.FX_LOUDNESS_GAIN_MB, value.toString())
        } catch (e: Exception) {
            markUnavailable { it.copy(loudness = EffectState()) }
        }
    }

    private fun markUnavailable(change: (AudioEffectsState) -> AudioEffectsState) {
        _effects.value = change(_effects.value)
    }

    // ---------- Pemasangan ----------

    private suspend fun loadPrefs(): Prefs = Prefs(
        eqEnabled = settingsDao.get(SettingKeys.EQ_ENABLED) == "1",
        levels = settingsDao.get(SettingKeys.EQ_LEVELS),
        preset = settingsDao.get(SettingKeys.EQ_PRESET),
        keepLoudness = EqPrefs.parseKeepLoudness(settingsDao.get(SettingKeys.EQ_KEEP_LOUDNESS)),
        master = EqPrefs.parseMaster(settingsDao.get(SettingKeys.FX_MASTER_ENABLED)),
        bassOn = settingsDao.get(SettingKeys.FX_BASS_ENABLED) == "1",
        bassStrength = AudioEffectLevels.parseStrength(settingsDao.get(SettingKeys.FX_BASS_STRENGTH), AudioEffectLevels.DEFAULT_BASS),
        spatialOn = settingsDao.get(SettingKeys.FX_SPATIAL_ENABLED) == "1",
        spatialStrength = AudioEffectLevels.parseStrength(settingsDao.get(SettingKeys.FX_SPATIAL_STRENGTH), AudioEffectLevels.DEFAULT_SPATIAL),
        spatialMode = SpatialMode.parse(settingsDao.get(SettingKeys.FX_SPATIAL_MODE)),
        loudOn = settingsDao.get(SettingKeys.FX_LOUDNESS_ENABLED) == "1",
        loudGainMb = AudioEffectLevels.parseLoudnessMb(settingsDao.get(SettingKeys.FX_LOUDNESS_GAIN_MB))
    )

    private fun adopt(p: Prefs) {
        eqPref = p.eqEnabled; bassPref = p.bassOn; bassStrength = p.bassStrength
        spatialPref = p.spatialOn; loudPref = p.loudOn; keepLoudness = p.keepLoudness; masterOn = p.master
    }

    private fun create(id: Int, p: Prefs) {
        try {
            val eq = Equalizer(0, id)
            val count = eq.numberOfBands.toInt()
            val range = eq.bandLevelRange
            minLevel = range[0].toInt(); maxLevel = range[1].toInt()
            centers = (0 until count).map { eq.getCenterFreq(it.toShort()) / 1000 }
            presetNames = (0 until eq.numberOfPresets.toInt()).map { eq.getPresetName(it.toShort()) }
            val saved = EqPrefs.parseLevels(p.levels, count)
            // Tanpa setelan tersimpan: mulai datar (preset "Normal" bawaan driver tidak datar).
            writeAll(eq, saved ?: EqPrefs.flat(count))
            currentPreset = if (saved == null) -1 else EqPrefs.parsePreset(p.preset, presetNames.size)
            eq.setEnabled(EffectGating.effective(eqPref, masterOn))
            equalizer = eq
            updatePreamp()
            publish()
        } catch (e: Exception) {
            equalizer = null
            unsupported()
        }
    }

    /** Menulis semua band lalu membaca ulang nilai yang benar-benar diterima driver. */
    private fun writeAll(eq: Equalizer, target: IntArray) {
        val actual = IntArray(target.size)
        for (i in target.indices) {
            eq.setBandLevel(i.toShort(), target[i].coerceIn(minLevel, maxLevel).toShort())
            actual[i] = eq.getBandLevel(i.toShort()).toInt()
        }
        baseLevels = actual
    }

    /** Membuat tiap efek sendiri-sendiri; efek yang gagal dibuat ditandai tidak tersedia tanpa mengganggu yang lain. Bass digital selalu tersedia. */
    private fun createEffects(id: Int, p: Prefs) {
        digitalBass.setBass(EffectGating.effective(p.bassOn, p.master), p.bassStrength)
        virtualSurround.setMaster(p.master)
        val bass = EffectState(available = true, enabled = p.bassOn, value = p.bassStrength, adjustable = true)

        var spatial = EffectState()
        var modes = emptyList<Int>()
        var mode = SpatialMode.AUTO
        try {
            val fx = Virtualizer(0, id)
            val adjustable = fx.strengthSupported
            if (adjustable) fx.setStrength(p.spatialStrength.toShort())
            fx.setEnabled(EffectGating.effective(p.spatialOn, p.master))
            modes = supportedVirtualizerModes(fx)
            mode = if (p.spatialMode in modes) p.spatialMode else SpatialMode.AUTO
            try { applyVirtualizerMode(fx, mode) } catch (e: Exception) { mode = SpatialMode.AUTO }
            virtualizer = fx
            spatial = EffectState(available = true, enabled = p.spatialOn, value = p.spatialStrength, adjustable = adjustable)
        } catch (e: Exception) {
            virtualizer = null
        }
        var loud = EffectState()
        try {
            val fx = LoudnessEnhancer(id)
            fx.setTargetGain(p.loudGainMb)
            fx.setEnabled(EffectGating.effective(p.loudOn, p.master))
            loudness = fx
            loud = EffectState(available = true, enabled = p.loudOn, value = p.loudGainMb)
        } catch (e: Exception) {
            loudness = null
        }
        _effects.value = AudioEffectsState(
            ready = true, bass = bass, spatial = spatial, loudness = loud, spatialMode = mode, spatialModes = modes, master = p.master
        )
    }

    /** Mode Spasial yang bisa dipilih: Otomatis selalu; Headphone dan Speaker bila driver mengaku mampu (API 28+). */
    private fun supportedVirtualizerModes(fx: Virtualizer): List<Int> {
        val modes = mutableListOf(SpatialMode.AUTO)
        if (Build.VERSION.SDK_INT >= 28) {
            try {
                if (fx.canVirtualize(AudioFormat.CHANNEL_OUT_STEREO, Virtualizer.VIRTUALIZATION_MODE_BINAURAL)) modes += SpatialMode.HEADPHONE
                if (fx.canVirtualize(AudioFormat.CHANNEL_OUT_STEREO, Virtualizer.VIRTUALIZATION_MODE_TRANSAURAL)) modes += SpatialMode.SPEAKER
            } catch (e: Exception) {
                // Driver tidak menjawab: hanya Otomatis.
            }
        }
        return modes
    }

    private fun applyVirtualizerMode(fx: Virtualizer, mode: Int) {
        if (Build.VERSION.SDK_INT < 28) return
        val androidMode = when (mode) {
            SpatialMode.HEADPHONE -> Virtualizer.VIRTUALIZATION_MODE_BINAURAL
            SpatialMode.SPEAKER -> Virtualizer.VIRTUALIZATION_MODE_TRANSAURAL
            else -> Virtualizer.VIRTUALIZATION_MODE_AUTO
        }
        fx.forceVirtualizationMode(androidMode)
    }

    // ---------- Penerapan, preamp, publikasi ----------

    /** Menerapkan pilihan pengguna x saklar induk ke semua efek Localify (pilihan tidak diubah). */
    private fun applyGating() {
        try { equalizer?.setEnabled(EffectGating.effective(eqPref, masterOn)) } catch (_: Exception) { }
        try { virtualizer?.setEnabled(EffectGating.effective(spatialPref, masterOn)) } catch (_: Exception) { }
        try { loudness?.setEnabled(EffectGating.effective(loudPref, masterOn)) } catch (_: Exception) { }
        digitalBass.setBass(EffectGating.effective(bassPref, masterOn), bassStrength)
        virtualSurround.setMaster(masterOn)
        updatePreamp()
    }

    /** Preamp digital dari respons gabungan band; 0 dB bila EQ tidak efektif (EQ OFF mempertahankan jalur suara tanpa tambahan). */
    private fun updatePreamp() {
        val eqOn = equalizer != null && EffectGating.effective(eqPref, masterOn)
        preampDb = if (eqOn) EqHeadroom.preampFor(centers, baseLevels, keepLoudness).toFloat() else 0f
        digitalBass.setPreampDb(preampDb)
    }

    private fun setPreset(index: Int) {
        currentPreset = index
        persist(SettingKeys.EQ_PRESET, index.toString())
    }

    private fun publish() {
        if (equalizer == null) return
        _state.value = EqualizerState(
            status = EqualizerStatus.Ready,
            enabled = eqPref,
            minLevel = minLevel,
            maxLevel = maxLevel,
            bands = baseLevels.indices.map { EqualizerBand(it, centers.getOrElse(it) { 0 }, baseLevels[it]) },
            presets = presetNames,
            currentPreset = currentPreset,
            preampDb = preampDb,
            keepLoudness = keepLoudness
        )
    }

    private fun unsupported() {
        _state.value = EqualizerState(status = EqualizerStatus.Unsupported)
    }

    // ---------- Penyimpanan ----------

    /** Menulis level tertunda sekarang (dipakai saat slider dilepas, preset/reset, dan saat service dilepas). */
    private fun persistLevelsNow() {
        persistLevelsJob?.cancel()
        val levels = EqPrefs.formatLevels(baseLevels)
        if (baseLevels.isEmpty()) return
        persistLevelsJob = scope.launch { withContext(Dispatchers.IO) { runCatching { settingsDao.put(AppSetting(SettingKeys.EQ_LEVELS, levels)) } } }
    }

    private fun flushLevels() { if (persistLevelsJob?.isActive == true) persistLevelsNow() }

    private fun persistLevels() {
        // Debounce singkat: slider memicu puluhan event per detik; nilai terakhir juga ditulis seketika saat slider dilepas ([commitBands]).
        val levels = EqPrefs.formatLevels(baseLevels)
        persistLevelsJob?.cancel()
        persistLevelsJob = scope.launch {
            delay(150)
            withContext(Dispatchers.IO) { runCatching { settingsDao.put(AppSetting(SettingKeys.EQ_LEVELS, levels)) } }
        }
    }

    private fun persist(key: String, value: String) {
        scope.launch { withContext(Dispatchers.IO) { runCatching { settingsDao.put(AppSetting(key, value)) } } }
    }

    /** Seperti [persist] tetapi menunggu slider berhenti bergeser (per kunci). */
    private fun persistDebounced(key: String, value: String) {
        persistJobs[key]?.cancel()
        persistJobs[key] = scope.launch {
            delay(200)
            withContext(Dispatchers.IO) { runCatching { settingsDao.put(AppSetting(key, value)) } }
        }
    }

    private fun releaseEffects() {
        try { equalizer?.release() } catch (_: Exception) { }
        equalizer = null
        try { virtualizer?.release() } catch (_: Exception) { }
        virtualizer = null
        try { loudness?.release() } catch (_: Exception) { }
        loudness = null
        digitalBass.setPreampDb(0f)   // tanpa Equalizer tidak ada preamp
        preampDb = 0f
        _effects.value = AudioEffectsState(master = masterOn)
    }
}
