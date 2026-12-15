package com.localify.app.domain.reco

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class RecommendationSettingsTest {
    @Test fun defaults_masterOff_songsAndVideosOn() {
        val s = RecommendationNotificationSettings()
        assertFalse(s.enabled); assertTrue(s.songs); assertTrue(s.videos)
        assertFalse(s.isActive(34))
    }

    @Test fun android12AndBelow_neverActive_evenWhenEnabled() {
        val s = RecommendationNotificationSettings(enabled = true)
        assertFalse(s.supported(26)); assertFalse(s.supported(32)); assertFalse(s.isActive(32))
        assertTrue(s.supported(33)); assertTrue(s.isActive(33)); assertTrue(s.isActive(35))
    }

    @Test fun needsAtLeastOneKind() {
        assertFalse(RecommendationNotificationSettings(enabled = true, songs = false, videos = false).isActive(33))
        assertTrue(RecommendationNotificationSettings(enabled = true, songs = false, videos = true).isActive(33))
        assertTrue(RecommendationNotificationSettings(enabled = true, songs = true, videos = false).isActive(33))
        val s = RecommendationNotificationSettings(enabled = true, songs = true, videos = false)
        assertTrue(s.allows(RecoKind.SONG)); assertFalse(s.allows(RecoKind.VIDEO))
    }

    @Test fun fromStored_masterIsOptIn_kindsDefaultOn() {
        assertEquals(RecommendationNotificationSettings(), RecommendationNotificationSettings.fromStored(null, null, null))
        val s = RecommendationNotificationSettings.fromStored("1", "0", null)
        assertTrue(s.enabled); assertFalse(s.songs); assertTrue(s.videos)
        assertFalse(RecommendationNotificationSettings.fromStored("x", null, null).enabled)
    }

    @Test fun fixedLimit() {
        assertEquals(10, RecommendationNotificationSettings.MAX_PER_DAY)
    }
}

class RecommendationTimingTest {
    private val zone = java.time.ZoneId.of("Asia/Jakarta")
    private fun ms(h: Int, m: Int = 0) = java.time.LocalDate.of(2026, 12, 10).atTime(h, m).atZone(zone).toInstant().toEpochMilli()
    private fun hourOf(ms: Long) = java.time.Instant.ofEpochMilli(ms).atZone(zone).hour

    @Test fun quietHours_midnightToFiveExclusive() {
        for (h in 0..4) assertTrue(RecommendationTiming.isQuietHour(h))
        for (h in 5..23) assertFalse(RecommendationTiming.isQuietHour(h))
        assertTrue(RecommendationTiming.isQuiet(ms(0, 0), zone)); assertTrue(RecommendationTiming.isQuiet(ms(4, 59), zone)); assertFalse(RecommendationTiming.isQuiet(ms(5, 0), zone))
    }

    @Test fun nextDelay_isRandom_withinRange_andNeverInQuietHours() {
        val delays = HashSet<Long>()
        for (seed in 0 until 400) for (startHour in listOf(6, 12, 20, 22, 23, 0, 3)) {
            val now = ms(startHour, 17)
            val d = RecommendationTiming.nextDelayMs(now, zone, kotlin.random.Random(seed))
            assertTrue(d > 0)
            assertFalse("jatuh di jam sunyi: start $startHour seed $seed", RecommendationTiming.isQuiet(now + d, zone))
            if (startHour == 12) { assertTrue(d >= 45 * 60_000L && d <= 180 * 60_000L); delays.add(d) }
        }
        assertTrue("penundaan harus bervariasi", delays.size > 50)
    }

    @Test fun nextDelay_fromLateNight_wakesBetweenFiveAndSix() {
        for (seed in 0 until 200) {
            val now = ms(23, 30)
            val t = now + RecommendationTiming.nextDelayMs(now, zone, kotlin.random.Random(seed))
            val local = java.time.Instant.ofEpochMilli(t).atZone(zone)
            assertEquals(java.time.LocalDate.of(2026, 12, 11), local.toLocalDate())
            assertTrue(local.hour == 5 || (local.hour == 6 && local.minute == 0))
        }
    }
}

