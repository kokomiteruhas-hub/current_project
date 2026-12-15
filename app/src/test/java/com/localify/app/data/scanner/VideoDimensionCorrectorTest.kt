package com.localify.app.data.scanner

import com.localify.app.data.local.SettingKeys
import com.localify.app.data.local.dao.SettingsDao
import com.localify.app.data.local.dao.VideoDao
import com.localify.app.data.local.dao.VideoRef
import com.localify.app.data.local.entity.AppSetting
import com.localify.app.domain.video.VideoDisplayDimensions
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.lang.reflect.Proxy

class VideoDimensionCorrectorTest {
    private class FakeSettingsDao : SettingsDao {
        val store = HashMap<String, String>()
        var failPutKey: String? = null
        override fun observe(key: String): Flow<String?> = MutableStateFlow(store[key])
        override suspend fun get(key: String): String? = store[key]
        override suspend fun put(item: AppSetting) { if (item.key == failPutKey) throw IllegalStateException("put gagal"); store[item.key] = item.value }
        override suspend fun delete(key: String) { store.remove(key) }
    }

    /** VideoDao palsu lewat Proxy: hanya tiga query yang dipakai Corrector; selainnya gagal keras supaya pemakaian tak terduga terlihat. */
    private class FakeVideoDao {
        class Row(val id: String, val uri: String, var w: Int, var h: Int, var missing: Boolean = false, var excluded: Boolean = false)
        val rows = java.util.TreeMap<String, Row>()
        var updateCalls = 0
        var failUpdateAtCall = -1
        val dao: VideoDao = Proxy.newProxyInstance(VideoDao::class.java.classLoader, arrayOf(VideoDao::class.java)) { _, m, a ->
            when (m.name) {
                "getNonMissingRefsAfter" -> rows.values.filter { !it.missing && it.id > (a[0] as String) }.take(a[1] as Int).map { VideoRef(it.id, it.uri) }
                "getRefsByIds" -> (a[0] as List<*>).mapNotNull { rows[it]?.takeIf { r -> !r.missing } }.map { VideoRef(it.id, it.uri) }
                "updateDisplaySize" -> {
                    updateCalls++
                    if (updateCalls == failUpdateAtCall) throw IllegalStateException("DAO gagal")
                    val r = rows.getValue(a[0] as String); val w = a[1] as Int; val h = a[2] as Int
                    if (r.w != w || r.h != h) { r.w = w; r.h = h; 1 } else 0
                }
                "toString" -> "FakeVideoDao"; "hashCode" -> 0; "equals" -> false
                else -> throw UnsupportedOperationException(m.name)
            }
        } as VideoDao
        fun add(id: String, w: Int, h: Int, missing: Boolean = false, excluded: Boolean = false) = Row(id, "content://v/$id", w, h, missing, excluded).also { rows[id] = it }
    }

    private class FakeSource : VideoDimsSource {
        val dims = HashMap<String, VideoTrackDims?>()
        val throwing = HashSet<String>()
        val reads = ArrayList<String>()
        /** Ukuran tampil dari data mentah trek + PAR + rotasi (rumus produksi), seperti VideoTrackReader.displayOf. */
        fun track(id: String, w: Int, h: Int, parN: Int?, parD: Int?, rot: Int) {
            dims["content://v/$id"] = VideoDisplayDimensions.of(w, h, parN, parD, rot)?.let { VideoTrackDims(it.first, it.second) }
        }
        override fun read(uri: String): VideoTrackDims? { reads += uri; if (uri in throwing) throw RuntimeException("baca gagal"); return dims[uri] }
    }

    private fun id(i: Int) = "v%04d".format(i)
    private fun setup(): Triple<FakeVideoDao, FakeSource, FakeSettingsDao> = Triple(FakeVideoDao(), FakeSource(), FakeSettingsDao())
    private fun corrector(t: Triple<FakeVideoDao, FakeSource, FakeSettingsDao>) = VideoDimensionCorrector(t.second, t.first.dao, t.third)

    @Test fun correctsAnamorphic81over256_and3over8() = runBlocking {
        val t = setup()
        t.first.add("a", 1280, 720); t.second.track("a", 1280, 720, 81, 256, 0)
        t.first.add("b", 1080, 720); t.second.track("b", 1080, 720, 3, 8, 0)
        val s = corrector(t).runOnce()
        assertEquals(405 to 720, t.first.rows["a"]!!.w to t.first.rows["a"]!!.h)
        assertEquals(405 to 720, t.first.rows["b"]!!.w to t.first.rows["b"]!!.h)
        assertEquals(2, s.updated); assertTrue(s.initialPassDone)
        assertEquals("1", t.third.store[SettingKeys.VIDEO_DIM_FIX_DONE])
    }

