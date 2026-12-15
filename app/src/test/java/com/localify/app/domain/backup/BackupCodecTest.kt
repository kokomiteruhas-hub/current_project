package com.localify.app.domain.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class BackupCodecTest {
    private val song = MediaRef("s|primary|Music/a.mp3", "content://x/a.mp3")
    private val sample = BackupData(
        createdAt = 1_700_000_000_000,
        songFavorites = listOf(BackupFavorite(song, 5)),
        playlists = listOf(BackupPlaylist("Santai ☕ 日本語", 10, listOf(song, MediaRef(null, "content://x/b.mp3")))),
        songHistory = listOf(BackupHistoryEntry(song, 99)),
        videoFavorites = listOf(BackupFavorite(MediaRef("v|primary|Movies/a.mp4", null), 7)),
        videoPlaylists = listOf(BackupVideoPlaylist("Nanti", null, 1, "name", 2, 1, listOf(MediaRef("v|primary|Movies/a.mp4", null)))),
        videoHistory = listOf(BackupHistoryEntry(MediaRef("v|primary|Movies/a.mp4", null), 8)),
        videoStats = listOf(BackupVideoStat(MediaRef("v|primary|Movies/a.mp4", null), 3, 8, 12_345)),
        bookmarks = listOf(BackupBookmark("v|primary|Movies/gone.mp4", 61_000, "Adegan \"penting\"", 4)),
        settings = mapOf("video_skip_seconds" to "10", "crossfade_seconds" to "3"),
        watchHistory = listOf(
            BackupWatchEntry("MUSIC", song, false, 20_000, 1_700_000_000_500, "Lagu \"A\" 日本語", "Artis"),
            BackupWatchEntry("VIDEO", MediaRef("v|primary|Movies/a.mp4", null), true, 20_001, 1_700_000_001_000, "Klip", null)
        )
    )

    private fun fails(text: String): String = try { BackupCodec.decode(text); fail("harus ditolak"); "" } catch (e: BackupFormatException) { e.message.orEmpty() }

    @Test fun roundTrip_keepsEverything_unicodeAndQuotes() {
        assertEquals(sample, BackupCodec.decode(BackupCodec.encode(sample)))
    }

    @Test fun rejectsGarbage_notJson_wrongFormat_wrongVersion() {
        assertTrue(fails("bukan json").contains("JSON"))
        assertTrue(fails("""{"format":"lain","version":1,"createdAt":1,"data":{}}""").contains("Localify"))
        assertTrue(fails("""{"format":"localify-backup","version":2,"createdAt":1,"data":{}}""").contains("lebih baru"))
        assertTrue(fails("""{"format":"localify-backup","version":0,"createdAt":1,"data":{}}""").isNotEmpty())
        assertTrue(fails("""{"format":"localify-backup","createdAt":1,"data":{}}""").isNotEmpty())
        assertTrue(fails("""{"format":"localify-backup","version":1,"createdAt":1}""").isNotEmpty())
    }

    @Test fun rejectsCorruptEntries_withoutPartialResult() {
        val head = """{"format":"localify-backup","version":1,"createdAt":1,"data":"""
        assertTrue(fails(head + """{"songFavorites":[{"at":1}]}}""").contains("identitas"))               // tanpa key/uri
        assertTrue(fails(head + """{"songFavorites":[{"key":"k","at":-5}]}}""").isNotEmpty())            // waktu negatif
        assertTrue(fails(head + """{"songFavorites":[{"key":"k","at":"x"}]}}""").isNotEmpty())           // tipe salah
        assertTrue(fails(head + """{"songFavorites":"x"}}""").isNotEmpty())
        assertTrue(fails(head + """{"playlists":[{"name":"","createdAt":1}]}}""").isNotEmpty())          // nama kosong
        assertTrue(fails(head + """{"bookmarks":[{"videoKey":"k","positionMs":1.5,"createdAt":1}]}}""").isNotEmpty())
        assertTrue(fails(head + """{"settings":{"a":5}}}""").isNotEmpty())                              // nilai bukan teks
    }

    @Test fun watchHistory_rejectsBadType_andOldBackupsWithoutIt() {
        val head = """{"format":"localify-backup","version":1,"createdAt":1,"data":"""
        assertTrue(fails(head + """{"watchHistory":[{"key":"k","type":"FOTO","day":1,"at":1}]}}""").contains("jenis"))
        assertTrue(fails(head + """{"watchHistory":[{"key":"k","type":"VIDEO","day":-1,"at":1}]}}""").isNotEmpty())
        assertTrue(fails(head + """{"watchHistory":[{"type":"VIDEO","day":1,"at":1}]}}""").contains("identitas"))
        assertTrue(BackupCodec.decode(head + "{}}").watchHistory.isEmpty())
    }

    @Test fun emptySectionsAreFine_missingSectionsDefaultEmpty() {
        val d = BackupCodec.decode("""{"format":"localify-backup","version":1,"createdAt":1,"data":{}}""")
        assertEquals(BackupData(1), d)
    }

    @Test fun settings_outOfScopeKeysAreIgnoredOnDecode() {
        val text = BackupCodec.encode(sample.copy(settings = mapOf(
            "video_skip_seconds" to "10", "lyrics_align" to "start", "ai_active_model" to "m", "video_subtitle_karaoke" to "1",
            "subtitle_size" to "20", "karaoke_renderer" to "smooth", "lyrics_offset_ms:abc" to "100", "backup_last_at" to "1", "vpl_active_session" to "x"
        )))
        val d = BackupCodec.decode(text)
        assertEquals(mapOf("video_skip_seconds" to "10"), d.settings)
        assertEquals(8, d.ignoredSettings)
    }

    @Test fun settingsFilter_rules() {
        assertTrue(BackupSettings.isAllowed("crossfade_seconds"))
        assertTrue(BackupSettings.isAllowed("home_header_enabled"))
        assertFalse(BackupSettings.isAllowed(""))
        assertFalse(BackupSettings.isAllowed("a:b"))
        assertFalse(BackupSettings.isAllowed("x".repeat(BackupSettings.MAX_KEY + 1)))
        assertFalse(BackupSettings.isAllowed("featured_blocked_folders"))
    }

    @Test fun decode_doesNotNeedMediaToExist_bookmarkKeyKeptVerbatim() {
        val d = BackupCodec.decode(BackupCodec.encode(sample))
        assertEquals("v|primary|Movies/gone.mp4", d.bookmarks.single().videoKey)
    }

    @Test fun mediaRef_validity() {
        assertTrue(MediaRef("k", null).valid)
        assertTrue(MediaRef(null, "u").valid)
        assertFalse(MediaRef(null, null).valid)
        assertFalse(MediaRef("", "").valid)
    }
}