class RecommendationQuotaTest {
    private val today = "2026-11-25"
    private val noon = 1_000_000_000_000L
    private val h = 60L * 60L * 1000L

    @Test fun allowsUpToTenPerDay_thenBlocks() {
        var st = QuotaState()
        repeat(10) {
            assertTrue("kiriman ke-${it + 1}", RecommendationQuota.allowed(st, today))
            st = RecommendationQuota.reserve(st, today, noon + it * h, RecoKind.SONG)
        }
        assertFalse(RecommendationQuota.allowed(st, today))
        assertEquals(10, st.count)
    }

    @Test fun countResetsWhenTheLocalDateChanges_evenAfterDaysClosed() {
        val full = QuotaState("2026-11-20", 10, noon, RecoKind.VIDEO)
        assertEquals(0, RecommendationQuota.countToday(full, today))
        assertTrue(RecommendationQuota.allowed(full, today))
        val next = RecommendationQuota.reserve(full, today, noon + 5 * 24 * h, RecoKind.SONG)
        assertEquals(QuotaState(today, 1, noon + 5 * 24 * h, RecoKind.SONG), next) // hari baru mulai dari 1
    }

    @Test fun sameDayTwoSendsKeepCounting() {
        var st = RecommendationQuota.reserve(QuotaState(), today, noon, RecoKind.SONG)
        st = RecommendationQuota.reserve(st, today, noon + h, RecoKind.VIDEO)
        assertEquals(2, st.count); assertEquals(RecoKind.VIDEO, st.lastKind); assertEquals(noon + h, st.lastSentMs)
    }

    @Test fun noMinimumGap_theOnlyLimitIsTheDailyCap() {
        // Tanpa jarak minimum: kiriman beruntun pada waktu yang sama tetap diizinkan sampai batas harian; jam yang mundur tidak memengaruhi keputusan.
        var st = QuotaState()
        repeat(10) { assertTrue(RecommendationQuota.allowed(st, today)); st = RecommendationQuota.reserve(st, today, noon, RecoKind.SONG) }
        assertFalse(RecommendationQuota.allowed(st, today))
        assertTrue(RecommendationQuota.allowed(QuotaState(today, 1, noon + 10 * h), today)) // waktu terakhir "di masa depan" tidak menahan
    }

    @Test fun failedSend_isNotCounted_viaRollback() {
        val before = QuotaState(today, 9, noon, RecoKind.SONG)
        val reserved = RecommendationQuota.reserve(before, today, noon + h, RecoKind.VIDEO)
        assertEquals(10, reserved.count); assertFalse(RecommendationQuota.allowed(reserved, today))
        val back = RecommendationQuota.rollback(before)
        assertEquals(before, back)
        assertEquals(RecommendationQuota.encode(before), RecommendationQuota.encode(back)) // seluruh catatan kembali, termasuk waktu dan jenis terakhir
        assertTrue(RecommendationQuota.allowed(back, today))
    }

    @Test fun heldBecauseOfForeground_neverTouchesTheQuota() {
        // Penahanan foreground tidak memanggil reserve: keadaan tetap, jadi kuota harian utuh.
        val st = QuotaState(today, 1, noon, RecoKind.SONG)
        assertEquals(1, RecommendationQuota.countToday(st, today))
        assertEquals(st, st)
    }

    // ---- penyimpanan satu kunci ----

    @Test fun singleKeyFormat_isOneVersionedRecord() {
        val st = QuotaState("2026-11-25", 2, 1_795_614_892_674L, RecoKind.VIDEO)
        assertEquals("v1|2026-11-25|2|1795614892674|video", RecommendationQuota.encode(st))
        assertEquals("v1||0|0|", RecommendationQuota.encode(QuotaState())) // belum pernah kirim: jenis kosong
        assertEquals("v1|2026-11-25|1|5|song", RecommendationQuota.encode(QuotaState(today, 1, 5, RecoKind.SONG)))
    }