    @Test fun par1WithoutRotation_isLeftAlone() = runBlocking {
        val t = setup()
        t.first.add("a", 1920, 1080); t.second.track("a", 1920, 1080, 1, 1, 0)
        t.first.add("b", 1920, 1080); t.second.track("b", 1920, 1080, null, null, 0)
        val s = corrector(t).runOnce()
        assertEquals(0, s.updated); assertEquals(2, s.skipped)
        assertEquals(1920 to 1080, t.first.rows["a"]!!.w to t.first.rows["a"]!!.h)
    }

    @Test fun rotation90And270_swapSides_180_keepsSides() = runBlocking {
        val t = setup()
        for ((n, rot) in listOf("r90" to 90, "r180" to 180, "r270" to 270)) { t.first.add(n, 1920, 1080); t.second.track(n, 1920, 1080, 1, 1, rot) }
        corrector(t).runOnce()
        assertEquals(1080 to 1920, t.first.rows["r90"]!!.w to t.first.rows["r90"]!!.h)
        assertEquals(1920 to 1080, t.first.rows["r180"]!!.w to t.first.rows["r180"]!!.h)
        assertEquals(1080 to 1920, t.first.rows["r270"]!!.w to t.first.rows["r270"]!!.h)
    }

    @Test fun parAndRotationCombined() = runBlocking {
        val t = setup()
        t.first.add("a", 1280, 720); t.second.track("a", 1280, 720, 81, 256, 90)
        t.first.add("b", 1280, 720); t.second.track("b", 1280, 720, 81, 256, 180)
        corrector(t).runOnce()
        assertEquals(720 to 405, t.first.rows["a"]!!.w to t.first.rows["a"]!!.h)
        assertEquals(405 to 720, t.first.rows["b"]!!.w to t.first.rows["b"]!!.h)
    }

    @Test fun alreadyCorrect_isSkipped_noChange() = runBlocking {
        val t = setup()
        t.first.add("a", 405, 720); t.second.track("a", 1280, 720, 81, 256, 0)
        val s = corrector(t).runOnce()
        assertEquals(0, s.updated); assertEquals(1, s.skipped)
    }

    @Test fun idempotent_secondRunDoesNothing_andReadsNothing() = runBlocking {
        val t = setup()
        t.first.add("a", 1280, 720); t.second.track("a", 1280, 720, 81, 256, 0)
        val c = corrector(t)
        c.runOnce(); val reads = t.second.reads.size
        val s2 = c.runOnce()
        assertEquals(0, s2.checked); assertTrue(s2.initialPassDone); assertEquals(reads, t.second.reads.size)
        // pass baru dengan penanda dihapus: tidak ada perubahan tambahan (nilai sudah sama)
        t.third.store.remove(SettingKeys.VIDEO_DIM_FIX_DONE); t.third.store.remove(SettingKeys.VIDEO_DIM_FIX_CURSOR)
        assertEquals(0, c.runOnce().updated)
    }

    @Test fun resume_afterDaoFailureOnSecondPage_doesNotRepeatFirstPage_andNeverSkipsRows() = runBlocking {
        val t = setup()
        for (i in 0 until 250) { t.first.add(id(i), 1280, 720); t.second.track(id(i), 1280, 720, 81, 256, 0) }
        t.first.failUpdateAtCall = 150 // di halaman kedua (baris 100..199)
        val c = corrector(t)
        try { c.runOnce(); fail("harus gagal") } catch (_: IllegalStateException) { }
        assertNull(t.third.store[SettingKeys.VIDEO_DIM_FIX_DONE])
        assertEquals(id(99), t.third.store[SettingKeys.VIDEO_DIM_FIX_CURSOR]) // kursor hanya sampai halaman yang selesai
        t.second.reads.clear()
        t.first.failUpdateAtCall = -1
        val s = c.runOnce()
        assertEquals(150, t.second.reads.size) // lanjut dari baris 100: halaman pertama tidak dibaca ulang
        assertTrue(s.initialPassDone); assertEquals("1", t.third.store[SettingKeys.VIDEO_DIM_FIX_DONE])
        assertTrue(t.first.rows.values.all { it.w == 405 && it.h == 720 }) // tidak ada baris terlewat
    }

    @Test fun cursorSaveFailure_isNotDone_andRetryIsHarmless() = runBlocking {
        val t = setup()
        t.first.add("a", 1280, 720); t.second.track("a", 1280, 720, 81, 256, 0)
        t.third.failPutKey = SettingKeys.VIDEO_DIM_FIX_CURSOR
        val c = corrector(t)
        try { c.runOnce(); fail("harus gagal") } catch (_: IllegalStateException) { }
        assertNull(t.third.store[SettingKeys.VIDEO_DIM_FIX_DONE])
        t.third.failPutKey = null
        val s = c.runOnce()
        assertEquals(0, s.updated); assertEquals(1, s.skipped) // sudah benar dari percobaan pertama
        assertEquals("1", t.third.store[SettingKeys.VIDEO_DIM_FIX_DONE])
    }

