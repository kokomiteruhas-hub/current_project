package com.localify.app.data.ai

import android.content.Context
import android.net.Uri
import com.localify.app.domain.ai.AiModelSpec
import com.localify.app.domain.ai.ModelInstallResult
import com.localify.app.domain.ai.ModelInstaller
import com.localify.app.domain.ai.ModelStatus
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Pengelola model AI. Model disimpan di noBackupFilesDir/models/<id>/ (di luar cadangan otomatis, D-R15.3)
 * dan diimpor lewat pemilih file (tanpa INTERNET, D-P8-1). Tidak menyentuh database.
 */
@Singleton
class ModelManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val installer = ModelInstaller(File(context.noBackupFilesDir, "models"))

    fun status(spec: AiModelSpec): ModelStatus = installer.status(spec)

    /** Berkas model bila terpasang dan ukurannya sesuai; null bila belum terpasang. */
    fun installedFile(spec: AiModelSpec): File? =
        installer.modelFile(spec).takeIf { installer.status(spec) == ModelStatus.INSTALLED }

    suspend fun import(spec: AiModelSpec, uri: Uri): ModelInstallResult = withContext(Dispatchers.IO) {
        val input = openImportStream(context, uri) ?: return@withContext ModelInstallResult.IO_ERROR
        input.use { installer.install(spec, it) }
    }

    suspend fun delete(spec: AiModelSpec): Boolean = withContext(Dispatchers.IO) { installer.delete(spec) }
}

/** Membuka berkas pilihan pengguna (SAF) untuk diimpor; null bila tidak bisa dibuka. Dipakai bersama impor model dan kamus. */
internal fun openImportStream(context: Context, uri: Uri): java.io.InputStream? = try {
    context.contentResolver.openInputStream(uri)
} catch (e: java.io.IOException) {
    null
} catch (e: SecurityException) {
    null
}