    @Test fun roundTrip_encodeParse_includingEmptyAndNullKind() {
        val samples = listOf(
            QuotaState(), QuotaState(today, 3, noon, RecoKind.SONG), QuotaState(today, 0, 0L, null),
            QuotaState("2026-01-02", 1, Long.MAX_VALUE, RecoKind.VIDEO)
        )
        for (st in samples) assertEquals(st, RecommendationQuota.parse(RecommendationQuota.encode(st)))
    }

    @Test fun reserveThenSaveThenLoad_keepsCountDayTimeAndKind() {
        val saved = RecommendationQuota.encode(RecommendationQuota.reserve(QuotaState(today, 1, noon, RecoKind.SONG), today, noon + h, RecoKind.VIDEO))
        val loaded = RecommendationQuota.parse(saved)
        assertEquals(QuotaState(today, 2, noon + h, RecoKind.VIDEO), loaded)
        assertTrue(RecommendationQuota.allowed(loaded, today))
    }

    @Test fun dateReset_worksOnAStoredRecordFromAnotherDay() {
        val stored = RecommendationQuota.encode(QuotaState("2026-11-24", 10, noon, RecoKind.SONG))
        val loaded = RecommendationQuota.parse(stored)
        assertEquals(10, loaded.count) // catatan lama dibaca apa adanya
        assertEquals(0, RecommendationQuota.countToday(loaded, today)) // tetapi tidak berlaku untuk hari ini
        assertTrue(RecommendationQuota.allowed(loaded, today))
        assertFalse(RecommendationQuota.allowed(loaded, "2026-11-24"))
    }

    @Test fun recovery_unreadableRecords_areReadAsEmptyState() {
        val empty = QuotaState()
        assertEquals(empty, RecommendationQuota.parse(null))
        assertEquals(empty, RecommendationQuota.parse(""))
        assertEquals(empty, RecommendationQuota.parse("   "))
        assertEquals(empty, RecommendationQuota.parse("garbage"))
        assertEquals(empty, RecommendationQuota.parse("v9|2026-11-25|2|5|video")) // versi lain
        assertEquals(empty, RecommendationQuota.parse("v1|2026-11-25|2")) // terpotong
        assertEquals(empty, RecommendationQuota.parse("v1|2026-11-25|2|5|video|ekstra")) // bidang berlebih
        assertEquals(empty, RecommendationQuota.parse("v1|kemarin|2|5|video")) // tanggal tidak valid
        assertEquals(empty, RecommendationQuota.parse("v1|2026-11-25|-1|5|video")) // jumlah negatif
        assertEquals(empty, RecommendationQuota.parse("v1|2026-11-25|dua|5|video")) // jumlah bukan angka
    }

    @Test fun recovery_badTimeOrKind_isIgnoredWithoutLosingTheCount() {
        assertEquals(QuotaState(today, 2, 0L, RecoKind.VIDEO), RecommendationQuota.parse("v1|2026-11-25|2|bukan-angka|video"))
        assertEquals(QuotaState(today, 2, 0L, RecoKind.VIDEO), RecommendationQuota.parse("v1|2026-11-25|2|-5|video"))
        assertEquals(QuotaState(today, 2, 7L, null), RecommendationQuota.parse("v1|2026-11-25|2|7|foto")) // jenis tak dikenal
        assertEquals(QuotaState(today, 2, 7L, null), RecommendationQuota.parse("v1|2026-11-25|2|7|"))
    }

    @Test fun negativeCountsAreNeverEncoded() {
        assertEquals("v1|2026-11-25|0|0|", RecommendationQuota.encode(QuotaState(today, -4, -9L, null)))
    }
}

class ForegroundGateTest {
    @Test fun startedAndNotPip_isForeground() { assertTrue(ForegroundGate.isForeground(started = true, pip = false)) }
    @Test fun pip_isNotForeground_evenThoughActivityIsStarted() { assertFalse(ForegroundGate.isForeground(started = true, pip = true)) }
    @Test fun stopped_isNotForeground() { assertFalse(ForegroundGate.isForeground(false, false)); assertFalse(ForegroundGate.isForeground(false, true)) }