    @Test fun doneFlagFailure_leavesNoDoneMarker() = runBlocking {
        val t = setup()
        t.first.add("a", 1280, 720); t.second.track("a", 1280, 720, 81, 256, 0)
        t.third.failPutKey = SettingKeys.VIDEO_DIM_FIX_DONE
        try { corrector(t).runOnce(); fail("harus gagal") } catch (_: IllegalStateException) { }
        assertNull(t.third.store[SettingKeys.VIDEO_DIM_FIX_DONE])
    }

    @Test fun unreadableFile_doesNotStopPass_andIsRetriedBoundedTimes() = runBlocking {
        val t = setup()
        t.first.add("a", 1280, 720); t.second.track("a", 1280, 720, 81, 256, 0)
        t.first.add("bad", 1280, 720) // tidak ada entri di source => null
        t.first.add("thrower", 1280, 720); t.second.throwing += "content://v/thrower"
        t.first.add("z", 1080, 720); t.second.track("z", 1080, 720, 3, 8, 0)
        val c = corrector(t)
        val s = c.runOnce()
        assertEquals(2, s.updated); assertEquals(2, s.unreadable) // baris lain tetap diproses
        assertEquals("1", t.third.store[SettingKeys.VIDEO_DIM_FIX_DONE]) // pass selesai, kegagalan dicatat untuk dicoba ulang
        assertEquals("bad:1,thrower:1", t.third.store[SettingKeys.VIDEO_DIM_FIX_RETRY])
        val r2 = c.retryPending(); assertEquals(2, r2.unreadable) // percobaan ke-2
        val r3 = c.retryPending(); assertEquals(2, r3.gaveUp) // percobaan ke-3 gagal: dilepas, tidak berulang tanpa batas
        assertNull(t.third.store[SettingKeys.VIDEO_DIM_FIX_RETRY])
        val before = t.second.reads.size
        assertEquals(0, c.retryPending().checked); assertEquals(before, t.second.reads.size)
    }

    @Test fun transientFailure_isCorrectedOnRetry() = runBlocking {
        val t = setup()
        t.first.add("a", 1280, 720)
        val c = corrector(t)
        assertEquals(1, c.runOnce().unreadable)
        t.second.track("a", 1280, 720, 81, 256, 0) // berkas kini terbaca
        val r = c.retryPending()
        assertEquals(1, r.updated)
        assertEquals(405 to 720, t.first.rows["a"]!!.w to t.first.rows["a"]!!.h)
        assertNull(t.third.store[SettingKeys.VIDEO_DIM_FIX_RETRY])
    }

    @Test fun excludedRowsAreCorrected_missingRowsSkipped_flagsUntouched_thenRestoredViaRunFor() = runBlocking {
        val t = setup()
        t.first.add("ex", 1280, 720, excluded = true); t.second.track("ex", 1280, 720, 81, 256, 0)
        val miss = t.first.add("miss", 1280, 720, missing = true); t.second.track("miss", 1280, 720, 81, 256, 0)
        val c = corrector(t)
        c.runOnce()
        assertEquals(405, t.first.rows["ex"]!!.w); assertTrue(t.first.rows["ex"]!!.excluded)
        assertEquals(1280, miss.w); assertTrue(miss.missing) // hilang: tidak dibaca dan statusnya tidak diubah
        assertFalse(t.second.reads.contains("content://v/miss"))
        miss.missing = false // dipulihkan oleh pemindaian
        val s = c.runFor(listOf("miss"))
        assertEquals(1, s.updated); assertEquals(405, miss.w); assertFalse(miss.missing)
    }

    @Test fun newVideosAreCorrected_evenWhenInitialPassFailed() = runBlocking {
        val t = setup()
        t.first.add("old", 1280, 720); t.second.track("old", 1280, 720, 81, 256, 0)
        t.first.failUpdateAtCall = 1
        val c = corrector(t)
        try { c.runOnce(); fail("harus gagal") } catch (_: IllegalStateException) { }
        t.first.failUpdateAtCall = -1
        t.first.add("new", 1080, 720); t.second.track("new", 1080, 720, 3, 8, 0)
        val s = c.runFor(listOf("new")) // proses terpisah: tidak bergantung pada hasil runOnce
        assertEquals(1, s.updated); assertEquals(405, t.first.rows["new"]!!.w)
        assertNull(t.third.store[SettingKeys.VIDEO_DIM_FIX_DONE])
    }

    @Test fun runFor_emptyAndUnknownIds_areNoOps() = runBlocking {
        val t = setup()
        val c = corrector(t)
        assertEquals(DimFixStats(), c.runFor(emptyList()))
        assertEquals(0, c.runFor(listOf("nope")).checked)
    }

    @Test fun newVideoUnreadable_goesToRetryList() = runBlocking {
        val t = setup()
        t.first.add("n", 1280, 720)
        val c = corrector(t)
        assertEquals(1, c.runFor(listOf("n")).unreadable)
        assertEquals("n:1", t.third.store[SettingKeys.VIDEO_DIM_FIX_RETRY])
    }
}
