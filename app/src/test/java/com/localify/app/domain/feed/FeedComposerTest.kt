package com.localify.app.domain.feed

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedComposerTest {
    private fun v(i: Int, w: Int = 1920, h: Int = 1080, added: Long = i.toLong()) = FeedVideoCandidate("v$i", w, h, 60_000, added, null, null)
    private fun s(i: Int, album: Boolean = true) = FeedSongCandidate("m$i", album, i.toLong(), null)
    private fun source(nl: Int = 30, np: Int = 20, ns: Int = 30, cfg: FeedConfig = FeedConfig(), seed: Long = 1, grid: Boolean = false) =
        FeedSource((1..nl).map { v(it) }, (1..np).map { v(1000 + it, 1080, 1920) }, (1..ns).map { s(it, it % 3 != 0) }, cfg, seed, gridShorts = grid)

    private fun ids(es: List<FeedEntry>) = es.flatMap { e -> when (e) { is FeedEntry.Landscape -> listOf(e.id); is FeedEntry.ShortsShelf -> e.ids; is FeedEntry.Music -> listOf(e.id); is FeedEntry.MusicShelf -> e.ids; is FeedEntry.Community -> e.ids } }

    @Test fun orientationIsDerivedFromSize() { assertTrue(v(1, 1080, 1920).isPortrait); assertFalse(v(2, 1920, 1080).isPortrait); assertFalse(v(3, 1000, 1000).isPortrait) }

    @Test fun landscapeAndPortraitNeverMix() {
        val src = source(); repeat(5) {
            src.nextBatch().forEach { e ->
                if (e is FeedEntry.Landscape) assertTrue(e.id.removePrefix("v").toInt() < 1000)
                if (e is FeedEntry.ShortsShelf) e.ids.forEach { assertTrue(it.removePrefix("v").toInt() > 1000) }
            }
        }
    }

    @Test fun shelvesHaveTheirOwnSizeRules() {
        // Shorts: grid 2 kolom x 2-4 baris = 4-8 video, selalu genap. Rak musik tetap 3-8 lagu (terpisah dari konfigurasi Shorts).
        val src = source(np = 60, grid = true); repeat(8) { src.nextBatch().forEach { e ->
            if (e is FeedEntry.ShortsShelf) { assertTrue(e.ids.size in 4..8); assertEquals(0, e.ids.size % 2) }
            if (e is FeedEntry.MusicShelf) assertTrue(e.ids.size in 3..8)
        } }
        val tiny = FeedSource((1..5).map { v(it) }, (1..3).map { v(1000 + it, 1080, 1920) }, emptyList(), gridShorts = true).nextBatch()
        assertTrue(tiny.none { it is FeedEntry.ShortsShelf }) // < 4 video portrait: tidak ada rak
        val odd = FeedSource((1..5).map { v(it) }, (1..5).map { v(1000 + it, 1080, 1920) }, emptyList(), gridShorts = true).nextBatch()
        assertEquals(4, odd.filterIsInstance<FeedEntry.ShortsShelf>().single().ids.size) // 5 tersedia: dibulatkan ke bawah ke kelipatan 2
    }

    @Test fun mediaPlayerCarouselKeepsTheOldShortsRules() {
        // Media Feed Media Player: carousel 3-10 video seperti sebelum grid Home; 3 video portrait sudah cukup untuk satu rak.
        val src = source(np = 60); repeat(8) { src.nextBatch().forEach { e -> if (e is FeedEntry.ShortsShelf) assertTrue(e.ids.size in 3..10) } }
        assertEquals(10, source(np = 60).nextBatch().filterIsInstance<FeedEntry.ShortsShelf>().first().ids.size)
        val three = FeedSource((1..5).map { v(it) }, (1..3).map { v(1000 + it, 1080, 1920) }, emptyList()).nextBatch()
        assertEquals(3, three.filterIsInstance<FeedEntry.ShortsShelf>().single().ids.size)
        val two = FeedSource((1..5).map { v(it) }, (1..2).map { v(1000 + it, 1080, 1920) }, emptyList()).nextBatch()
        assertTrue(two.none { it is FeedEntry.ShortsShelf })
    }

    @Test fun shortsRowCountVariesBetweenShelves() {
        val sizes = HashSet<Int>()
        val src = source(np = 500, grid = true); repeat(30) { src.nextBatch().forEach { e -> if (e is FeedEntry.ShortsShelf) sizes += e.ids.size } }
        assertTrue(sizes.all { it in setOf(4, 6, 8) }); assertTrue("ukuran bervariasi: $sizes", sizes.size >= 2)
    }

    @Test fun musicShelfSizeIsUnchangedByShortsConfig() {
        val src = source(ns = 300); val sizes = HashSet<Int>(); repeat(10) { src.nextBatch().forEach { e -> if (e is FeedEntry.MusicShelf) sizes += e.ids.size } }
        assertEquals(setOf(8), sizes) // kolam cukup: rak musik selalu 8 seperti sebelumnya
    }

    @Test fun shortsMusicOnlyFromSongsWithAlbum() {
        val src = source(); repeat(6) { src.nextBatch().forEach { e -> if (e is FeedEntry.MusicShelf) e.ids.forEach { assertTrue(it.removePrefix("m").toInt() % 3 != 0) } } }
    }

    @Test fun noDuplicateIdsWithinAPoolCycle() {
        val src = source(nl = 100, np = 100, ns = 100); val seen = HashSet<String>(); repeat(3) { src.nextBatch().forEach { e -> if (e is FeedEntry.Landscape) assertTrue("duplikat ${e.id}", seen.add(e.id)) } }
        assertEquals(0, src.resets)
    }

    @Test fun poolExhaustionReshufflesAndNeverRunsOut() {
        val src = source(nl = 10, np = 6, ns = 6); var n = 0; repeat(10) { n += src.nextBatch().count { it is FeedEntry.Landscape } }
        assertEquals(100, n); assertTrue(src.resets > 0)
    }

    @Test fun keysAreUniqueAcrossBatchesEvenWhenIdsRepeat() {
        val src = source(nl = 5, np = 4, ns = 4); val keys = HashSet<String>(); repeat(8) { src.nextBatch().forEach { assertTrue("kunci ganda ${it.key}", keys.add(it.key)) } }
    }

    @Test fun newestOrderStartsFromTheLatest() {
        val src = source(nl = 20, cfg = FeedConfig(order = FeedOrder.NEWEST)); val first = src.nextBatch().filterIsInstance<FeedEntry.Landscape>().take(3).map { it.id }
        assertEquals(listOf("v20", "v19", "v18"), first)
    }

    @Test fun mixedOrderPutsNewestAmongTheFirstItems() {
        val src = source(nl = 60, cfg = FeedConfig(order = FeedOrder.MIXED)); val first = src.nextBatch().filterIsInstance<FeedEntry.Landscape>().map { it.id.removePrefix("v").toInt() }
        assertTrue(first.all { it > 48 }) // 12 terbaru dari 60 (49..60) mengisi awal feed
    }

    @Test fun togglesRemoveSections() {
        val off = source(cfg = FeedConfig(shorts = false, music = false)).nextBatch()
        assertTrue(off.all { it is FeedEntry.Landscape })
        val noShortsMusic = source(cfg = FeedConfig(shortsMusic = false)).nextBatch()
        assertTrue(noShortsMusic.none { it is FeedEntry.MusicShelf }); assertTrue(noShortsMusic.any { it is FeedEntry.Music })
    }

    @Test fun emptyPoolsGiveEmptyBatchWithoutLooping() {
        assertTrue(FeedSource(emptyList(), emptyList(), emptyList()).nextBatch().isEmpty())
        val onlyLandscape = FeedSource((1..4).map { v(it) }, emptyList(), emptyList()).nextBatch()
        assertTrue(onlyLandscape.isNotEmpty() && onlyLandscape.all { it is FeedEntry.Landscape })
    }

    @Test fun withoutDuplicateAvoidanceStillProducesValidEntries() {
        val src = source(cfg = FeedConfig(avoidDuplicates = false)); repeat(3) { assertTrue(src.nextBatch().isNotEmpty()) }
    }

    @Test fun shelfItemsAreDistinct() {
        val src = source(); repeat(6) { src.nextBatch().forEach { e -> if (e is FeedEntry.ShortsShelf) assertEquals(e.ids.size, e.ids.toSet().size) } }
    }
}

