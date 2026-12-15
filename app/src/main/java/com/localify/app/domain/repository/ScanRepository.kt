package com.localify.app.domain.repository

import com.localify.app.domain.model.MusicFolder
import com.localify.app.domain.model.ScanResult
import com.localify.app.domain.model.ScanState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

interface ScanRepository {
    fun observeFolders(): Flow<List<MusicFolder>>

    /** Menyimpan folder + izin URI persisten. Mengembalikan id folder. */
    suspend fun addFolder(treeUri: String): Long

    suspend fun scanFolder(folderId: Long, onProgress: (scanned: Int, total: Int) -> Unit = { _, _ -> }): ScanResult

    /** Pindai audio perangkat lewat MediaStore. Tidak melakukan apa pun (hasil kosong) bila saklar mati atau izin belum ada. */
    suspend fun scanDeviceMedia(onProgress: (scanned: Int, total: Int) -> Unit = { _, _ -> }, thorough: Boolean = false): ScanResult

    /** Validasi keberadaan fisik video tercatat (berbasis anggaran; [thorough] = anggaran besar). Mengembalikan jumlah yang ditandai hilang. */
    suspend fun validateVideoAvailability(thorough: Boolean): Int
}

/** Pemindaian berjalan di scope aplikasi sehingga tidak berhenti saat pindah layar. */
interface LibraryScanner {
    val state: StateFlow<ScanState>
    fun addFolderAndScan(treeUri: String)
    fun rescanAll()

    /** Pindai audio perangkat saja (MediaStore), mis. setelah saklar "Temukan media otomatis" dinyalakan. */
    fun scanDeviceMedia()

    /** Periksa keberadaan fisik video tercatat tanpa memindai ulang (dipanggil saat aplikasi dibuka); tidak berjalan paralel dengan pemindaian. */
    fun validateVideoAvailability()
}
