package com.localify.app.feature.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localify.app.data.kanji.KanjiDictionaryManager
import com.localify.app.domain.ai.ModelInstallResult
import com.localify.app.domain.ai.ModelStatus
import com.localify.app.domain.lyrics.KanjiDictionaryCatalog
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Pengaturan kamus kanji lengkap opsional (Romaji, FU-37): impor, status, hapus. */
@HiltViewModel
class KanjiDictionarySettingsViewModel @Inject constructor(
    private val dictionary: KanjiDictionaryManager
) : ViewModel() {

    private val _installed = MutableStateFlow(false)
    val installed: StateFlow<Boolean> = _installed.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    init { refresh() }

    private fun refresh() {
        viewModelScope.launch(Dispatchers.IO) { _installed.value = dictionary.status() == ModelStatus.INSTALLED }
    }

    fun import(uri: Uri) {
        if (_busy.value) return
        viewModelScope.launch {
            _busy.value = true
            _message.value = messageFor(dictionary.import(uri))
            _busy.value = false
            refresh()
        }
    }

    fun delete() {
        if (_busy.value) return
        viewModelScope.launch {
            _busy.value = true
            val ok = dictionary.delete()
            _message.value = if (ok) "Kamus kanji lengkap dihapus. Romaji kembali memakai kamus kecil bawaan."
            else "Kamus gagal dihapus."
            _busy.value = false
            refresh()
        }
    }

    fun clearMessage() { _message.value = null }

    private fun messageFor(result: ModelInstallResult): String {
        val spec = KanjiDictionaryCatalog.IPADIC
        return when (result) {
            ModelInstallResult.INSTALLED -> "Kamus kanji lengkap terpasang. Nyalakan Romaji di menu lirik untuk memakainya."
            ModelInstallResult.NOT_ENOUGH_SPACE -> "Ruang penyimpanan tidak cukup untuk kamus ini."
            ModelInstallResult.SIZE_MISMATCH -> "Ukuran file tidak cocok. Pilih file " + spec.fileName + " yang benar."
            ModelInstallResult.HASH_MISMATCH -> "File rusak atau bukan kamus yang benar (pemeriksaan SHA-256 gagal)."
            ModelInstallResult.IO_ERROR -> "File tidak bisa dibaca."
        }
    }
}