class FeedCommunityTest {
    private fun src(photos: Int, cfg: FeedConfig = FeedConfig()) = FeedSource(
        (1..30).map { FeedVideoCandidate("v$it", 1920, 1080, 60_000, it.toLong(), null, null) }, emptyList(), emptyList(), cfg, 1L, (1..photos).map { "p$it" }
    )

    @Test fun postHasThreeToTwentyDistinctPhotos() {
        val s = src(100); repeat(6) { s.nextBatch().forEach { e -> if (e is FeedEntry.Community) { assertTrue(e.ids.size in 3..20); assertEquals(e.ids.size, e.ids.toSet().size) } } }
    }

    @Test fun noPhotosMeansNoCommunityPost() { assertTrue(src(0).nextBatch().none { it is FeedEntry.Community }) }

    @Test fun fewPhotosStillFormASmallPost() {
        val post = src(3).nextBatch().filterIsInstance<FeedEntry.Community>().single(); assertEquals(3, post.ids.size)
    }

    @Test fun communityCanBeDisabled() { assertTrue(src(50, FeedConfig(community = false)).nextBatch().none { it is FeedEntry.Community }) }

    @Test fun noRepeatedPhotoWithinSessionWhileAlternativesExist() {
        val s = src(100); val seen = HashSet<String>(); repeat(5) { s.nextBatch().forEach { e -> if (e is FeedEntry.Community) e.ids.forEach { assertTrue("foto berulang $it", seen.add(it)) } } }
    }

