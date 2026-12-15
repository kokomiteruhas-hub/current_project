package com.localify.app.domain.ai

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.File
import java.security.MessageDigest

class ModelInstallerTest {

    @get:Rule val tmp = TemporaryFolder()

    private val data = ByteArray(300_000) { (it % 251).toByte() }

    private fun sha256Hex(b: ByteArray) =
        MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }

    private fun specFor(b: ByteArray) = AiModelSpec(
        id = "uji",
        displayName = "Model uji",
        tier = "Uji",
        fileName = "uji.bin",
        sizeBytes = b.size.toLong(),
        sha256 = sha256Hex(b),
        license = "MIT"
    )

    private fun corrupted(): ByteArray = data.copyOf().also { it[10] = (it[10] + 1).toByte() }

    @Test fun validStream_isInstalled_andLeavesNoPartFile() {
        val inst = ModelInstaller(tmp.newFolder("m"))
        val spec = specFor(data)
        assertEquals(ModelStatus.NOT_INSTALLED, inst.status(spec))
        assertEquals(ModelInstallResult.INSTALLED, inst.install(spec, ByteArrayInputStream(data)))
        assertEquals(ModelStatus.INSTALLED, inst.status(spec))
        assertArrayEquals(data, inst.modelFile(spec).readBytes())
        assertFalse(File(inst.modelDir(spec), "model.bin.part").exists())
    }

    @Test fun wrongHash_isRejected_andNothingRemains() {
        val inst = ModelInstaller(tmp.newFolder("m"))
        val spec = specFor(data)
        assertEquals(ModelInstallResult.HASH_MISMATCH, inst.install(spec, ByteArrayInputStream(corrupted())))
        assertEquals(ModelStatus.NOT_INSTALLED, inst.status(spec))
        assertFalse(inst.modelFile(spec).exists())
        assertFalse(File(inst.modelDir(spec), "model.bin.part").exists())
    }

    @Test fun wrongSize_isRejected_whenTooShortOrTooLong() {
        val inst = ModelInstaller(tmp.newFolder("m"))
        val spec = specFor(data)
        assertEquals(ModelInstallResult.SIZE_MISMATCH, inst.install(spec, ByteArrayInputStream(data.copyOf(data.size - 1))))
        assertEquals(ModelInstallResult.SIZE_MISMATCH, inst.install(spec, ByteArrayInputStream(data + byteArrayOf(1))))
        assertEquals(ModelStatus.NOT_INSTALLED, inst.status(spec))
        assertFalse(File(inst.modelDir(spec), "model.bin.part").exists())
    }

    @Test fun reinstall_replacesModel_andDeleteClearsFolder() {
        val inst = ModelInstaller(tmp.newFolder("m"))
        val spec = specFor(data)
        assertEquals(ModelInstallResult.INSTALLED, inst.install(spec, ByteArrayInputStream(data)))
        assertEquals(ModelInstallResult.INSTALLED, inst.install(spec, ByteArrayInputStream(data)))
        assertTrue(inst.delete(spec))
        assertEquals(ModelStatus.NOT_INSTALLED, inst.status(spec))
        assertFalse(inst.modelDir(spec).exists())
    }

    @Test fun failedInstall_keepsExistingModel() {
        val inst = ModelInstaller(tmp.newFolder("m"))
        val spec = specFor(data)
        assertEquals(ModelInstallResult.INSTALLED, inst.install(spec, ByteArrayInputStream(data)))
        assertEquals(ModelInstallResult.HASH_MISMATCH, inst.install(spec, ByteArrayInputStream(corrupted())))
        assertEquals(ModelStatus.INSTALLED, inst.status(spec))
        assertArrayEquals(data, inst.modelFile(spec).readBytes())
    }
}
