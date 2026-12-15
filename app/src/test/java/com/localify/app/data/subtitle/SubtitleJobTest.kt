package com.localify.app.data.subtitle

import com.localify.app.domain.ai.DeviceStatus
import com.localify.app.domain.ai.ProtectionSettings
import com.localify.app.domain.ai.RawSegment
import com.localify.app.domain.ai.RecognizeError
import com.localify.app.domain.ai.RecognizeResult
import com.localify.app.domain.audio.AudioDecodeError
import com.localify.app.domain.audio.AudioDecodeResult
import com.localify.app.domain.video.SubtitleCue
import com.localify.app.domain.video.SubtitleParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.security.MessageDigest

/** M2(c): store (sewa, epoch, tulis bersyarat, pagar pengambilalihan), rekonsiliasi murni, dan generator dengan pengenal tiruan. */
class SubtitleJobTest {
    @get:Rule val tmp = TemporaryFolder()
    private var clock = 1_000_000L
    private fun store(dir: File = File(tmp.root, "slot")) = SubtitleJobStore(dir) { clock }

    private fun manifest(total: Long = 100_000, chunk: Long = 30_000, user: Boolean = true) = SubtitleManifest(
        jobId = "j1", videoId = "v1", mediaKey = "k1", title = "Video", uri = "content://x/1", modelId = "whisper-small-q5_1", language = "auto",
        chunkMs = chunk, totalMs = total, sizeBytes = 500L, totalChunks = com.localify.app.domain.subtitle.SubtitleSegmenter.plan(total, chunk).size,
        createdMs = clock, userInitiated = user
    )

    private fun hash(f: File): String = if (!f.exists()) "-" else MessageDigest.getInstance("SHA-256").digest(f.readBytes()).joinToString("") { "%02x".format(it) }
    private fun dirHash(s: File) = (s.listFiles() ?: emptyArray()).filter { !it.name.endsWith(".tmp") }.sortedBy { it.name }.joinToString("|") { it.name + ":" + hash(it) }

    // ---------- Sewa dan epoch ----------

    @Test fun lease_acquireIsExclusive_untilHeartbeatGoesStale() {
        val s = store(); assertTrue(s.create(manifest()))
        val a = s.acquire("A")!!
        assertEquals(1, a.epoch); assertEquals(SubStatus.RUNNING, a.status)
        assertNull(s.acquire("B"))                                  // sewa segar
        clock += SubtitleJobStore.STALE_MS + 1
        val b = s.acquire("B")!!
        assertEquals(2, b.epoch)
        try { s.commit("A", 1) { it }; throw AssertionError("harus ditolak") } catch (e: LeaseLostException) { }
    }

    @Test fun staleWorker_cannotOverwriteManifestOrChunks_afterTakeover() {
        val s = store(); s.create(manifest())
        val a = s.acquire("A")!!
        s.writeChunk("A", a.epoch, 0, listOf(SubtitleCue(1000, 2000, "satu")))
        assertTrue(s.fence() is SubtitleJobStore.Fence.Ok)
        val b = s.acquire("B")!!
        s.writeChunk("B", b.epoch, 1, listOf(SubtitleCue(31_000, 32_000, "dua")))
        val before = dirHash(File(tmp.root, "slot"))
        // worker lama menulis terlambat: semua ditolak dan berkas tidak berubah (hash sama)
        for (attempt in listOf<() -> Unit>(
            { s.commit("A", a.epoch) { it.copy(nextChunk = 3) } },
            { s.writeChunk("A", a.epoch, 0, listOf(SubtitleCue(0, 1, "TIMPA"))) },
            { s.writeChunk("A", a.epoch, 2, listOf(SubtitleCue(0, 1, "BARU"))) },
            { s.writeResult("A", a.epoch, "x") },
            { s.heartbeat("A", a.epoch) }
        )) { try { attempt(); throw AssertionError("harus ditolak") } catch (e: LeaseLostException) { } }
        assertEquals(before, dirHash(File(tmp.root, "slot")))
        assertEquals("satu", s.readChunks(2)[0].single().text)
    }