    @Test fun orderedPhotosKeepTheGivenOrderWhenRandomIsOff() {
        val first = src(20, FeedConfig(randomPhotos = false)).nextBatch().filterIsInstance<FeedEntry.Community>().first().ids
        assertEquals((1..first.size).map { "p$it" }, first)
    }

    @Test fun landscapeCountPerBatchIsUnchangedByCommunity() {
        assertEquals(10, src(50).nextBatch().count { it is FeedEntry.Landscape })
    }
}

class FeedIncrementalTest {
    private fun v(i: Int, added: Long = i.toLong()) = FeedVideoCandidate("v$i", 1920, 1080, 60_000, added, null, null)
    private fun p(i: Int) = FeedVideoCandidate("p$i", 1080, 1920, 60_000, i.toLong(), null, null)

    @Test fun addedVideosJoinTheCurrentCycleWithoutRebuilding() {
        val s = FeedSource((1..20).map { v(it) }, (1..10).map { p(it) }, emptyList(), FeedConfig(), 1L)
        s.nextBatch(); s.addVideos((100..110).map { v(it) }, emptyList())
        val seen = HashSet<String>(); repeat(6) { s.nextBatch().forEach { e -> if (e is FeedEntry.Landscape) seen += e.id } }
        assertTrue(seen.any { it.removePrefix("v").toInt() >= 100 }) // item baru ikut muncul dalam siklus yang sama
    }

    @Test fun newestOrderPutsAddedVideosNext() {
        val s = FeedSource((1..20).map { v(it) }, emptyList(), emptyList(), FeedConfig(order = FeedOrder.NEWEST), 1L)
        s.nextBatch(); s.addVideos(listOf(v(500, 9_999)), emptyList())
        assertEquals("v500", s.nextBatch().filterIsInstance<FeedEntry.Landscape>().first().id)
    }

    @Test fun lazyShuffleStillVisitsEveryIdOncePerCycle() {
        val n = 1000; val s = FeedSource((1..n).map { v(it) }, emptyList(), emptyList(), FeedConfig(shorts = false, music = false, community = false), 7L)
        val seen = HashSet<String>(); while (seen.size < n) s.nextBatch().forEach { e -> if (e is FeedEntry.Landscape) assertTrue("duplikat dalam siklus ${e.id}", seen.add(e.id)) }
        assertEquals(n, seen.size); assertEquals(0, s.resets)
    }

    @Test fun differentSeedsGiveDifferentOrder() {
        fun first(seed: Long) = FeedSource((1..500).map { v(it) }, emptyList(), emptyList(), FeedConfig(), seed).nextBatch().filterIsInstance<FeedEntry.Landscape>().map { it.id }
        assertTrue(first(1) != first(2))
    }

    @Test fun addingToEmptyPoolsWorks() {
        val s = FeedSource(emptyList(), emptyList(), emptyList()); s.addVideos((1..5).map { v(it) }, (1..4).map { p(it) })
        assertTrue(s.nextBatch().any { it is FeedEntry.Landscape })
    }
}

