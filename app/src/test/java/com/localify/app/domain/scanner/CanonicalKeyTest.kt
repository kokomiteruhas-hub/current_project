package com.localify.app.domain.scanner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CanonicalKeyTest {
    private val ext = CanonicalKey.EXTERNAL_STORAGE_AUTHORITY

    @Test fun normalizePath_lowercasesAndEndsWithSlash() {
        assertEquals("music/rock/", CanonicalKey.normalizePath("Music/Rock"))
        assertEquals("music/rock/", CanonicalKey.normalizePath("/Music//Rock/./"))
        assertEquals("music/rock/", CanonicalKey.normalizePath("Music\\Rock"))
        assertEquals("", CanonicalKey.normalizePath(""))
        assertEquals("", CanonicalKey.normalizePath("/"))
    }

    @Test fun normalizePath_rejectsParentSegments() {
        assertNull(CanonicalKey.normalizePath("music/../secret"))
        assertNull(CanonicalKey.normalizePath(".."))
        assertNull(CanonicalKey.normalizePath(null))
    }

    @Test fun normalizeVolume_mapsExternalPrimaryToPrimary() {
        assertEquals("primary", CanonicalKey.normalizeVolume("external_primary"))
        assertEquals("primary", CanonicalKey.normalizeVolume("PRIMARY"))
        assertEquals("1a2b-3c4d", CanonicalKey.normalizeVolume("1A2B-3C4D"))
        assertNull(CanonicalKey.normalizeVolume(" "))
        assertNull(CanonicalKey.normalizeVolume(null))
    }

    @Test fun build_isCaseInsensitive() {
        assertEquals("primary|music/a.mp3", CanonicalKey.build("primary", "Music", "A.MP3"))
        assertEquals(
            CanonicalKey.build("primary", "Music/Rock/", "Song.mp3"),
            CanonicalKey.build("external_primary", "music/rock", "song.MP3")
        )
    }

    @Test fun build_rootFileHasNoPath() {
        assertEquals("primary|a.mp3", CanonicalKey.build("primary", "", "a.mp3"))
    }

    @Test fun build_rejectsInvalidParts() {
        assertNull(CanonicalKey.build(null, "music", "a.mp3"))
        assertNull(CanonicalKey.build("primary", "../x", "a.mp3"))
        assertNull(CanonicalKey.build("primary", "music", ""))
        assertNull(CanonicalKey.build("primary", "music", "x/a.mp3"))
    }

    @Test fun differentLocations_giveDifferentKeys() {
        assertNotEquals(
            CanonicalKey.build("primary", "music", "a.mp3"),
            CanonicalKey.build("1a2b-3c4d", "music", "a.mp3")
        )
        assertNotEquals(
            CanonicalKey.build("primary", "music", "a.mp3"),
            CanonicalKey.build("primary", "music/old", "a.mp3")
        )
    }

    @Test fun safDocumentId_externalStorage() {
        assertEquals("primary|music/rock/a.mp3", CanonicalKey.fromSafDocumentId(ext, "primary:Music/Rock/A.mp3"))
        assertEquals("1a2b-3c4d|movies/v.mp4", CanonicalKey.fromSafDocumentId(ext, "1A2B-3C4D:Movies/v.mp4"))
        assertEquals("primary|a.mp3", CanonicalKey.fromSafDocumentId(ext, "primary:a.mp3"))
    }

    @Test fun safDocumentId_matchesMediaStoreKey() {
        val saf = CanonicalKey.fromSafDocumentId(ext, "primary:Music/Rock/Song.MP3")
        val store = CanonicalKey.build("external_primary", "Music/Rock/", "song.mp3")
        assertEquals(store, saf)
    }

    @Test fun safDocumentId_otherProvidersAndSpecialIdsHaveNoKey() {
        assertNull(CanonicalKey.fromSafDocumentId("com.android.providers.downloads.documents", "msf:1234"))
        assertNull(CanonicalKey.fromSafDocumentId(ext, "home:Documents/a.mp3"))
        assertNull(CanonicalKey.fromSafDocumentId(ext, "raw:/storage/emulated/0/a.mp3"))
        assertNull(CanonicalKey.fromSafDocumentId(ext, "tanpa-titik-dua"))
        assertNull(CanonicalKey.fromSafDocumentId(ext, ":a.mp3"))
        assertNull(CanonicalKey.fromSafDocumentId(null, "primary:a.mp3"))
        assertNull(CanonicalKey.fromSafDocumentId(ext, null))
    }

    @Test fun safDirectoryId_split() {
        assertEquals("primary" to "music/rock/", CanonicalKey.splitSafDirectoryId(ext, "primary:Music/Rock"))
        assertEquals("primary" to "", CanonicalKey.splitSafDirectoryId(ext, "primary:"))
        assertNull(CanonicalKey.splitSafDirectoryId(ext, "home:Documents"))
        assertNull(CanonicalKey.splitSafDirectoryId("lain", "primary:Music"))
    }

    @Test fun legacyDataPath_primaryAndSdCard() {
        assertEquals("primary|music/a.mp3", CanonicalKey.fromLegacyDataPath("/storage/emulated/0/Music/A.mp3"))
        assertEquals("primary|music/a.mp3", CanonicalKey.fromLegacyDataPath("/sdcard/Music/a.mp3"))
        assertEquals("1a2b-3c4d|music/a.mp3", CanonicalKey.fromLegacyDataPath("/storage/1A2B-3C4D/Music/a.mp3"))
        assertEquals("primary|a.mp3", CanonicalKey.fromLegacyDataPath("/storage/emulated/0/a.mp3"))
    }

    @Test fun legacyDataPath_matchesRelativePathKey() {
        assertEquals(
            CanonicalKey.build("external_primary", "Movies/Trip/", "v.MP4"),
            CanonicalKey.fromLegacyDataPath("/storage/emulated/0/Movies/Trip/v.mp4")
        )
    }

    @Test fun legacyDataPath_unknownOrOtherUsersHaveNoKey() {
        assertNull(CanonicalKey.fromLegacyDataPath("/storage/emulated/10/Music/a.mp3"))
        assertNull(CanonicalKey.fromLegacyDataPath("/data/user/0/app/a.mp3"))
        assertNull(CanonicalKey.fromLegacyDataPath("/storage/"))
        assertNull(CanonicalKey.fromLegacyDataPath(null))
    }

    @Test fun discoveredMedia_keyFromVolumeAndPath() {
        val m = media(volume = "external_primary", path = "Music/", name = "A.mp3")
        assertEquals("primary|music/a.mp3", m.canonicalKey)
    }

    @Test fun discoveredMedia_withoutLocationHasNoKey() {
        assertNull(media(volume = null, path = null, name = "a.mp3").canonicalKey)
        assertNull(media(volume = "primary", path = null, name = "a.mp3").canonicalKey)
    }

    @Test fun safUri_parsedToLocation() {
        val uri = "content://com.android.externalstorage.documents/tree/primary%3AMusic/document/primary%3AMusic%2FRock%2FA%20B.mp3"
        val loc = CanonicalKey.locationFromSafUri(uri)!!
        assertEquals("primary", loc.volume)
        assertEquals("music/rock/", loc.relativePath)
        assertEquals("A B.mp3", loc.displayName)
        assertEquals("primary|music/rock/a b.mp3", loc.key)
    }

    @Test fun safUri_plusSignIsKept() {
        val uri = "content://com.android.externalstorage.documents/tree/primary%3AMusic/document/primary%3AMusic%2Fa+b.mp3"
        assertEquals("a+b.mp3", CanonicalKey.locationFromSafUri(uri)!!.displayName)
    }

    @Test fun safUri_sdCardVolume() {
        val uri = "content://com.android.externalstorage.documents/tree/1A2B-3C4D%3AMovies/document/1A2B-3C4D%3AMovies%2Fv.mp4"
        assertEquals("1a2b-3c4d|movies/v.mp4", CanonicalKey.locationFromSafUri(uri)!!.key)
    }

    @Test fun safUri_otherProvidersAndGarbageHaveNoLocation() {
        assertNull(CanonicalKey.locationFromSafUri("content://com.android.providers.downloads.documents/document/msf%3A12"))
        assertNull(CanonicalKey.locationFromSafUri("content://media/external/audio/media/12"))
        // file:// kini sengaja dikenali (folder berbasis jalur file, izin Akses semua berkas): lihat CanonicalKeyFileUriTest. Jalur di luar penyimpanan bersama tetap null.
        assertNull(CanonicalKey.locationFromSafUri("file:///data/user/0/com.localify.app/a.mp3"))
        assertNull(CanonicalKey.locationFromSafUri("content://com.android.externalstorage.documents/document/primary%3A%2E%2E%2Fa.mp3"))
        assertNull(CanonicalKey.locationFromSafUri("content://com.android.externalstorage.documents/document/%ZZ"))
        assertNull(CanonicalKey.locationFromSafUri(null))
    }

    @Test fun sourceFlags_bitOps() {
        var f = SourceFlags.SAF
        f = SourceFlags.add(f, SourceFlags.MEDIASTORE)
        assertEquals(3, f)
        assertEquals(true, SourceFlags.has(f, SourceFlags.MEDIASTORE))
        f = SourceFlags.remove(f, SourceFlags.SAF)
        assertEquals(false, SourceFlags.isGone(f))
        f = SourceFlags.remove(f, SourceFlags.MEDIASTORE)
        assertEquals(true, SourceFlags.isGone(f))
    }

    private fun media(volume: String?, path: String?, name: String) = DiscoveredMedia(
        kind = MediaKind.AUDIO, source = SourceFlags.MEDIASTORE, volume = volume, relativePath = path,
        displayName = name, mimeType = "audio/mpeg", sizeBytes = 1, modifiedMs = 1, durationMs = 1, uri = "content://x/1"
    )
}
