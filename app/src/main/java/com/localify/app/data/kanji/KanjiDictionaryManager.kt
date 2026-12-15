package com.localify.app.data.kanji

import android.content.Context
import android.net.Uri
import com.localify.app.data.ai.openImportStream
import com.localify.app.domain.ai.ModelInstallResult
import com.localify.app.domain.ai.ModelInstaller
import com.localify.app.domain.ai.ModelStatus
import com.localify.app.domain.lyrics.KanjiDictionaryCatalog
import com.localify.app.domain.lyrics.MorphTokenizer
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Pengelola kamus kanji lengkap opsional (FU-37). Jar diimpor pengguna lewat pemilih file (tanpa INTERNET) ke
 * noBackupFilesDir/kanji dengan cek ukuran dan SHA-256. Bila belum terpasang atau rusak, [tokenizer] mengembalikan
 * null dan pemanggil memakai kamus kecil bawaan.
 */
@Singleton
class KanjiDictionaryManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val spec = KanjiDictionaryCatalog.IPADIC
    private val installer = ModelInstaller(File(context.noBackupFilesDir, "kanji"))
    private val holder = TokenizerHolder {
        if (installer.status(spec) != ModelStatus.INSTALLED) null
        else KuromojiMorphTokenizer.load(installer.modelFile(spec))
    }

    fun status(): ModelStatus = installer.status(spec)

    suspend fun import(uri: Uri): ModelInstallResult = withContext(Dispatchers.IO) {
        val input = openImportStream(context, uri) ?: return@withContext ModelInstallResult.IO_ERROR
        val result = input.use { installer.install(spec, it) }
        if (result == ModelInstallResult.INSTALLED) holder.release()   // muat ulang dari berkas baru
        result
    }

    suspend fun delete(): Boolean = withContext(Dispatchers.IO) {
        holder.release()
        installer.delete(spec)
    }

    /** Pemecah kata dengan kamus lengkap, atau null (belum terpasang/rusak). Pemuatan pertama berat; dilakukan di luar thread utama. */
    suspend fun tokenizer(): MorphTokenizer? = withContext(Dispatchers.Default) { holder.get() }
}