    @Test fun fence_setsPausedInterrupted_andIsLimitedToThreeTakeoversPer10Minutes() {
        val s = store(); s.create(manifest()); s.acquire("A")
        repeat(3) { val f = s.fence(); assertTrue(f is SubtitleJobStore.Fence.Ok); assertEquals("INTERRUPTED", (f as SubtitleJobStore.Fence.Ok).m.reason); s.acquire("W$it") ; clock += 1000 }
        val f4 = s.fence()
        assertTrue(f4 is SubtitleJobStore.Fence.TooMany)
        assertEquals(SubStatus.FAILED, (f4 as SubtitleJobStore.Fence.TooMany).m.status); assertEquals("STUCK", f4.m.reason)
    }

    @Test fun fence_windowResetsAfter10Minutes() {
        val s = store(); s.create(manifest()); s.acquire("A")
        repeat(3) { s.fence(); s.acquire("W$it") }
        clock += SubtitleJobStore.TAKEOVER_WINDOW_MS + 1
        assertTrue(s.fence() is SubtitleJobStore.Fence.Ok)
    }

    @Test fun userChange_bumpsEpoch_soRunningWorkerIsRejected() {
        val s = store(); s.create(manifest()); val a = s.acquire("A")!!
        s.userChange { it.copy(status = SubStatus.CANCELLED) }
        try { s.heartbeat("A", a.epoch); throw AssertionError() } catch (e: LeaseLostException) { }
        assertNull(s.acquire("B"))                                   // terminal: tidak bisa diambil
    }

    @Test fun cancel_removesAllJobFiles_andFreesTheSlot_butFailedKeepsCheckpointsForRetry() {
        val dir = File(tmp.root, "slot")
        val s = store(); s.create(manifest()); val a = s.acquire("A")!!
        s.writeChunk("A", a.epoch, 0, listOf(SubtitleCue(1000, 2000, "satu"))); s.writeResult("A", a.epoch, "x")
        s.release("A", a.epoch) { it.copy(status = SubStatus.FAILED, reason = "RECOGNITION_FAILED") }
        assertTrue(File(dir, "chunk_0.ass").isFile)                       // gagal: titik pulih tetap ada untuk Coba lagi
        s.userChange { it.copy(status = SubStatus.CANCELLED) }
        assertFalse(dir.exists()); assertTrue(s.isFree()); assertNull(s.refresh())
    }

    @Test fun acquire_removesOrphanTmpFiles_butKeepsCheckpoints() {
        val dir = File(tmp.root, "slot")
        val s = store(); s.create(manifest()); val a = s.acquire("A")!!
        s.writeChunk("A", a.epoch, 0, listOf(SubtitleCue(1000, 2000, "satu")))
        File(dir, "chunk_1.ass.1.tmp").writeText("setengah"); File(dir, "manifest.A.1.tmp").writeText("setengah")
        clock += SubtitleJobStore.STALE_MS + 1
        s.acquire("B")
        assertTrue(dir.listFiles()!!.none { it.name.endsWith(".tmp") }); assertTrue(File(dir, "chunk_0.ass").isFile)
    }

    @Test fun acquireRefusesReadyBlockedAndTerminal() {
        for (st in listOf(SubStatus.READY, SubStatus.BLOCKED, SubStatus.SAVED, SubStatus.FAILED, SubStatus.CANCELLED)) {
            val s = store(File(tmp.root, "s_$st")); s.create(manifest().copy(status = st)); assertNull(st.name, s.acquire("A"))
        }
    }

    @Test fun createRefusedWhileJobIsNotFinal_oneSlotGlobally() {
        val s = store(); assertTrue(s.create(manifest()))
        assertFalse(s.create(manifest().copy(jobId = "j2")))
        s.userChange { it.copy(status = SubStatus.CANCELLED) }
        assertTrue(s.create(manifest().copy(jobId = "j2")))
        assertEquals("j2", s.refresh()!!.jobId)
    }

    @Test fun corruptManifest_isDiscardedSafely() {
        val s = store(); s.create(manifest())
        File(tmp.root, "slot/manifest.properties").writeText("bukan manifest")
        assertNull(s.refresh()); assertTrue(s.isFree())
    }

