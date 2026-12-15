package com.localify.app.domain.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryQueryTest {
    // ---- urutan tab ----
    @Test fun defaultOrder_hasMediaAfterSongs() {
        val d = LibraryTabId.DEFAULT
        assertEquals(LibraryTabId.MEDIA, d[d.indexOf(LibraryTabId.SONGS) + 1])
        assertEquals(LibraryTabId.entries.size, d.toSet().size)
    }

    @Test fun parseOrder_nullOrEmpty_isDefault() {
        assertEquals(LibraryTabId.DEFAULT, LibraryTabId.parseOrder(null))
        assertEquals(LibraryTabId.DEFAULT, LibraryTabId.parseOrder(""))
        assertEquals(LibraryTabId.DEFAULT, LibraryTabId.parseOrder("zzz,yyy"))
    }

    @Test fun parseOrder_roundTrip_dropsUnknownAndDuplicates() {
        val custom = listOf(LibraryTabId.VIDEOS, LibraryTabId.SONGS, LibraryTabId.PLAYLISTS, LibraryTabId.ALBUMS, LibraryTabId.ARTISTS, LibraryTabId.MEDIA, LibraryTabId.FOLDERS, LibraryTabId.FAVORITES)
        assertEquals(custom, LibraryTabId.parseOrder(LibraryTabId.encodeOrder(custom)))
        assertEquals(custom, LibraryTabId.parseOrder(LibraryTabId.encodeOrder(custom) + ",songs,bogus"))
    }

    @Test fun parseOrder_newTabInsertedNextToItsDefaultNeighbour() {
        // Pengguna lama (sebelum tab Media ada) tidak punya "media": harus muncul sesudah Songs, bukan di akhir.
        val old = "videos,songs,playlists,albums,artists,folders,favorites"
        val order = LibraryTabId.parseOrder(old)
        assertEquals(LibraryTabId.MEDIA, order[order.indexOf(LibraryTabId.SONGS) + 1])
        assertEquals(LibraryTabId.entries.toSet(), order.toSet())
    }

    @Test fun move_swapsAndClamps() {
        val d = LibraryTabId.DEFAULT
        val m = LibraryTabId.move(d, 0, 2)
        assertEquals(d[0], m[2]); assertEquals(d.size, m.size)
        assertEquals(d, LibraryTabId.move(d, 3, 3))
        assertEquals(d[0], LibraryTabId.move(d, 0, 99).last())
        assertEquals(d, LibraryTabId.move(d, 99, 0))
    }

    // ---- spesifikasi urutan ----
    @Test fun sortSpec_roundTrip_andFallbackToDefault() {
        val s = SortSpec(SortField.DURATION, false)
        assertEquals(s, SortSpec.parse(s.stored, LibraryTabId.SONGS))
        // kunci yang tidak relevan untuk tab -> bawaan tab
        assertEquals(TabSorts.defaultFor(LibraryTabId.ARTISTS), SortSpec.parse("size:desc", LibraryTabId.ARTISTS))
        assertEquals(TabSorts.defaultFor(LibraryTabId.SONGS), SortSpec.parse("???", LibraryTabId.SONGS))
        assertEquals(TabSorts.defaultFor(LibraryTabId.SONGS), SortSpec.parse(null, LibraryTabId.SONGS))
    }

    @Test fun everyTab_defaultIsOneOfItsFields_exceptVideo() {
        for (t in LibraryTabId.entries) if (t != LibraryTabId.VIDEOS) assertTrue("$t", TabSorts.defaultFor(t).field in TabSorts.fieldsFor(t))
        assertTrue(TabSorts.fieldsFor(LibraryTabId.VIDEOS).isEmpty())
    }

    @Test fun irrelevantFieldsAreNotOffered() {
        assertFalse(SortField.ARTIST in TabSorts.fieldsFor(LibraryTabId.PLAYLISTS))
        assertFalse(SortField.SIZE in TabSorts.fieldsFor(LibraryTabId.ALBUMS))
        assertTrue(SortField.MOST_PLAYED in TabSorts.fieldsFor(LibraryTabId.MEDIA))
    }

    private fun e(key: String, title: String, kind: MediaKind = MediaKind.AUDIO, artist: String? = null, album: String? = null, year: Int? = null,
                  added: Long = 0, modified: Long = 0, dur: Long = 0, size: Long = 0, plays: Int = 0, last: Long = 0, mime: String? = null, h: Int = 0, fav: Boolean = false) =
        MediaEntry(key, kind, title, artist, album, year, added, modified, dur, size, plays, last, mime, h, fav)

    private val items = listOf(
        e("s:1", "banana", artist = "Zed", album = "B", year = 2010, added = 30, dur = 200_000, size = 5_000, plays = 3, last = 900, mime = "audio/mpeg"),
        e("s:2", "Apple", artist = "amy", album = "A", year = 1999, added = 10, dur = 400_000, size = 9_000, plays = 0, mime = "audio/flac"),
        e("v:3", "cherry", MediaKind.VIDEO, added = 20, dur = 100_000, size = 50_000, plays = 7, last = 500, h = 1080),
        e("s:4", "Date", artist = null, year = null, added = 0, dur = 0, size = 0)
    )

    private fun keys(s: SortSpec) = items.sortedBy(s).map { it.key }

    @Test fun sortByName_caseInsensitive_bothDirections() {
        assertEquals(listOf("s:2", "s:1", "v:3", "s:4"), keys(SortSpec(SortField.NAME, true)))
        assertEquals(listOf("s:4", "v:3", "s:1", "s:2"), keys(SortSpec(SortField.NAME, false)))
    }

    @Test fun sortByNumber_emptyValuesAlwaysLast() {
        assertEquals(listOf("s:2", "v:3", "s:1", "s:4"), keys(SortSpec(SortField.DATE_ADDED, true)))
        val dur = keys(SortSpec(SortField.DURATION, true))
        assertEquals(listOf("v:3", "s:1", "s:2", "s:4"), dur)
        val durDesc = keys(SortSpec(SortField.DURATION, false))
        assertEquals(listOf("s:2", "s:1", "v:3", "s:4"), durDesc)
        assertEquals("s:4", keys(SortSpec(SortField.SIZE, false)).last()) // tanpa nilai tetap di akhir
    }

    @Test fun sortByPlays_andLastPlayed() {
        assertEquals(listOf("v:3", "s:1"), keys(SortSpec(SortField.MOST_PLAYED, false)).take(2))
        assertEquals(listOf("s:1", "v:3"), keys(SortSpec(SortField.LAST_PLAYED, false)).take(2))
    }

    @Test fun sortByArtist_blankArtistsLast() {
        val k = keys(SortSpec(SortField.ARTIST, true))
        assertEquals(listOf("s:2", "s:1"), k.take(2))
        assertEquals(setOf("v:3", "s:4"), k.drop(2).toSet())
    }

    @Test fun sortDoesNotMutateInput() {
        val before = items.map { it.key }
        items.sortedBy(SortSpec(SortField.DURATION, false))
        assertEquals(before, items.map { it.key })
    }

    @Test fun tiesBrokenByTitleAscendingEvenWhenDescending() {
        val t = listOf(e("a", "zeta", plays = 2), e("b", "alpha", plays = 2), e("c", "mid", plays = 5))
        assertEquals(listOf("c", "b", "a"), t.sortedBy(SortSpec(SortField.MOST_PLAYED, false)).map { it.key })
    }

    @Test fun collectionSort_countAndName() {
        data class P(val n: String, val c: Int)
        val l = listOf(P("b", 2), P("A", 9), P("c", 0))
        assertEquals(listOf("A", "b", "c"), l.sortedByField(SortSpec(SortField.NAME, true), { it.n }).map { it.n })
        assertEquals(listOf("A", "b", "c"), l.sortedByField(SortSpec(SortField.COUNT, false), { it.n }, number = { p, _ -> p.c.toLong() }).map { it.n })
        assertEquals(listOf("c", "b", "A"), l.sortedByField(SortSpec(SortField.COUNT, true), { it.n }, number = { p, _ -> p.c.toLong() }).map { it.n })
    }

    // ---- filter ----
    @Test fun groupsPerTab_areRelevantAndNonEmpty() {
        assertTrue(LibraryFilters.groupsFor(LibraryTabId.VIDEOS).isEmpty())
        for (t in LibraryTabId.entries) if (t != LibraryTabId.VIDEOS) assertTrue("$t", LibraryFilters.groupsFor(t).isNotEmpty())
        assertTrue(LibraryFilters.groupsFor(LibraryTabId.MEDIA).any { it.id == LibraryFilters.G_TYPE })
        assertTrue(LibraryFilters.groupsFor(LibraryTabId.SONGS).none { it.id == LibraryFilters.G_RESOLUTION })
        assertTrue(LibraryFilters.groupsFor(LibraryTabId.PLAYLISTS).none { it.id == LibraryFilters.G_FORMAT })
    }

    @Test fun toggleAndActive() {
        var s: FilterSelection = emptyMap()
        assertFalse(LibraryFilters.isActive(s))
        s = LibraryFilters.toggle(s, "type", "audio"); s = LibraryFilters.toggle(s, "type", "video")
        assertEquals(2, LibraryFilters.activeCount(s))
        s = LibraryFilters.toggle(s, "type", "audio"); s = LibraryFilters.toggle(s, "type", "video")
        assertFalse(LibraryFilters.isActive(s)); assertTrue(s.isEmpty())
    }

    @Test fun typeFilter_separatesAudioFromVideo() {
        val audioOnly = items.filter { LibraryFilters.matches(it, mapOf("type" to setOf("audio"))) }
        val videoOnly = items.filter { LibraryFilters.matches(it, mapOf("type" to setOf("video"))) }
        assertTrue(audioOnly.all { it.kind == MediaKind.AUDIO } && audioOnly.size == 3)
        assertTrue(videoOnly.all { it.kind == MediaKind.VIDEO } && videoOnly.size == 1)
        assertEquals(4, items.count { LibraryFilters.matches(it, mapOf("type" to setOf("audio", "video"))) })
    }

    @Test fun combinedFilters_andAcrossGroups_orWithinGroup() {
        val sel = mapOf("duration" to setOf("short", "medium"), "format" to setOf("mp3"))
        val r = items.filter { LibraryFilters.matches(it, sel) }.map { it.key }
        // s:1 mp3 3.3 mnt lolos; s:2 flac gagal; v:3 video tidak disaring Format; durasi 1.6 mnt = short lolos; s:4 durasi 0 = short, format other gagal
        assertEquals(listOf("s:1", "v:3"), r)
    }

    @Test fun durationBuckets_andFormatMapping() {
        assertEquals("mp3", LibraryFilters.formatOf("audio/mpeg")); assertEquals("flac", LibraryFilters.formatOf("audio/flac"))
        assertEquals("aac", LibraryFilters.formatOf("audio/mp4")); assertEquals("other", LibraryFilters.formatOf(null))
        val d = { ms: Long -> LibraryFilters.matches(e("x", "x", dur = ms), mapOf("duration" to setOf("long"))) }
        assertFalse(d(6 * 60_000L)); assertTrue(d(6 * 60_000L + 1))
    }

    @Test fun videoFilters_resolutionAndWatched() {
        val v = e("v", "v", MediaKind.VIDEO, plays = 0, h = 720)
        assertTrue(LibraryFilters.matches(v, mapOf("resolution" to setOf("hd"))))
        assertFalse(LibraryFilters.matches(v, mapOf("resolution" to setOf("fhd"))))
        assertTrue(LibraryFilters.matches(v, mapOf("watched" to setOf("new"))))
        assertFalse(LibraryFilters.matches(v, mapOf("watched" to setOf("seen"))))
        // Resolusi tidak menyingkirkan audio
        assertTrue(LibraryFilters.matches(e("a", "a"), mapOf("resolution" to setOf("uhd"))))
    }

    @Test fun favoriteFilter_onlyAffectsAudioFlagged() {
        assertTrue(LibraryFilters.matches(e("a", "a", fav = true), mapOf("favorite" to setOf("only"))))
        assertFalse(LibraryFilters.matches(e("a", "a", fav = false), mapOf("favorite" to setOf("only"))))
    }

    @Test fun collectionFilters() {
        assertTrue(LibraryFilters.matchesCount(0, mapOf("size" to setOf("empty"))))
        assertFalse(LibraryFilters.matchesCount(5, mapOf("size" to setOf("empty"))))
        assertTrue(LibraryFilters.matchesCount(11, mapOf("size" to setOf("large"))))
        assertTrue(LibraryFilters.matchesAlbum(2015, 3, mapOf("decade" to setOf("2010s"), "size" to setOf("small"))))
        assertFalse(LibraryFilters.matchesAlbum(null, 3, mapOf("decade" to setOf("2010s"))))
        assertEquals("old", LibraryFilters.decadeOf(1985)); assertEquals("2020s", LibraryFilters.decadeOf(2024))
    }

    @Test fun sanitize_dropsGroupsNotInTab() {
        val s = mapOf("format" to setOf("mp3"), "size" to setOf("empty", "bogus"))
        assertEquals(mapOf("size" to setOf("empty")), LibraryFilters.sanitize(LibraryTabId.PLAYLISTS, s))
        assertEquals(mapOf("format" to setOf("mp3")), LibraryFilters.sanitize(LibraryTabId.SONGS, s))
    }

    @Test fun emptySelection_matchesEverything() {
        assertEquals(items.size, items.count { LibraryFilters.matches(it, emptyMap()) })
    }
}