class FeedPhotoCountTest {
    private fun src(photos: Int, seed: Long = 1L) = FeedSource(
        (1..30).map { FeedVideoCandidate("v$it", 1920, 1080, 60_000, it.toLong(), null, null) }, emptyList(), emptyList(), FeedConfig(), seed, (1..photos).map { "p$it" }
    )

    @Test fun photoCountVariesBetweenPostsAndRefreshes() {
        val sizes = HashSet<Int>(); val s = src(5000); repeat(30) { s.nextBatch().forEach { e -> if (e is FeedEntry.Community) sizes += e.ids.size } }
        assertTrue(sizes.all { it in 3..20 }); assertTrue("jumlah bervariasi: $sizes", sizes.size >= 5)
    }

    @Test fun fewerThanThreePhotosShowsAllAvailable() {
        assertEquals(2, src(2).nextBatch().filterIsInstance<FeedEntry.Community>().single().ids.size)
        assertEquals(1, src(1).nextBatch().filterIsInstance<FeedEntry.Community>().single().ids.size)
    }

    @Test fun sameSeedGivesSameCountsSoASessionIsStable() {
        val a = src(500, 7).nextBatch().filterIsInstance<FeedEntry.Community>().map { it.ids }
        val b = src(500, 7).nextBatch().filterIsInstance<FeedEntry.Community>().map { it.ids }
        assertEquals(a, b)
    }
}

class VideoOrientationTest {
    @Test fun spec_examples() {
        assertTrue(VideoOrientation.isPortrait(9, 16))
        assertTrue(VideoOrientation.isPortrait(3, 4))
        assertFalse(VideoOrientation.isPortrait(1, 1))
        assertFalse(VideoOrientation.isPortrait(100, 105))
        assertFalse(VideoOrientation.isPortrait(100, 109))
        assertTrue(VideoOrientation.isPortrait(100, 110))
        assertTrue(VideoOrientation.isPortrait(10, 11))
        assertFalse(VideoOrientation.isPortrait(16, 9))
        assertFalse(VideoOrientation.isPortrait(4, 3))
    }

    @Test fun unknownOrInvalidSizeIsNotPortrait() {
        assertFalse(VideoOrientation.isPortrait(0, 1920))
        assertFalse(VideoOrientation.isPortrait(1080, 0))
        assertFalse(VideoOrientation.isPortrait(-1, 1920))
    }

    @Test fun candidateUsesTheSameRule() {
        fun c(w: Int, h: Int) = FeedVideoCandidate("x", w, h, 1000, 1, null, null)
        assertFalse(c(1000, 1090).isPortrait)
        assertTrue(c(1000, 1100).isPortrait)
        assertFalse(c(1080, 1080).isPortrait)
    }

    @Test fun largeValuesDoNotOverflow() {
        assertTrue(VideoOrientation.isPortrait(Int.MAX_VALUE / 2, Int.MAX_VALUE))
        assertFalse(VideoOrientation.isPortrait(Int.MAX_VALUE, Int.MAX_VALUE))
    }
}

class ShortsTabSourceTest {
    private fun p(i: Int) = FeedVideoCandidate("p$i", 1080, 1920, 60_000, i.toLong(), null, null)
    private fun l(i: Int) = FeedVideoCandidate("l$i", 1920, 1080, 60_000, i.toLong(), null, null)
    private fun src(videos: Int, photos: Int, seed: Long = 7L, cfg: FeedConfig = FeedConfig(), landscape: Int = 0) =
        FeedSource((1..landscape).map { l(it) }, (1..videos).map { p(it) }, emptyList(), cfg, seed, (1..photos).map { "f$it" })
    private fun drainShorts(s: FeedSource, size: Int = 24): List<ShortsTabEntry> {
        val out = ArrayList<ShortsTabEntry>(); var guard = 0
        while (guard++ < 1000) { val b = s.nextShortsTabBatch(size); if (b.isEmpty()) break; out += b }
        return out
    }
    private fun drainGallery(s: FeedSource, size: Int = 24): List<ShortsTabEntry> {
        val out = ArrayList<ShortsTabEntry>(); var guard = 0
        while (guard++ < 1000) { val b = s.nextGalleryBatch(size); if (b.isEmpty()) break; out += b }
        return out
    }

