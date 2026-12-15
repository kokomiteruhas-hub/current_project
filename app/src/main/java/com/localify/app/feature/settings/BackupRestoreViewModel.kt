package com.localify.app.feature.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localify.app.data.backup.BackupRepository
import com.localify.app.domain.backup.BackupCodec
import com.localify.app.domain.backup.BackupData
import com.localify.app.domain.backup.BackupFormatException
import com.localify.app.domain.backup.RestoreSummary
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** Keadaan halaman Backup & Restore. [preview] = backup yang sudah divalidasi dan menunggu konfirmasi Restore. */
data class BackupUiState(
    val busy: Boolean = false,
    val lastBackupAt: Long? = null,
    val preview: BackupData? = null,
    val message: String? = null,
    val summary: RestoreSummary? = null
)

@HiltViewModel
class BackupRestoreViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: BackupRepository
) : ViewModel() {
    private val _state = MutableStateFlow(BackupUiState())
    val state: StateFlow<BackupUiState> = _state

    init { viewModelScope.launch { _state.value = _state.value.copy(lastBackupAt = repository.lastBackupAt()) } }

    /** Menulis backup ke [uri] (dari CreateDocument) sebagai UTF-8. Hanya membaca database; waktu backup terakhir dicatat setelah penulisan berhasil. */
    fun createBackup(uri: Uri) {
        if (_state.value.busy) return
        _state.value = _state.value.copy(busy = true, message = null, summary = null)
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val ok = runCatching {
                val text = BackupCodec.encode(repository.snapshot(now))
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(text.toByteArray(Charsets.UTF_8)); true } ?: false
                }
            }.getOrDefault(false)
            if (ok) repository.markBackedUp(now)
            _state.value = _state.value.copy(
                busy = false, lastBackupAt = if (ok) now else _state.value.lastBackupAt,
                message = if (ok) "Backup berhasil disimpan." else "Gagal menyimpan backup."
            )
        }
    }

    /** Membaca dan memvalidasi berkas pilihan pengguna. Belum mengubah apa pun; hasilnya ditampilkan untuk konfirmasi. */
    fun loadForRestore(uri: Uri) {
        if (_state.value.busy) return
        _state.value = _state.value.copy(busy = true, message = null, summary = null, preview = null)
        viewModelScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val bytes = context.contentResolver.openInputStream(uri)?.use { readLimited(it, MAX_BYTES) } ?: throw BackupFormatException("Berkas tidak dapat dibuka.")
                    BackupCodec.decode(String(bytes, Charsets.UTF_8))
                }
            }
            val data = result.getOrNull()
            _state.value = _state.value.copy(
                busy = false, preview = data,
                message = when (val e = result.exceptionOrNull()) {
                    null -> null
                    is BackupFormatException -> "Backup ditolak: ${e.message}"
                    else -> "Backup ditolak: berkas tidak dapat dibaca."
                }
            )
        }
    }

    /** Menerapkan backup yang sudah divalidasi (Merge, satu transaksi). */
    fun confirmRestore() {
        val data = _state.value.preview ?: return
        if (_state.value.busy) return
        _state.value = _state.value.copy(busy = true, preview = null)
        viewModelScope.launch {
            val r = runCatching { repository.restore(data) }
            _state.value = _state.value.copy(
                busy = false, summary = r.getOrNull(),
                message = if (r.isSuccess) null else "Restore gagal; tidak ada data yang diubah."
            )
        }
    }

    fun cancelPreview() { _state.value = _state.value.copy(preview = null) }
    fun clearMessage() { _state.value = _state.value.copy(message = null, summary = null) }

    private fun readLimited(input: java.io.InputStream, max: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(64 * 1024)
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            if (out.size() + n > max) throw BackupFormatException("Berkas terlalu besar.")
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    private companion object { const val MAX_BYTES = 64 * 1024 * 1024 }
}