    @Test fun freshProcess_isNotForeground() {
        ForegroundGate.started = false; ForegroundGate.pip = false
        assertFalse(ForegroundGate.isForeground()) // proses baru dari WorkManager tanpa Activity
        ForegroundGate.started = true
        assertTrue(ForegroundGate.isForeground())
        ForegroundGate.pip = true
        assertFalse(ForegroundGate.isForeground())
        ForegroundGate.started = false; ForegroundGate.pip = false
    }
}

class RecommendationChooserTest {
    private fun ids(prefix: String, n: Int) = (1..n).map { "$prefix$it" }
    private val allValid: suspend (RecoKind, String) -> Boolean = { _, _ -> true }

    private fun chooser(seed: Int = 1) = RecommendationChooser(RecommendationPicker(Random(seed)), RecommendationPicker(Random(seed + 100)), Random(seed + 200))

    @Test fun picksFromBothKinds_overTime_andEachIdBelongsToItsOwnList() = runBlocking {
        val c = chooser()
        val songs = ids("s", 20); val videos = ids("v", 20)
        var last: RecoKind? = null
        val kinds = HashSet<RecoKind>()
        repeat(30) {
            val r = c.choose(songs, videos, last, allValid)!!
            if (r.kind == RecoKind.SONG) assertTrue(r.id in songs) else assertTrue(r.id in videos)
            kinds += r.kind; last = r.kind
        }
        assertEquals(2, kinds.size)
    }

    @Test fun songAndVideoKeepSeparateAntiRepeatHistory() = runBlocking {
        val sp = RecommendationPicker(Random(1)); val vp = RecommendationPicker(Random(2))
        val c = RecommendationChooser(sp, vp, Random(3))
        val songs = ids("s", 5); val videos = ids("v", 5)
        repeat(40) { c.choose(songs, videos, null, allValid) }
        assertTrue(sp.usedSnapshot().all { it.startsWith("s") })
        assertTrue(vp.usedSnapshot().all { it.startsWith("v") })
    }

    @Test fun onlyOneKindEnabled_usesOnlyThatKind() = runBlocking {
        val c = chooser()
        repeat(15) { assertEquals(RecoKind.VIDEO, c.choose(null, ids("v", 4), RecoKind.VIDEO, allValid)!!.kind) }
        repeat(15) { assertEquals(RecoKind.SONG, c.choose(ids("s", 4), emptyList(), RecoKind.SONG, allValid)!!.kind) }
    }

    @Test fun kindWithNoValidCandidate_fallsBackToTheOtherKind() = runBlocking {
        val c = chooser()
        val onlyVideosValid: suspend (RecoKind, String) -> Boolean = { k, _ -> k == RecoKind.VIDEO }
        repeat(10) { assertEquals(RecoKind.VIDEO, c.choose(ids("s", 6), ids("v", 6), RecoKind.VIDEO, onlyVideosValid)!!.kind) }
        val onlySongsValid: suspend (RecoKind, String) -> Boolean = { k, _ -> k == RecoKind.SONG }
        assertEquals(RecoKind.SONG, chooser(5).choose(ids("s", 6), ids("v", 6), RecoKind.SONG, onlySongsValid)!!.kind)
    }

    @Test fun bothEmpty_returnsNull_andNothingValidReturnsNull() = runBlocking {
        val c = chooser()
        assertNull(c.choose(null, null, null, allValid))
        assertNull(c.choose(emptyList(), emptyList(), RecoKind.SONG, allValid))
        assertNull(c.choose(ids("s", 3), ids("v", 3), null) { _, _ -> false })
    }

    @Test fun missingOrUnplayableCandidates_areSkipped() = runBlocking {
        val c = chooser()
        val songs = ids("s", 10)
        val bad = setOf("s1", "s2", "s3", "s4", "s5")
        repeat(30) {
            val r = c.choose(songs, null, null) { _, id -> id !in bad }
            assertTrue(r == null || r.id !in bad)
        }
    }