    @Test fun manifestRoundTrip_survivesNewStoreInstance_likeProcessDeath() {
        val s = store(); s.create(manifest(user = false)); val a = s.acquire("A")!!
        s.writeChunk("A", a.epoch, 0, listOf(SubtitleCue(1000, 2000, "satu")))
        s.commit("A", a.epoch) { it.copy(nextChunk = 1) }
        val s2 = store()                                              // proses baru, berkas sama
        val m = s2.refresh()!!
        assertEquals(1, m.nextChunk); assertEquals("A", m.leaseOwner); assertFalse(m.userInitiated)
        assertEquals("satu", s2.readChunks(1)[0].single().text)
    }

    @Test fun concurrentWriters_atMostOneOwnerPerEpoch_oldOneNeverPersists() {
        repeat(30) { round ->
            val s = store(File(tmp.root, "c$round")); s.create(manifest()); val a = s.acquire("A")!!
            val writes = Thread { repeat(50) { i -> try { s.writeChunk("A", a.epoch, i % 3, listOf(SubtitleCue(0, 1, "A$i"))) } catch (e: LeaseLostException) { return@Thread } } }
            writes.start()
            s.fence(); val b = s.acquire("B")!!
            writes.join()
            val owner = s.refresh()!!
            assertEquals("B", owner.leaseOwner); assertEquals(b.epoch, owner.epoch)
            // setelah pagar, tidak ada tulisan A yang boleh masuk
            val snapshot = dirHash(File(tmp.root, "c$round"))
            try { s.writeChunk("A", a.epoch, 0, listOf(SubtitleCue(0, 1, "late"))) } catch (e: LeaseLostException) { }
            assertEquals(snapshot, dirHash(File(tmp.root, "c$round")))
        }
    }

    // ---------- Rekonsiliasi murni ----------

    private val now = 10_000_000L
    private fun run(status: SubStatus, hb: Long) = manifest().copy(status = status, heartbeatMs = hb, leaseOwner = if (status == SubStatus.RUNNING) "A" else null)
    private fun entry(tick: Long) = SubtitleRunRegistry.Entry("A", tick) { }

    @Test fun reconcile_ghost_runningManifestStaleHeartbeat_noRegisteredWorker_takesOver() {
        assertEquals(ReconcileAction.TakeOver, SubtitleReconciler.decide(run(SubStatus.RUNNING, now - 100_000), WorkState.RUNNING, null, now))
    }
    @Test fun reconcile_stuck_registeredButTickStale_takesOver() {
        assertEquals(ReconcileAction.TakeOver, SubtitleReconciler.decide(run(SubStatus.RUNNING, now - 100_000), WorkState.RUNNING, entry(now - 100_000), now))
    }
    @Test fun reconcile_lateWriteOnly_freshMemoryTick_noTakeover() {
        assertEquals(ReconcileAction.None, SubtitleReconciler.decide(run(SubStatus.RUNNING, now - 100_000), WorkState.RUNNING, entry(now - 1_000), now))
    }
    @Test fun reconcile_healthyRunning_noAction() {
        assertEquals(ReconcileAction.None, SubtitleReconciler.decide(run(SubStatus.RUNNING, now - 1_000), WorkState.RUNNING, entry(now), now))
    }
    @Test fun reconcile_staleLeaseButWorkEnqueued_noReplace_nextWorkerAcquires() {
        assertEquals(ReconcileAction.None, SubtitleReconciler.decide(run(SubStatus.RUNNING, now - 100_000), WorkState.ENQUEUED, null, now))
    }
    @Test fun reconcile_runningManifestButNoWorkAtAll_takesOver() {
        assertEquals(ReconcileAction.TakeOver, SubtitleReconciler.decide(run(SubStatus.RUNNING, now - 1_000), WorkState.NONE, null, now))
    }
    @Test fun reconcile_pausedWithoutWork_enqueuesDelayed_queuedEnqueuesNow() {
        assertEquals(ReconcileAction.Enqueue(SubtitleReconciler.RETRY_DELAY_MS), SubtitleReconciler.decide(run(SubStatus.PAUSED, now), WorkState.NONE, null, now))
        assertEquals(ReconcileAction.Enqueue(0), SubtitleReconciler.decide(run(SubStatus.QUEUED, now), WorkState.FINISHED, null, now))
        assertEquals(ReconcileAction.None, SubtitleReconciler.decide(run(SubStatus.PAUSED, now), WorkState.ENQUEUED, null, now))
    }
    @Test fun reconcile_readyWithRunningWork_isLeftAlone_soResultIsNeverLostToALateCancel() {
        assertEquals(ReconcileAction.None, SubtitleReconciler.decide(run(SubStatus.READY, now), WorkState.RUNNING, null, now))
        assertEquals(ReconcileAction.CancelWork, SubtitleReconciler.decide(run(SubStatus.READY, now), WorkState.ENQUEUED, null, now))
    }

