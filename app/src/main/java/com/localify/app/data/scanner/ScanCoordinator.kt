package com.localify.app.data.scanner

import com.localify.app.domain.model.ScanResult
import com.localify.app.domain.model.ScanState
import com.localify.app.domain.repository.LibraryScanner
import com.localify.app.domain.repository.ScanRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** Menjalankan pemindaian di scope aplikasi (hanya satu pemindaian pada satu waktu). */
@Singleton
class ScanCoordinator @Inject constructor(
    private val repository: ScanRepository
) : LibraryScanner {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _state = MutableStateFlow<ScanState>(ScanState.Idle)
    override val state: StateFlow<ScanState> = _state.asStateFlow()
    private var job: Job? = null

    override fun addFolderAndScan(treeUri: String) {
        launchScan {
            val id = repository.addFolder(treeUri)
            scanOne(id)
        }
    }

    override fun rescanAll() {
        // Permintaan yang tiba saat pemindaian lain berjalan tidak boleh hilang: dicatat dan dijalankan sekali setelah yang aktif selesai.
        if (!launchScan(::scanEverything)) pendingRescan = true
    }

    private suspend fun scanEverything(): ScanResult {
        var total = ScanResult()
        for (folder in repository.observeFolders().first()) total += scanOne(folder.id)
        total += scanDevice(thorough = true) // pindai manual: validasi fisik dengan anggaran besar
        return total
    }

    @Volatile private var pendingRescan = false

    override fun scanDeviceMedia() {
        launchScan { scanDevice() }
    }

    override fun validateVideoAvailability() {
        scope.launch { runCatching { if (job?.isActive != true) repository.validateVideoAvailability(thorough = false) } }
    }

    private suspend fun scanDevice(thorough: Boolean = false): ScanResult =
        repository.scanDeviceMedia({ scanned, total -> _state.value = ScanState.Scanning(scanned, total) }, thorough)

    private suspend fun scanOne(folderId: Long): ScanResult =
        repository.scanFolder(folderId) { scanned, total -> _state.value = ScanState.Scanning(scanned, total) }

    /** True bila pemindaian dimulai; false bila sudah ada yang aktif (permintaan tidak dijalankan). */
    @Synchronized
    private fun launchScan(block: suspend () -> ScanResult): Boolean {
        if (job?.isActive == true) return false
        _state.value = ScanState.Scanning(0, 0)
        job = scope.launch {
            try {
                _state.value = ScanState.Finished(block())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = ScanState.Failed(e.message ?: "Pemindaian gagal")
            }
        }.also { j ->
            j.invokeOnCompletion { if (pendingRescan) { pendingRescan = false; rescanAll() } }
        }
        return true
    }
}