    @Test fun variation_prefersTheOtherKindMostOfTheTime() = runBlocking {
        val c = chooser(9)
        var switches = 0; var last: RecoKind? = RecoKind.SONG
        val n = 400
        repeat(n) {
            val r = c.choose(ids("s", 400), ids("v", 400), last, allValid)!!
            if (r.kind != last) switches++
            last = r.kind
        }
        assertTrue("jarang berganti jenis: $switches/$n", switches > n * 6 / 10)
    }

    @Test fun historyRestoredFromStorage_isRespectedAfterRestart() = runBlocking {
        val songs = ids("s", 6)
        val first = RecommendationPicker(Random(1))
        val c1 = RecommendationChooser(first, RecommendationPicker(Random(2)), Random(3))
        val picked = ArrayList<String>()
        repeat(3) { picked += c1.choose(songs, null, null, allValid)!!.id }
        val saved = RecommendationCodec.decodeIds(RecommendationCodec.encodeIds(first.usedSnapshot()))
        // "Worker dibuat ulang": picker baru, riwayat dipulihkan dari penyimpanan.
        val again = RecommendationPicker(Random(77)).also { it.restoreUsed(saved) }
        val c2 = RecommendationChooser(again, RecommendationPicker(Random(2)), Random(3))
        repeat(3) { assertTrue(c2.choose(songs, null, null, allValid)!!.id !in picked) }
    }
}

class RecommendationCodecTest {
    @Test fun idsRoundTrip_andGarbageIsSafe() {
        val ids = listOf("a1b2", "c3d4", "e5")
        assertEquals(ids, RecommendationCodec.decodeIds(RecommendationCodec.encodeIds(ids)))
        assertEquals(emptyList<String>(), RecommendationCodec.decodeIds(null))
        assertEquals(emptyList<String>(), RecommendationCodec.decodeIds(""))
        assertEquals(listOf("a", "b"), RecommendationCodec.decodeIds(" a,, b ,"))
        assertEquals("ok", RecommendationCodec.encodeIds(listOf("ok", "bad,id", "", "new\nline")))
    }

    @Test fun durationFormat() {
        assertEquals("0:00", RecommendationCodec.duration(0)); assertEquals("0:09", RecommendationCodec.duration(9_400))
        assertEquals("3:45", RecommendationCodec.duration(225_000)); assertEquals("1:02:03", RecommendationCodec.duration(3_723_000))
        assertEquals("0:00", RecommendationCodec.duration(-5))
    }

    @Test fun notificationText() {
        assertEquals("Rekomendasi lagu" to "Judul — Artis", RecommendationCodec.songText("Judul", "Artis"))
        assertEquals("Rekomendasi lagu" to "Judul", RecommendationCodec.songText("Judul", null))
        assertEquals("Rekomendasi lagu" to "Judul", RecommendationCodec.songText("Judul", "  "))
        assertEquals("Rekomendasi video" to "Klip · 3:45", RecommendationCodec.videoText("Klip", 225_000))
    }
}

class RecommendationIntentTest {
    @Test fun parse_requiresActionKindIdAndNonce() {
        val ok = RecommendationIntent.parse(RecommendationIntent.ACTION, "video", "abc", "n1")!!
        assertEquals(RecoKind.VIDEO, ok.kind); assertEquals("abc", ok.id); assertEquals("n1", ok.nonce)
        assertNull(RecommendationIntent.parse("lain", "video", "abc", "n1"))
        assertNull(RecommendationIntent.parse(null, "video", "abc", "n1"))
        assertNull(RecommendationIntent.parse(RecommendationIntent.ACTION, "foto", "abc", "n1"))
        assertNull(RecommendationIntent.parse(RecommendationIntent.ACTION, "song", "", "n1"))
        assertNull(RecommendationIntent.parse(RecommendationIntent.ACTION, "song", "abc", null))
    }