    @Test fun reconcile_terminalBlocked_cancelActiveWork_orphanWorkCancelled() {
        for (st in listOf(SubStatus.SAVED, SubStatus.FAILED, SubStatus.CANCELLED, SubStatus.BLOCKED)) {
            assertEquals(ReconcileAction.CancelWork, SubtitleReconciler.decide(run(st, now), WorkState.ENQUEUED, null, now))
            assertEquals(ReconcileAction.None, SubtitleReconciler.decide(run(st, now), WorkState.NONE, null, now))
        }
        assertEquals(ReconcileAction.CancelWork, SubtitleReconciler.decide(null, WorkState.RUNNING, null, now))
    }

    // ---------- Generator dengan pengenal tiruan ----------

    private class Env(val s: SubtitleJobStore, val m: SubtitleManifest) {
        var recognizeCalls = 0
        var busyFirst = 0
        var lyrics = false
        var playing = false
        var status = DeviceStatus(80, false, false, 0, Long.MAX_VALUE)
        var settings = ProtectionSettings()
        var failWith: RecognizeError? = null
        var onRecognize: (Int) -> Unit = {}
        var sourceCheck: SourceCheck = SourceCheck.Ok(500L, 100_000)
        var decodeError: AudioDecodeError? = null
    }

    private fun gen(e: Env, pauses: MutableList<Long> = ArrayList()) = SubtitleGenerator(
        store = e.s,
        check = { e.sourceCheck },
        decode = { _, _ -> e.decodeError?.let { AudioDecodeResult.Failed(it) } ?: AudioDecodeResult.Ok(FloatArray(16_000)) },
        recognize = { _, _ ->
            val n = ++e.recognizeCalls
            e.onRecognize(n)
            when {
                e.busyFirst > 0 -> { e.busyFirst--; RecognizeResult.Failed(RecognizeError.BUSY) }
                e.failWith != null -> RecognizeResult.Failed(e.failWith!!)
                else -> RecognizeResult.Ok(listOf(RawSegment(1000, 3000, "kalimat $n")), 10)
            }
        },
        deviceStatus = { e.status }, protection = { e.settings }, lyricsActive = { e.lyrics }, playbackActive = { e.playing },
        now = { clock }, pause = { pauses += it }, tickMs = 20L
    )

    private fun env(user: Boolean = true): Env {
        val s = store(File(tmp.root, "g${System.nanoTime()}")); val m = manifest(user = user); s.create(m); return Env(s, m)
    }

    @Test fun generator_runsAllChunks_writesReadyResult_withCheckpoints() = runBlocking {
        val e = env(); val a = e.s.acquire("A")!!
        val progress = ArrayList<Int>()
        assertEquals(GenOutcome.Done, gen(e).run("A", a.epoch) { progress += it })
        val m = e.s.refresh()!!
        assertEquals(SubStatus.READY, m.status); assertEquals(4, m.nextChunk); assertEquals(4, e.recognizeCalls)
        assertEquals(listOf(25, 50, 75, 100), progress)
        val cues = SubtitleParser.parse(e.s.resultText()!!)
        assertEquals(listOf("kalimat 1", "kalimat 2", "kalimat 3", "kalimat 4"), cues.map { it.text })
        assertEquals(listOf(1000L, 31_000L, 61_000L, 91_000L), cues.map { it.startMs })   // waktu potongan digeser ke waktu video
    }

