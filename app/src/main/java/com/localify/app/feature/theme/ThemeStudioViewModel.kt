package com.localify.app.feature.theme

import com.localify.app.data.theme.userMessage
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localify.app.data.theme.ThemeRepository
import com.localify.app.domain.theme.ThemeConfig
import com.localify.app.domain.theme.ThemePreset
import com.localify.app.domain.theme.ThemeStudioLogic
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * State layar Theme Studio. Draf = [ThemePreset] yang sama dengan Theme Engine 10.1a (tanpa mesin kedua); tema aktif aplikasi hanya berubah lewat [apply]
 * (satu transaksi DataStore). Draf hidup selama layar ada di back stack, jadi bertahan saat rotasi dan dibuang saat keluar.
 */
@HiltViewModel
class ThemeStudioViewModel @Inject constructor(private val repository: ThemeRepository, private val wallpaperStore: com.localify.app.data.theme.WallpaperStore) : ViewModel() {
    val config: StateFlow<ThemeConfig> = repository.config
    val active: StateFlow<ThemePreset> = repository.config.map { it.active() }.stateIn(viewModelScope, SharingStarted.Eagerly, repository.config.value.active())

    private val _draft = MutableStateFlow(ThemeStudioLogic.start(repository.config.value))
    val draft: StateFlow<ThemePreset> = _draft.asStateFlow()

    val dirty: StateFlow<Boolean> = combine(_draft, active, repository.config) { d, a, c -> ThemeStudioLogic.isDirtyIn(d, a, c.userPresets.map { it.id }.toSet()) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    // ---------- Gallery wallpaper (10.1c): indeks di ThemeRepository, berkas di WallpaperStore; penggambaran latar baru di 10.1d ----------
    val wallpapers: StateFlow<List<com.localify.app.domain.theme.WallpaperMeta>> = repository.wallpapers
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()
    fun clearMessage() { _message.value = null }

    init { viewModelScope.launch { repository.loaded.first { it }; wallpaperStore.cleanOrphans() } } // sisa berkas impor/hapus yang terputus

    fun importWallpaper(uri: android.net.Uri) {
        viewModelScope.launch {
            _message.value = wallpaperStore.import(uri).userMessage()
        }
    }

    fun selectWallpaper(id: String?) = edit { ThemeStudioLogic.setWallpaper(it, id) }

    /** Wallpaper khusus halaman pada draf (null = Ikuti global). Satu pengaturan untuk semua halaman detail. */
    fun setPageWallpaper(page: com.localify.app.domain.theme.PageKey, id: String?) = edit { ThemeStudioLogic.setPageWallpaper(it, page, id) }

    /** Tempat wallpaper dipakai: preset tersimpan, ditambah draf Studio yang sedang memilihnya. */
    fun usagesOf(id: String): List<String> =
        com.localify.app.domain.theme.WallpaperLogic.usages(repository.config.value, id) + listOfNotNull("Pilihan di Studio (belum diterapkan)".takeIf { com.localify.app.domain.theme.WallpaperLogic.usages(ThemeConfig(userPresets = listOf(_draft.value.copy(id = "draft"))), id).isNotEmpty() && com.localify.app.domain.theme.WallpaperLogic.usages(repository.config.value, id).isEmpty() })

    /** Hapus setelah konfirmasi: referensi dilepas (atomik) lalu berkas dihapus; draf Studio yang memilihnya ikut dilepas. */
    fun deleteWallpaper(id: String) {
        viewModelScope.launch {
            wallpaperStore.delete(id)
            _draft.value = com.localify.app.domain.theme.WallpaperLogic.clearReference(_draft.value, id) // draf: latar global dan halaman yang memilihnya ikut dilepas
            _message.value = "Wallpaper dihapus."
        }
    }

    // ---------- Pengelolaan preset (10.1f) ----------
    private val _presetMessage = MutableStateFlow<String?>(null)
    val presetMessage: StateFlow<String?> = _presetMessage.asStateFlow()
    fun clearPresetMessage() { _presetMessage.value = null }

    private fun errorText(e: com.localify.app.domain.theme.PresetError?) = when (e) {
        com.localify.app.domain.theme.PresetError.EMPTY -> "Nama tidak boleh kosong."
        com.localify.app.domain.theme.PresetError.TOO_LONG -> "Nama maksimal ${com.localify.app.domain.theme.PresetManagement.MAX_NAME} karakter."
        com.localify.app.domain.theme.PresetError.DUPLICATE -> "Nama itu sudah dipakai preset lain."
        com.localify.app.domain.theme.PresetError.LIMIT -> "Maksimal ${com.localify.app.domain.theme.ThemeJson.MAX_USER_PRESETS} preset buatanmu. Hapus salah satu dulu."
        com.localify.app.domain.theme.PresetError.BUILT_IN -> "Preset bawaan tidak bisa diubah atau dihapus."
        else -> "Preset tidak ditemukan."
    }

    /** Cek nama untuk dialog (null = sah). [exceptId] = preset yang sedang diganti namanya. */
    fun nameError(raw: String, exceptId: String? = null): String? =
        com.localify.app.domain.theme.PresetManagement.validateName(raw, repository.config.value.allPresets(), exceptId)?.let(::errorText)

    /** Simpan draf sebagai preset baru dan aktifkan (satu transaksi). Gagal -> pesan; draf tidak berubah. */
    fun saveAsNew(name: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            val r = repository.saveAsNew(_draft.value, name, System.currentTimeMillis(), kotlin.random.Random.nextInt())
            val p = r.preset
            if (p == null) { _presetMessage.value = errorText(r.error); return@launch }
            repository.config.first { it.activePresetId == p.id }
            _draft.value = p
            _presetMessage.value = "Disimpan dan diterapkan: ${p.name}"
            onDone()
        }
    }