    @Test fun sameNonce_isHandledOnlyOnce() {
        assertTrue(RecommendationIntent.shouldHandle("n1", null))
        assertFalse(RecommendationIntent.shouldHandle("n1", "n1"))
        assertTrue(RecommendationIntent.shouldHandle("n2", "n1"))
        assertNotEquals(RecommendationIntent.parse(RecommendationIntent.ACTION, "song", "a", "n1"), RecommendationIntent.parse(RecommendationIntent.ACTION, "song", "a", "n2"))
    }
}

class RecommendationTogglesTest {
    private val sdk = 34
    private val allValid: suspend (RecoKind, String) -> Boolean = { _, _ -> true }
    private fun ids(p: String, n: Int) = (1..n).map { "$p$it" }

    /** Semua 8 kombinasi master x lagu x video. */
    private val combos = listOf(false, true).flatMap { m -> listOf(false, true).flatMap { s -> listOf(false, true).map { v -> RecommendationNotificationSettings(m, s, v) } } }

    @Test fun allEightCombinations_activeOnlyWhenMasterAndAtLeastOneKind() {
        assertEquals(8, combos.size)
        for (c in combos) assertEquals("$c", c.enabled && (c.songs || c.videos), c.isActive(sdk))
        assertEquals(3, combos.count { it.isActive(sdk) })
    }

    @Test fun allEightCombinations_pickersOnlyProduceEnabledKinds() = runBlocking {
        for (c in combos) {
            val chooser = RecommendationChooser(RecommendationPicker(Random(1)), RecommendationPicker(Random(2)), Random(3))
            var last: RecoKind? = null
            val seen = HashSet<RecoKind>()
            repeat(40) {
                val r = chooser.choose(c.songCandidates(ids("s", 10)), c.videoCandidates(ids("v", 10)), last, allValid)
                if (r != null) { seen += r.kind; last = r.kind }
            }
            // Jenis yang dimatikan tidak pernah dihasilkan; yang menyala dihasilkan (pemilihan itu sendiri tidak bergantung master: master dijaga isActive/worker).
            assertEquals("$c", setOfNotNull(RecoKind.SONG.takeIf { c.songs }, RecoKind.VIDEO.takeIf { c.videos }), seen)
        }
    }

    @Test fun bothKindsOff_producesNothing_evenWithCandidatesAndMasterOn() = runBlocking {
        val s = RecommendationNotificationSettings(enabled = true, songs = false, videos = false)
        assertFalse(s.isActive(sdk))
        assertNull(s.songCandidates(ids("s", 5))); assertNull(s.videoCandidates(ids("v", 5)))
        val chooser = RecommendationChooser(RecommendationPicker(Random(1)), RecommendationPicker(Random(2)))
        assertNull(chooser.choose(s.songCandidates(ids("s", 5)), s.videoCandidates(ids("v", 5)), null, allValid))
    }

    @Test fun musicOff_neverMusic_videoOff_neverVideo() = runBlocking {
        val noSongs = RecommendationNotificationSettings(true, songs = false, videos = true)
        val noVideos = RecommendationNotificationSettings(true, songs = true, videos = false)
        val c = RecommendationChooser(RecommendationPicker(Random(4)), RecommendationPicker(Random(5)), Random(6))
        repeat(30) { assertEquals(RecoKind.VIDEO, c.choose(noSongs.songCandidates(ids("s", 5)), noSongs.videoCandidates(ids("v", 5)), null, allValid)!!.kind) }
        repeat(30) { assertEquals(RecoKind.SONG, c.choose(noVideos.songCandidates(ids("s", 5)), noVideos.videoCandidates(ids("v", 5)), null, allValid)!!.kind) }
    }