    @Test fun generator_resumeAfterProcessDeath_skipsDoneChunks_sameResult() = runBlocking {
        val straight = env(); val sa = straight.s.acquire("A")!!; gen(straight).run("A", sa.epoch)
        val e = env(); val a = e.s.acquire("A")!!
        e.onRecognize = { n -> if (n == 3) throw CancellationException("proses mati") }
        try { gen(e).run("A", a.epoch); throw AssertionError() } catch (x: CancellationException) { }
        assertEquals(2, e.s.refresh()!!.nextChunk)                    // checkpoint potongan 0 dan 1
        clock += SubtitleJobStore.STALE_MS + 1                        // detak lama basi -> worker baru boleh mengambil sewa
        val b = e.s.acquire("B")!!
        e.onRecognize = {}; e.recognizeCalls = 2                      // dua potongan pertama sudah dikenali sebelumnya
        assertEquals(GenOutcome.Done, gen(e).run("B", b.epoch))
        assertEquals(4, e.recognizeCalls)                             // hanya dua potongan tersisa yang diproses
        assertEquals(SubtitleParser.parse(straight.s.resultText()!!).map { it.startMs }, SubtitleParser.parse(e.s.resultText()!!).map { it.startMs })
    }

    @Test fun generator_busyIsTemporary_neverFailed() = runBlocking {
        val e = env(); val a = e.s.acquire("A")!!; e.busyFirst = 100
        val pauses = ArrayList<Long>()
        val o = gen(e, pauses).run("A", a.epoch)
        assertEquals(GenOutcome.Paused("ENGINE_BUSY"), o)
        assertEquals(listOf(2_000L, 4_000L, 8_000L, 16_000L, 30_000L), pauses)   // backoff bertahap lalu jeda
        e.busyFirst = 2; e.s.release("A", a.epoch) { it.copy(status = SubStatus.PAUSED) }
        clock += SubtitleJobStore.STALE_MS + 1
        val b = e.s.acquire("B")!!
        assertEquals(GenOutcome.Done, gen(e).run("B", b.epoch))                 // BUSY singkat pulih sendiri
    }

    @Test fun generator_lyricsHasPriorityAtChunkBoundary() = runBlocking {
        val e = env(); val a = e.s.acquire("A")!!
        e.onRecognize = { n -> if (n == 1) e.lyrics = true }                 // AI Lirik mulai saat potongan 0 berjalan
        assertEquals(GenOutcome.Paused("LYRICS_PRIORITY"), gen(e).run("A", a.epoch))
        assertEquals(1, e.recognizeCalls)                                     // potongan berjalan diselesaikan, berikutnya ditunda
        assertEquals(1, e.s.refresh()!!.nextChunk)
    }

    @Test fun generator_protectionPolicyPausesOrRefuses() = runBlocking {
        val e = env(); val a = e.s.acquire("A")!!
        e.status = DeviceStatus(10, false, false, 0, Long.MAX_VALUE)
        assertEquals(GenOutcome.Paused("LOW_BATTERY"), gen(e).run("A", a.epoch))
        e.status = DeviceStatus(80, false, false, 0, 1L)
        assertEquals(GenOutcome.Failed("NOT_ENOUGH_SPACE"), gen(e).run("A", a.epoch))
        assertEquals(0, e.recognizeCalls)
    }

    @Test fun generator_autoResumedJobWaitsForPlayback_userJobDoesNot() = runBlocking {
        val auto = env(user = false); val a = auto.s.acquire("A")!!; auto.playing = true
        assertEquals(GenOutcome.Paused("WAIT_PLAYBACK"), gen(auto).run("A", a.epoch))
        auto.status = DeviceStatus(80, true, false, 0, Long.MAX_VALUE)          // charging: boleh jalan meski ada pemutaran
        assertEquals(GenOutcome.Done, gen(auto).run("A", a.epoch))
        val user = env(user = true); val u = user.s.acquire("A")!!; user.playing = true
        assertEquals(GenOutcome.Done, gen(user).run("A", u.epoch))              // pekerjaan pengguna tidak menunggu (pemutaran ditahan oleh UI)
    }