    fun renamePreset(id: String, name: String) {
        viewModelScope.launch {
            val r = repository.renamePreset(id, name)
            val p = r.preset
            if (p == null) { _presetMessage.value = errorText(r.error); return@launch }
            if (_draft.value.id == id) _draft.value = _draft.value.copy(name = p.name)
            _presetMessage.value = "Diganti nama: ${p.name}"
        }
    }

    /** Duplikat preset tersimpan (bukan draf); hasil dipilih sebagai draf agar langsung terlihat. */
    fun duplicatePreset(id: String) {
        viewModelScope.launch {
            val r = repository.duplicatePreset(id, System.currentTimeMillis(), kotlin.random.Random.nextInt())
            val p = r.preset
            if (p == null) { _presetMessage.value = errorText(r.error); return@launch }
            _draft.value = p
            _presetMessage.value = "Duplikat dibuat: ${p.name}. Ketuk Terapkan untuk memakainya."
        }
    }

    fun deletePreset(id: String) {
        viewModelScope.launch {
            val removed = repository.deletePreset(id)
            if (!removed) { _presetMessage.value = errorText(com.localify.app.domain.theme.PresetError.NOT_FOUND); return@launch }
            if (_draft.value.id == id) _draft.value = repository.config.first { c -> c.userPresets.none { it.id == id } }.active()
            _presetMessage.value = "Preset dihapus. Wallpaper tetap tersimpan."
        }
    }

    private val _applying = MutableStateFlow(false)
    val applying: StateFlow<Boolean> = _applying.asStateFlow()

    fun edit(change: (ThemePreset) -> ThemePreset) { _draft.value = change(_draft.value) }
    fun select(preset: ThemePreset) { _draft.value = ThemeStudioLogic.select(preset) }

    /** Buang draf: kembali ke preset aktif. */
    fun discard() { _draft.value = active.value }

    /** Terapkan draf: simpan + aktifkan dalam satu pembaruan; draf lalu menjadi preset yang diterapkan (tidak kotor lagi). */
    fun apply(onDone: () -> Unit = {}) {
        if (_applying.value) return
        _applying.value = true
        viewModelScope.launch {
            try {
                val toApply = ThemeStudioLogic.toApplyIn(_draft.value, repository.config.value.userPresets)
                repository.apply(toApply)
                repository.config.first { it.activePresetId == toApply.id } // tunggu sampai tema aktif benar-benar berganti
                _draft.value = toApply
                onDone()
            } finally { _applying.value = false }
        }
    }
}