class FolderStatsTest {
    private fun item(vol: String, path: String, audio: Boolean, size: Long = 10, folder: Long? = null) = FolderStats.Item(vol, path, audio, size, folder)

    @Test fun countsEveryAncestor_includingVolumeRoot() {
        val agg = FolderStats.aggregate(listOf(
            item("v", "music/rock/", true, 5, 1), item("v", "music/rock/", true, 7, 1), item("v", "music/", false, 100), item("v", "", false, 1), item("w", "x/", true, 2, 9)
        ))
        assertEquals(4, agg.getValue("v|").let { it.audio + it.video })
        assertEquals(3, agg.getValue("v|music/").let { it.audio + it.video })
        assertEquals(2, agg.getValue("v|music/rock/").audio)
        assertEquals(1, agg.getValue("v|music/").video)
        assertEquals(113L, agg.getValue("v|").sizeBytes)
        assertEquals(1, agg.getValue("w|").audio)
        assertTrue(agg["v|nope/"] == null)
    }

    @Test fun musicFolderIds_collectedPerBranch() {
        val agg = FolderStats.aggregate(listOf(item("v", "a/b/", true, 1, 3), item("v", "a/", true, 1, 4), item("v", "a/b/", false, 1)))
        assertEquals(setOf(3L, 4L), agg.getValue("v|a/").musicFolderIds)
        assertEquals(setOf(3L), agg.getValue("v|a/b/").musicFolderIds)
    }

    @Test fun matchesNaivePrefixScan() {
        val items = (0 until 500).map { i -> item(if (i % 7 == 0) "w" else "v", "d${i % 5}/e${i % 11}/f${i % 3}/", i % 2 == 0, i.toLong(), (i % 4).toLong()) }
        val agg = FolderStats.aggregate(items)
        for ((k, a) in agg) {
            val vol = k.substringBefore('|'); val p = k.substringAfter('|')
            val inside = items.filter { it.volume == vol && it.path.startsWith(p) }
            assertEquals(k, inside.count { it.audio }, a.audio); assertEquals(k, inside.count { !it.audio }, a.video)
            assertEquals(k, inside.sumOf { it.sizeBytes }, a.sizeBytes)
        }
    }
}
