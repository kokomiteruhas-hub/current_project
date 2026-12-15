package com.localify.app.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localify.app.data.local.dao.FolderDao
import com.localify.app.domain.repository.FolderRuleRepository
import com.localify.app.domain.repository.LibraryScanner
import com.localify.app.domain.repository.ScanRepository
import com.localify.app.domain.repository.SettingsRepository
import com.localify.app.domain.scanner.CanonicalKey
import com.localify.app.domain.scanner.FileFolderChoice
import com.localify.app.domain.scanner.FileRoot
import com.localify.app.domain.scanner.FolderCheck
import com.localify.app.domain.scanner.FolderRule
import com.localify.app.domain.scanner.RuleScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

/**
 * Penjelajah folder jalur file (izin "Akses semua berkas"): daftar folder dari sistem berkas (termasuk folder bertitik) dengan kotak centang.
 * Logika centang ada di [FileFolderChoice] (murni, dites). Mencentang folder di luar akar mendaftarkannya sebagai akar pindai (`file:///...`);
 * folder bertitik / ber-.nomedia opt-in lewat aturan IZINKAN eksplisit dan menyalakan saklar global. Pemindaian ulang dijalankan saat dialog ditutup.
 */
@HiltViewModel
class FileFolderViewModel @Inject constructor(
    folderDao: FolderDao,
    private val ruleRepo: FolderRuleRepository,
    private val scan: ScanRepository,
    private val settings: SettingsRepository,
    private val scanner: LibraryScanner
) : ViewModel() {
    val roots: StateFlow<List<FileRoot>> = folderDao.observeAll().map { list ->
        list.mapNotNull { f -> CanonicalKey.folderFromFileUri(f.treeUri)?.let { (v, p) -> FileRoot(f.id, v, p) } }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val rules: StateFlow<List<FolderRule>> = ruleRepo.observeRules().map { l -> l.map { it.rule } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val includeHidden: StateFlow<Boolean> = settings.observeScanIncludeHidden().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    private var dirty = false

    fun checkOf(volume: String, rel: String, hasNoMedia: Boolean): FolderCheck =
        FileFolderChoice.check(roots.value, rules.value, includeHidden.value, volume, rel, hasNoMedia)

    fun toggle(dir: File, volume: String, rel: String, hasNoMedia: Boolean, makeChecked: Boolean) {
        viewModelScope.launch {
            val t = FileFolderChoice.toggle(roots.value, rules.value, volume, rel, hasNoMedia, makeChecked)
            if (t.needsHidden && !includeHidden.value) settings.setScanIncludeHidden(true)
            if (t.newRoot) scan.addFolder(android.net.Uri.fromFile(dir).toString())
            if (t.change.deleteKeys.isNotEmpty() || t.change.insert.isNotEmpty()) ruleRepo.applyPermission(RuleScope.ALL, t.change)
            dirty = true
        }
    }

    /** Dialog ditutup: pindai ulang bila ada perubahan (media hanya ditandai tidak tersedia / ditemukan, tidak ada yang dihapus). */
    fun finish() { if (dirty) { dirty = false; scanner.rescanAll() } }
}
