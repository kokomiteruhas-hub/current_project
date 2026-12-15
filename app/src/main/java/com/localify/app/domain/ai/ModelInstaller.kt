package com.localify.app.domain.ai

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

enum class ModelInstallResult { INSTALLED, NOT_ENOUGH_SPACE, SIZE_MISMATCH, HASH_MISMATCH, IO_ERROR }

enum class ModelStatus { NOT_INSTALLED, INSTALLED }

/**
 * Memasang, memeriksa, dan menghapus berkas model di folder dasar.
 * Kode murni Kotlin (tanpa Android) agar dapat dites di PC.
 * Model lama hanya diganti setelah model baru terbukti valid (ukuran dan SHA-256 cocok).
 */
class ModelInstaller(private val baseDir: File) {

    fun modelDir(spec: AiModelSpec): File = File(baseDir, spec.id)

    fun modelFile(spec: AiModelSpec): File = File(modelDir(spec), MODEL_FILE_NAME)

    fun status(spec: AiModelSpec): ModelStatus {
        val f = modelFile(spec)
        return if (f.isFile && f.length() == spec.sizeBytes) ModelStatus.INSTALLED else ModelStatus.NOT_INSTALLED
    }

    /** Penelepon yang menutup [input]. */
    fun install(spec: AiModelSpec, input: InputStream): ModelInstallResult {
        val dir = modelDir(spec)
        val part = File(dir, "$MODEL_FILE_NAME.part")
        try {
            dir.mkdirs()
            if (!dir.isDirectory) return ModelInstallResult.IO_ERROR
            val needed = spec.sizeBytes + spec.sizeBytes / 10
            if (dir.usableSpace < needed) return ModelInstallResult.NOT_ENOUGH_SPACE

            val digest = MessageDigest.getInstance("SHA-256")
            var total = 0L
            var tooBig = false
            part.outputStream().use { out ->
                val buf = ByteArray(BUFFER_SIZE)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    total += n
                    if (total > spec.sizeBytes) {
                        tooBig = true
                        break
                    }
                    digest.update(buf, 0, n)
                    out.write(buf, 0, n)
                }
            }
            if (tooBig || total != spec.sizeBytes) {
                part.delete()
                return ModelInstallResult.SIZE_MISMATCH
            }
            val hex = digest.digest().joinToString("") { "%02x".format(it) }
            if (hex != spec.sha256) {
                part.delete()
                return ModelInstallResult.HASH_MISMATCH
            }
            Files.move(part.toPath(), modelFile(spec).toPath(), StandardCopyOption.REPLACE_EXISTING)
            return ModelInstallResult.INSTALLED
        } catch (e: IOException) {
            part.delete()
            return ModelInstallResult.IO_ERROR
        }
    }

    /** Hanya menghapus berkas model; tidak menyentuh lirik. */
    fun delete(spec: AiModelSpec): Boolean {
        val dir = modelDir(spec)
        return !dir.exists() || dir.deleteRecursively()
    }

    companion object {
        const val MODEL_FILE_NAME = "model.bin"
        private const val BUFFER_SIZE = 64 * 1024
    }
}
