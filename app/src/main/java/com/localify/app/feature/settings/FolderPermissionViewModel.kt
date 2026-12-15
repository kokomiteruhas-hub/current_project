package com.localify.app.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localify.app.data.feed.FeedPhotoSource
import com.localify.app.domain.repository.FolderRuleRepository
import com.localify.app.domain.repository.KnownDir
import com.localify.app.domain.scanner.CanonicalKey
import com.localify.app.domain.scanner.FolderPermission
import com.localify.app.domain.scanner.FolderRule
import com.localify.app.domain.repository.LibraryScanner
import com.localify.app.domain.scanner.RuleScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Satu folder pada pohon izin: [path] terbakukan (huruf kecil, diakhiri "/"), [name] nama tampil (huruf asli), [count] jumlah media di folder ini dan turunannya. */
data class FolderNode(val volume: String, val path: String, val name: String, val count: Int)

/** Pemilik state layar izin folder (audio+video atau foto). Cakupan menentukan aturan mana yang dibaca/ditulis; cakupan lain tidak tersentuh. */
@HiltViewModel
class FolderPermissionViewModel @Inject constructor(
    private val repository: FolderRuleRepository,
    private val photos: FeedPhotoSource,
    private val scanner: LibraryScanner
) : ViewModel() {
    val rules: StateFlow<List<FolderRule>> = repository.observeRules().map { l -> l.map { it.rule } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _dirs = MutableStateFlow<List<KnownDir>>(emptyList())
    val dirs: StateFlow<List<KnownDir>> = _dirs.asStateFlow()
    private val _loading = MutableStateFlow(true)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    fun load(photo: Boolean) {
        viewModelScope.launch {
            _loading.value = true
            _dirs.value = if (photo) photos.knownDirs() else repository.knownMediaDirs()
            _loading.value = false
        }
    }

    /** Ubah SATU folder (turunan beraturan sendiri tetap; yang lain mewarisi). */
    fun setFolder(volume: String, path: String, scopeBit: Int, allowed: Boolean) = apply(scopeBit, allowed) { FolderPermission.setFolder(rules.value, volume, path, scopeBit, allowed) }

    /** "Pilih semua": folder dan seluruh turunannya disamakan. */
    fun setSubtree(volume: String, path: String, scopeBit: Int, allowed: Boolean) = apply(scopeBit, allowed) { FolderPermission.setSubtree(rules.value, volume, path, scopeBit, allowed) }

    private fun apply(scopeBit: Int, allowed: Boolean, build: () -> com.localify.app.domain.scanner.RuleChange) {
        viewModelScope.launch {
            val change = build()
            repository.applyPermission(scopeBit, change)
            // Mengizinkan lebih banyak: berkas yang dulu tidak pernah diindeks perlu ditemukan lagi (pindai biasa, bukan menghapus apa pun). Foto tidak berindeks.
            if (allowed && scopeBit != RuleScope.IMAGE) scanner.rescanAll()
        }
    }

    companion object {
        /** Pohon dari daftar folder dikenal: setiap induk disertakan; [count] dijumlah ke atas. Terurut per volume lalu path. */
        fun buildNodes(dirs: List<KnownDir>): List<FolderNode> {
            val names = HashMap<String, String>()
            val counts = HashMap<String, Int>()
            val volumes = HashMap<String, String>()
            for (d in dirs) {
                val vol = CanonicalKey.normalizeVolume(d.volume) ?: continue
                var acc = ""
                for (seg in d.path.trim('/').split('/').filter { it.isNotEmpty() }) {
                    acc += seg.lowercase() + "/"
                    val k = "$vol|$acc"
                    names.putIfAbsent(k, seg); counts[k] = (counts[k] ?: 0) + d.trackCount; volumes[k] = vol
                }
            }
            return names.keys.map { k -> FolderNode(volumes.getValue(k), k.substringAfter('|'), names.getValue(k), counts.getValue(k)) }
                .sortedWith(compareBy({ it.volume }, { it.path }))
        }
    }
}