    @Test fun generator_permanentEngineErrors_failButTransientOnesRetry() = runBlocking {
        val e = env(); val a = e.s.acquire("A")!!; e.failWith = RecognizeError.ENGINE_UNAVAILABLE
        assertEquals(GenOutcome.Failed("ENGINE_UNAVAILABLE"), gen(e).run("A", a.epoch))
        val f = env(); val fa = f.s.acquire("A")!!; f.failWith = RecognizeError.FAILED
        assertEquals(GenOutcome.Failed("RECOGNITION_FAILED"), gen(f).run("A", fa.epoch))
        assertEquals(3, f.recognizeCalls)                                       // satu percobaan + dua ulangan
    }

    @Test fun generator_sourceProblemsBlockWithoutRetryLoop() = runBlocking {
        val e = env(); val a = e.s.acquire("A")!!
        e.sourceCheck = SourceCheck.Blocked("PERMISSION_REVOKED")
        assertEquals(GenOutcome.Blocked("PERMISSION_REVOKED"), gen(e).run("A", a.epoch))
        e.sourceCheck = SourceCheck.Ok(999L, 100_000)                           // ukuran berbeda dari manifest (500)
        assertEquals(GenOutcome.Blocked("FILE_CHANGED"), gen(e).run("A", a.epoch))
        assertEquals(0, e.recognizeCalls)
    }

    @Test fun generator_leaseLostMidChunk_stopsAndWritesNothingMore() = runBlocking {
        val e = env(); val a = e.s.acquire("A")!!
        e.onRecognize = { n -> if (n == 2) e.s.fence() }                        // pengambilalihan saat potongan 1 dikenali
        assertEquals(GenOutcome.LeaseLost, gen(e).run("A", a.epoch))
        assertEquals(1, e.s.refresh()!!.nextChunk)
        assertNull(e.s.readChunks(2)[1].firstOrNull())
    }

    @Test fun generator_degenerateLoopIsRetriedInFreshShortSlices_andRealLyricsRecovered() = runBlocking {
        val e = env(); val a = e.s.acquire("A")!!
        val sizes = ArrayList<Int>()
        // Panggilan panjang (potongan penuh) macet dalam loop; irisan pendek (panggilan baru) menghasilkan ucapan sungguhan.
        val g = SubtitleGenerator(e.s, { e.sourceCheck }, { _, _ -> AudioDecodeResult.Ok(FloatArray(30 * 16_000)) },
            { _, pcm ->
                sizes += pcm.size
                if (pcm.size > 15 * 16_000) RecognizeResult.Ok((0 until 6).map { RawSegment(it * 5000L, it * 5000L + 4000, "[loop halusinasi]") }, 1)
                else RecognizeResult.Ok(listOf(RawSegment(1000, 3000, "ucapan asli")), 1)
            }, { e.status }, { e.settings }, { false }, { false }, { clock }, { }, tickMs = 20L)
        assertEquals(GenOutcome.Done, g.run("A", a.epoch))
        val texts = SubtitleParser.parse(e.s.resultText()!!).map { it.text }
        assertTrue(texts.isNotEmpty() && texts.all { it == "ucapan asli" })
        assertTrue("irisan 15 dtk dipakai", sizes.contains(15 * 16_000))
    }

    @Test fun generator_nonDegenerateChunkIsNotRetried() = runBlocking {
        val e = env(); val a = e.s.acquire("A")!!
        gen(e).run("A", a.epoch)
        assertEquals(4, e.recognizeCalls)                                         // tanpa panggilan ulang tambahan
    }

    @Test fun generator_noSpeech_fails() = runBlocking {
        val e = env(); val a = e.s.acquire("A")!!
        val g = SubtitleGenerator(e.s, { e.sourceCheck }, { _, _ -> AudioDecodeResult.Ok(FloatArray(1600)) },
            { _, _ -> RecognizeResult.Ok(listOf(RawSegment(0, 1000, "[Music]")), 1) }, { e.status }, { e.settings }, { false }, { false }, { clock }, { }, tickMs = 20L)
        assertEquals(GenOutcome.Failed("NO_SPEECH"), g.run("A", a.epoch))
    }

    @Test fun generator_decodeFailureMapsToFailed() = runBlocking {
        val e = env(); val a = e.s.acquire("A")!!; e.decodeError = AudioDecodeError.DECODE_FAILED
        assertEquals(GenOutcome.Failed("AUDIO_UNREADABLE"), gen(e).run("A", a.epoch))
        assertNotNull(e.s.refresh())
    }
}