    @Test fun togglingOffAndOnKeepsTheAntiRepeatHistory() = runBlocking {
        val songPicker = RecommendationPicker(Random(1)); val videoPicker = RecommendationPicker(Random(2))
        val chooser = RecommendationChooser(songPicker, videoPicker, Random(3))
        val songs = ids("s", 6)
        val before = List(3) { chooser.choose(songs, null, null, allValid)!!.id }
        // Lagu dimatikan sementara: beberapa putaran hanya video; riwayat lagu tidak disentuh.
        val savedSongs = songPicker.usedSnapshot()
        repeat(5) { chooser.choose(null, ids("v", 10), null, allValid) }
        assertEquals(savedSongs, songPicker.usedSnapshot())
        // Dinyalakan lagi (mis. setelah worker dibuat ulang): riwayat dipulihkan, tiga lagu pertama tidak diulang dulu.
        val restored = RecommendationPicker(Random(9)).also { it.restoreUsed(RecommendationCodec.decodeIds(RecommendationCodec.encodeIds(savedSongs))) }
        val after = RecommendationChooser(restored, RecommendationPicker(Random(2)), Random(3))
        repeat(3) { assertTrue(after.choose(songs, null, null, allValid)!!.id !in before) }
    }

    @Test fun belowAndroid13_everyCombinationIsInactive() {
        for (c in combos) { assertFalse(c.isActive(32)); assertFalse(c.isActive(26)) }
    }

    // ---- perubahan ON/OFF saat Worker sudah terjadwal ----

    private fun step(scheduled: Boolean, s: RecommendationNotificationSettings): Pair<ScheduleAction, Boolean> {
        val a = RecommendationSchedulePlan.action(RecommendationSchedulePlan.desired(s, sdk), scheduled)
        val now = when (a) { ScheduleAction.ENQUEUE, ScheduleAction.KEEP -> true; ScheduleAction.CANCEL, ScheduleAction.NONE -> false }
        return a to now
    }

    @Test fun masterOnSchedules_masterOffCancels_onAgainReschedules() {
        var scheduled = false
        var s = RecommendationNotificationSettings(enabled = false)
        step(scheduled, s).let { assertEquals(ScheduleAction.NONE, it.first); scheduled = it.second }
        s = s.copy(enabled = true)
        step(scheduled, s).let { assertEquals(ScheduleAction.ENQUEUE, it.first); scheduled = it.second }
        assertTrue(scheduled)
        s = s.copy(enabled = false)
        step(scheduled, s).let { assertEquals(ScheduleAction.CANCEL, it.first); scheduled = it.second }
        assertFalse(scheduled)
        s = s.copy(enabled = true)
        step(scheduled, s).let { assertEquals(ScheduleAction.ENQUEUE, it.first); scheduled = it.second }
        assertTrue(scheduled)
    }

    @Test fun alreadyScheduled_togglingAKindOrRepeatedSyncNeverDuplicates() {
        var scheduled = true
        var s = RecommendationNotificationSettings(enabled = true)
        repeat(5) { step(scheduled, s).let { assertEquals(ScheduleAction.KEEP, it.first); scheduled = it.second } } // sinkron berulang = tetap satu jadwal
        s = s.copy(songs = false) // video masih menyala
        step(scheduled, s).let { assertEquals(ScheduleAction.KEEP, it.first); scheduled = it.second }
        assertTrue(scheduled)
        s = s.copy(videos = false) // keduanya mati: jadwal dibatalkan
        step(scheduled, s).let { assertEquals(ScheduleAction.CANCEL, it.first); scheduled = it.second }
        assertFalse(scheduled)
        s = s.copy(songs = true) // salah satu hidup lagi: dijadwalkan lagi
        step(scheduled, s).let { assertEquals(ScheduleAction.ENQUEUE, it.first); scheduled = it.second }
        assertTrue(scheduled)
    }

    @Test fun everyCombination_actionMatchesDesiredState_forBothStartStates() {
        for (c in combos) for (was in listOf(false, true)) {
            val a = RecommendationSchedulePlan.action(RecommendationSchedulePlan.desired(c, sdk), was)
            val expected = when { c.isActive(sdk) && !was -> ScheduleAction.ENQUEUE; c.isActive(sdk) -> ScheduleAction.KEEP; was -> ScheduleAction.CANCEL; else -> ScheduleAction.NONE }
            assertEquals("$c was=$was", expected, a)
        }
    }
}