    @Test fun shortsTab_onlyPortraitVideos_neverPhotosOrLandscape() {
        val all = drainShorts(src(videos = 55, photos = 41, landscape = 12))
        assertEquals(55, all.size)
        assertTrue(all.all { it is ShortsTabEntry.Video && it.id.startsWith("p") })
    }

    @Test fun gallery_onlyPhotos_neverVideos() {
        val all = drainGallery(src(videos = 55, photos = 41, landscape = 12))
        assertEquals(41, all.size)
        assertTrue(all.all { it is ShortsTabEntry.Photo })
    }

    @Test fun eachMediaExactlyOnce_andKeysUnique() {
        val v = drainShorts(src(88, 0)); val g = drainGallery(src(0, 63))
        assertEquals(88, v.map { (it as ShortsTabEntry.Video).id }.toSet().size)
        assertEquals(63, g.map { (it as ShortsTabEntry.Photo).id }.toSet().size)
        assertEquals(88, v.map { it.key }.toSet().size)
    }

    @Test fun endsAndStaysEnded_noLoopNoDuplication() {
        val s = src(5, 4); drainShorts(s); drainGallery(s)
        assertTrue(s.shortsTabExhausted); assertTrue(s.galleryExhausted)
        assertTrue(s.nextShortsTabBatch(10).isEmpty()); assertTrue(s.nextGalleryBatch(10).isEmpty())
        assertTrue(s.nextShortsTabBatch(10).isEmpty()); assertTrue(s.nextGalleryBatch(10).isEmpty())
    }

    @Test fun ignoresAvoidDuplicatesSettingAndNeverWraps() {
        val s = src(6, 6, cfg = FeedConfig(avoidDuplicates = false))
        assertEquals(6, drainShorts(s).size); assertEquals(6, drainGallery(s).size)
    }

    @Test fun batchSizeIsRespected_notLimitedTo468() {
        val s = src(100, 100)
        assertEquals(24, s.nextShortsTabBatch(24).size)
        assertEquals(100, 24 + drainShorts(s).size)
        assertEquals(100, drainGallery(s).size)
    }

    @Test fun empty() {
        assertTrue(src(0, 0).nextShortsTabBatch(10).isEmpty()); assertTrue(src(0, 0).nextGalleryBatch(10).isEmpty())
        assertTrue(src(0, 0).shortsTabExhausted); assertTrue(src(0, 0).galleryExhausted)
    }

    @Test fun galleryOrderIsStableOncePulled_andRandomAcrossSeeds() {
        val a = src(0, 40, seed = 1); val first = a.nextGalleryBatch(24).map { it.key to (it as ShortsTabEntry.Photo).id }
        // "Stabil": hasil yang sudah diambil tidak berubah; batch berikutnya melanjutkan tanpa mengubah urutan sebelumnya.
        val rest = a.nextGalleryBatch(24).map { (it as ShortsTabEntry.Photo).id }
        assertEquals(40, (first.map { it.second } + rest).toSet().size)
        val b = src(0, 40, seed = 2).nextGalleryBatch(24).map { (it as ShortsTabEntry.Photo).id }
        assertTrue(first.map { it.second } != b) // seed berbeda (refresh) = susunan acak berbeda
        val sameSeed = src(0, 40, seed = 1).nextGalleryBatch(24).map { (it as ShortsTabEntry.Photo).id }
        assertEquals(first.map { it.second }, sameSeed)
    }

    @Test fun newVideosAddedLaterJoinTheRemainder() {
        val s = src(3, 0); assertEquals(3, s.nextShortsTabBatch(10).size)
        assertTrue(s.shortsTabExhausted)
        s.addVideos(emptyList(), listOf(p(99)))
        assertFalse(s.shortsTabExhausted)
        assertEquals(listOf("p99"), s.nextShortsTabBatch(10).map { (it as ShortsTabEntry.Video).id })
    }

    @Test fun separateInstancesDoNotShareCursors() {
        val a = src(10, 10); val b = src(10, 10)
        a.nextShortsTabBatch(30); a.nextGalleryBatch(30)
        assertEquals(10, b.nextShortsTabBatch(30).size); assertEquals(10, b.nextGalleryBatch(30).size)
    }
}
