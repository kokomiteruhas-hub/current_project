package com.localify.app.domain.tags

import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.Files

/** Target dalam memori dengan kegagalan buatan (menirukan DocumentProvider yang tidak atomik). */
private class MemTarget(var data: ByteArray) : TagTarget {
    var denyRead = false
    var denyWrite = false
    /** Jumlah penulisan yang gagal di tengah (menulis sebagian lalu melempar). */
    var failWrites = 0
    var failAlwaysAfterFirst = false
    var corruptNextWrite = false
    var writes = 0
    override fun canWrite(): Boolean = !denyWrite
    override fun openRead(): InputStream { if (denyRead) throw IOException("denied"); return ByteArrayInputStream(data) }
    override fun openWrite(): OutputStream {
        writes++
        val failing = failWrites > 0 || (failAlwaysAfterFirst && writes > 1)
        if (failWrites > 0) failWrites--
        val corrupt = corruptNextWrite.also { corruptNextWrite = false }
        return object : ByteArrayOutputStream() {
            override fun close() {
                super.close()
                val b = toByteArray()
                if (failing) { data = b.copyOf(b.size / 2); throw IOException("tulis gagal") }   // asli sudah terpotong
                data = if (corrupt) b.also { it[it.size / 2] = (it[it.size / 2] + 1).toByte() } else b
            }
        }
    }
}

class SafeTagWriterTest {
    private lateinit var dir: File
    private lateinit var writer: SafeTagWriter
    private val edit = TagEdit(mapOf(TagField.TITLE to "Baru", TagField.ARTIST to "Seniman"))

    @Before fun setUp() { dir = Files.createTempDirectory("tagtest").toFile(); writer = SafeTagWriter(File(dir, "work"), File(dir, "bak")) }
    @After fun tearDown() { dir.deleteRecursively() }

    private fun backups() = File(dir, "bak").listFiles().orEmpty().toList()

    @Test fun success_writesVerifiedFile_keepsAudio_andRemovesBackup() {
        val src = TagFixtures.mp3(); val t = MemTarget(src)
        val r = writer.write(t, edit)
        assertTrue(r is SafeTagWriter.Outcome.Saved)
        val read = Id3v2Codec.read(ByteArrayInputStream(t.data))
        assertEquals("Baru", read.fields[TagField.TITLE]); assertEquals("Seniman", read.fields[TagField.ARTIST])
        assertArrayEquals(src.copyOfRange(Id3v2Codec.read(ByteArrayInputStream(src)).audioOffset.toInt(), src.size), t.data.copyOfRange(read.audioOffset.toInt(), t.data.size))
        assertTrue(backups().isEmpty())
    }

    @Test fun flacSuccess_works() {
        val t = MemTarget(TagFixtures.flac())
        assertTrue(writer.write(t, TagEdit(mapOf(TagField.GENRE to "Jazz"), CoverEdit.Replace(CoverImage(byteArrayOf(1, 2, 3), "image/jpeg", 10, 10)))) is SafeTagWriter.Outcome.Saved)
        assertEquals("Jazz", FlacCodec.read(ByteArrayInputStream(t.data)).fields[TagField.GENRE])
    }

    @Test fun unsupportedFormat_rejected_originalUntouched() {
        for (src in listOf("OggS".toByteArray() + ByteArray(2000), "RIFF".toByteArray() + ByteArray(2000), ByteArray(40) { 0 })) {
            val t = MemTarget(src.copyOf())
            val r = writer.write(t, edit)
            assertTrue(r is SafeTagWriter.Outcome.Rejected)
            assertArrayEquals(src, t.data); assertEquals(0, t.writes)
        }
        assertTrue(backups().isEmpty())
    }

    @Test fun noChanges_orUnreadable_rejected() {
        assertTrue(writer.write(MemTarget(TagFixtures.mp3()), TagEdit(emptyMap())) is SafeTagWriter.Outcome.Rejected)
        val t = MemTarget(TagFixtures.mp3()).also { it.denyRead = true }
        assertTrue(writer.write(t, edit) is SafeTagWriter.Outcome.Rejected); assertEquals(0, t.writes)
    }

    @Test fun noWritePermission_rejected_beforeAnythingHappens() {
        val src = TagFixtures.mp3(); val t = MemTarget(src.copyOf()).also { it.denyWrite = true }
        val r = writer.write(t, edit)
        assertTrue(r is SafeTagWriter.Outcome.Rejected); assertArrayEquals(src, t.data); assertEquals(0, t.writes); assertTrue(backups().isEmpty())
    }

    @Test fun corruptTag_rejected_beforeAnyWrite() {
        val t = MemTarget(TagFixtures.mp3().copyOf(40))
        assertTrue(writer.write(t, edit) is SafeTagWriter.Outcome.Rejected); assertEquals(0, t.writes)
    }

    @Test fun writeFailsMidway_originalIsRestoredAndVerified() {
        val src = TagFixtures.mp3(); val t = MemTarget(src.copyOf()).also { it.failWrites = 1 }
        val r = writer.write(t, edit)
        assertTrue(r is SafeTagWriter.Outcome.FailedRestored)
        assertArrayEquals(src, t.data)                       // berkas asli utuh walau penulisan pertama memotongnya
        assertTrue(backups().isEmpty())
    }

    @Test fun silentCorruption_isDetectedByReadBack_andRestored() {
        val src = TagFixtures.flac(); val t = MemTarget(src.copyOf()).also { it.corruptNextWrite = true }
        val r = writer.write(t, TagEdit(mapOf(TagField.TITLE to "X")))
        assertTrue(r is SafeTagWriter.Outcome.FailedRestored)
        assertArrayEquals(src, t.data)
    }

    @Test fun writeAndRestoreBothFail_backupIsKept_andIdenticalToOriginal() {
        val src = TagFixtures.mp3(); val t = MemTarget(src.copyOf()).also { it.failWrites = 1; it.failAlwaysAfterFirst = true }
        // penulisan pertama gagal (failWrites), pemulihan (penulisan ke-2) juga gagal
        t.failWrites = 2
        val r = writer.write(t, edit)
        assertTrue(r is SafeTagWriter.Outcome.FailedNotRestored)
        val backup = (r as SafeTagWriter.Outcome.FailedNotRestored).backup
        assertTrue(backup.exists()); assertArrayEquals(src, backup.readBytes())
    }

    @Test fun extraValidatorFailure_rejects_withoutTouchingOriginal() {
        val src = TagFixtures.mp3(); val t = MemTarget(src.copyOf())
        val r = writer.write(t, edit) { "Pemutar tidak dapat membuka hasil." }
        assertTrue(r is SafeTagWriter.Outcome.Rejected); assertArrayEquals(src, t.data); assertEquals(0, t.writes)
    }

    @Test fun fieldRemoval_andCoverRemoval_verified() {
        val t = MemTarget(TagFixtures.mp3())
        val r = writer.write(t, TagEdit(mapOf(TagField.ALBUM to ""), CoverEdit.Remove))
        assertTrue(r is SafeTagWriter.Outcome.Saved)
        val read = Id3v2Codec.read(ByteArrayInputStream(t.data))
        assertNull(read.fields[TagField.ALBUM]); assertNull(read.cover); assertNotNull(read.fields[TagField.TITLE])
    }
}
